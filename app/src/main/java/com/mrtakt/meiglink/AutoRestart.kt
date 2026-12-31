package com.mrtakt.meiglink

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Restart router terjadwal. Dijalankan oleh HP, jadi HP harus tersambung ke Wi-Fi router.

private const val ON = "auto_on"
private const val HOUR = "auto_hour"
private const val MINUTE = "auto_minute"
private const val DAYS = "auto_days" // bit ke-n = Calendar.DAY_OF_WEEK n
private const val LAST = "auto_last"
private const val RUN = "com.mrtakt.meiglink.AUTO_RESTART"
private const val EVERY_DAY = 0xFE
private const val TOO_LATE = 15 * 60 * 1000L

object AutoRestart {
    // sama dengan berkas yang dipakai Activity.getPreferences di MainActivity
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE)

    fun next(prefs: SharedPreferences, now: Long = System.currentTimeMillis()): Long? {
        if (!prefs.getBoolean(ON, false)) return null
        val days = prefs.getInt(DAYS, EVERY_DAY)
        for (ahead in 0..7) {
            val c = Calendar.getInstance()
            c.timeInMillis = now
            c.add(Calendar.DAY_OF_YEAR, ahead)
            c.set(Calendar.HOUR_OF_DAY, prefs.getInt(HOUR, 4))
            c.set(Calendar.MINUTE, prefs.getInt(MINUTE, 0))
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            if (c.timeInMillis > now && days and (1 shl c.get(Calendar.DAY_OF_WEEK)) != 0) return c.timeInMillis
        }
        return null
    }

    /** Pasang ulang alarm sesuai pengaturan; alarm lama dibatalkan. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = next(prefs(context))
        val intent = Intent(context, AutoRestartReceiver::class.java).setAction(RUN).putExtra("at", at ?: 0L)
        val pending = PendingIntent.getBroadcast(
            context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarms.cancel(pending)
        if (at == null) return
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun record(context: Context, result: String) {
        val time = SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id")).format(Date())
        prefs(context).edit().putString(LAST, "$time\n$result").apply()
    }

    /** Masuk ke router lewat Wi-Fi lalu kirim perintah restart. */
    fun restart(context: Context): String {
        val prefs = prefs(context)
        val password = SecretStore.load(prefs) ?: return "Gagal: kata sandi belum disimpan."
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        @Suppress("DEPRECATION")
        val wifi = manager.allNetworks.firstOrNull {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return "Dilewati: HP tidak tersambung ke Wi-Fi."
        // paksa lewat Wi-Fi, bukan data seluler
        manager.bindProcessToNetwork(wifi)
        return try {
            val client = RouterClient(
                prefs.getString("host", null) ?: "192.168.1.1", prefs.getString("user", null) ?: "admin", password
            )
            client.login()
            client.write("reboot")
            "Berhasil: perintah restart dikirim."
        } catch (e: Exception) {
            // router bisa memutus sambungan sebelum sempat menjawab
            if (e.message?.startsWith("Perintah terkirim") == true) "Berhasil: perintah restart dikirim."
            else "Gagal: ${e.message ?: "router tidak dapat dihubungi."}"
        } finally {
            manager.bindProcessToNetwork(null)
        }
    }
}

class AutoRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoRestart.schedule(context) // jadwal berikutnya (juga setelah HP dinyalakan ulang)
        if (intent.action != RUN) return
        // jangan restart mendadak bila alarm datang jauh setelah jamnya
        if (System.currentTimeMillis() - intent.getLongExtra("at", 0L) > TOO_LATE) {
            AutoRestart.record(context, "Dilewati: HP terlambat menjalankan jadwal.")
            return
        }
        val pending = goAsync()
        Thread {
            try {
                AutoRestart.record(context, AutoRestart.restart(context))
            } finally {
                pending.finish()
            }
        }.start()
    }
}

fun MainActivity.autoRestartPage() {
    content.removeAllViews()

    val info = card(content)
    heading(info, Glyph.WIFI, "Perlu tersambung Wi-Fi")
    label(info, "Restart otomatis hanya berjalan bila HP ini tersambung ke Wi-Fi router pada jam yang dijadwalkan.", 14f)
    label(info, "HP juga harus menyala, kata sandi sudah disimpan, dan aplikasi diizinkan berjalan di latar belakang. " +
        "Internet terputus beberapa menit saat router restart.", 13f, Palette.muted)

    val on = prefs.getBoolean(ON, false)
    fun update(change: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply { change() }.apply()
        AutoRestart.schedule(this)
        autoRestartPage()
    }

    val plan = card(content)
    label(plan, "Jadwal", 16f, bold = true)
    val state = LinearLayout(this)
    pill(state, "Nonaktif", !on) { update { putBoolean(ON, false) } }
    pill(state, "Aktif", on) {
        if (SecretStore.load(prefs) == null) toast("Keluar, lalu masuk lagi dengan \"Simpan kata sandi\" dicentang.")
        else update { putBoolean(ON, true) }
    }
    plan.addView(state)

    val hour = prefs.getInt(HOUR, 4)
    val minute = prefs.getInt(MINUTE, 0)
    button(plan, String.format(Locale.US, "Jam %02d:%02d", hour, minute), Palette.text, Glyph.CLOCK) {
        TimePickerDialog(this, { _, h, m -> update { putInt(HOUR, h); putInt(MINUTE, m) } }, hour, minute, true).show()
    }

    val days = prefs.getInt(DAYS, EVERY_DAY)
    val names = listOf(
        Calendar.MONDAY to "Sen", Calendar.TUESDAY to "Sel", Calendar.WEDNESDAY to "Rab", Calendar.THURSDAY to "Kam",
        Calendar.FRIDAY to "Jum", Calendar.SATURDAY to "Sab", Calendar.SUNDAY to "Min"
    )
    for (group in names.chunked(4)) {
        val line = LinearLayout(this)
        for ((day, name) in group) pill(line, name, days and (1 shl day) != 0) {
            val changed = days xor (1 shl day)
            if (changed == 0) toast("Pilih minimal satu hari.") else update { putInt(DAYS, changed) }
        }
        repeat(4 - group.size) { line.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
        plan.addView(line)
    }

    val upcoming = AutoRestart.next(prefs)
    label(
        plan, if (upcoming == null) "Jadwal tidak aktif."
        else "Berikutnya: " + SimpleDateFormat("EEEE, d MMM, HH:mm", Locale("id")).format(Date(upcoming)),
        13f, Palette.muted
    ).gravity = Gravity.CENTER

    val history = card(content)
    label(history, "Hasil terakhir", 16f, bold = true)
    label(history, prefs.getString(LAST, null) ?: "Belum pernah berjalan.", 13f, Palette.muted)

    button(content, "Buka Pengaturan Baterai Aplikasi", Palette.text, Glyph.SETTINGS) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }
}
