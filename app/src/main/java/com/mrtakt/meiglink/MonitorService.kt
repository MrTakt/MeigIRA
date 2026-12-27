package com.mrtakt.meiglink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

// Memantau perangkat baru selama aplikasi berada di latar belakang

private const val QUIET = "pantau"
private const val ALERT = "perangkat_baru"
private const val ONGOING = 1
private const val STOP = "com.mrtakt.meiglink.STOP"
const val EXTRA_DEVICES = "buka_perangkat"

/** Catat perangkat yang belum pernah terlihat. Daftar pertama hanya dicatat, tidak dilaporkan. */
@Synchronized
fun detectNewDevices(prefs: SharedPreferences, hosts: List<JSONObject>): List<JSONObject> {
    val saved = prefs.getString(KNOWN, "") ?: ""
    val known = saved.split(",").filter { it.isNotEmpty() }
    val fresh = hosts.filter { hostMac(it).isNotEmpty() && hostMac(it) !in known }
    if (fresh.isEmpty()) return fresh
    prefs.edit().putString(KNOWN, (known + fresh.map { hostMac(it) }).takeLast(300).joinToString(",")).apply()
    return if (saved.isEmpty()) emptyList() else fresh
}

fun hostMac(h: JSONObject) = h.optString("rt_hosts_mac").uppercase(Locale.US)

fun readHosts(client: RouterClient): List<JSONObject> {
    val list = client.read("router_get_hosts_info").getJSONObject("data").getJSONArray("rt_hosts_list")
    return (0 until list.length()).map { list.getJSONObject(it) }
}

class MonitorService : Service() {
    private var worker: ScheduledExecutorService? = null
    private var client: RouterClient? = null
    private var refused = 0

    // prefs yang sama dengan yang dipakai MainActivity
    private val prefs by lazy { getSharedPreferences("MainActivity", Context.MODE_PRIVATE) }
    private val manager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            prefs.edit().putBoolean(NOTIFY, false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannels()
        val notice = ongoing()
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(ONGOING, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else startForeground(ONGOING, notice)
        }
        if (started.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (worker == null) {
            worker = Executors.newSingleThreadScheduledExecutor().also {
                it.scheduleWithFixedDelay({ runCatching { check() } }, 5, 30, TimeUnit.SECONDS)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        worker?.shutdownNow()
        worker = null
        super.onDestroy()
    }

    private fun onWifi(): Boolean {
        val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        // sebagian VPN menyembunyikan Wi-Fi, jadi semua jaringan diperiksa
        @Suppress("DEPRECATION")
        return connectivity.allNetworks.any {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private fun savedClient(): RouterClient? {
        val password = SecretStore.load(prefs) ?: return null
        return RouterClient(
            prefs.getString("host", null) ?: "192.168.1.1", prefs.getString("user", null) ?: "admin", password
        )
    }

    private fun check() {
        // saat aplikasi terlihat, pemberitahuan ditangani di dalam aplikasi
        if (MainActivity.foreground || !prefs.getBoolean(NOTIFY, true) || !onWifi()) return
        val target = BaseActivity.router ?: client ?: savedClient().also { client = it } ?: return
        val hosts = try {
            readHosts(target)
        } catch (e: IOException) {
            // router di luar jangkauan: coba lagi nanti. Ditolak berulang (misal password diganti): berhenti
            if (e.message?.contains("password", true) == true && ++refused >= 3) stopSelf()
            return
        }
        refused = 0
        for (host in detectNewDevices(prefs, hosts)) notifyDevice(host)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        manager.createNotificationChannel(
            NotificationChannel(QUIET, "Pemantauan router", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(
            NotificationChannel(ALERT, "Perangkat baru", NotificationManager.IMPORTANCE_HIGH))
    }

    @Suppress("DEPRECATION")
    private fun builder(channel: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel) else Notification.Builder(this)

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).putExtra(EXTRA_DEVICES, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    @Suppress("DEPRECATION")
    private fun ongoing(): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MonitorService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return builder(QUIET)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("MeigLink memantau perangkat")
            .setContentText("Memberi tahu bila ada perangkat baru di Wi-Fi")
            .setContentIntent(openApp())
            .addAction(Notification.Action.Builder(R.drawable.ic_notify, "Matikan", stop).build())
            .setOngoing(true)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun notifyDevice(host: JSONObject) {
        val mac = hostMac(host)
        val name = (prefs.getString("alias_$mac", "") ?: "")
            .ifEmpty { host.optString("rt_hosts_hostname").ifEmpty { "Tanpa nama" } }
        val link = if (host.optString("rt_hosts_type") == "eth") "Kabel LAN"
        else "Wi-Fi " + host.optString("rt_hosts_ssid")
        val detail = listOf(link.trim(), host.optString("rt_hosts_ip"), mac).filter { it.isNotEmpty() }
        val notice = builder(ALERT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Perangkat baru: $name")
            .setContentText(detail.joinToString(" \u00B7 "))
            .setStyle(Notification.BigTextStyle().bigText(detail.joinToString("\n")))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()
        manager.notify(mac.hashCode(), notice)
    }
}
