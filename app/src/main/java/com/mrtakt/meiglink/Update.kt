package com.mrtakt.meiglink

import android.app.Dialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Environment
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// Pembaruan aplikasi dari GitHub Releases

private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
private var checkedOnStart = false

private class Release(val version: String, val notes: String, val apk: String)

val BaseActivity.installedVersion: String
    get() = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"

/** "v0.2.0" lebih baru daripada "0.1.3"? */
fun isNewer(latest: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/** Rilis terbaru, atau null bila belum ada rilis berisi APK. */
private fun fetchRelease(): Release? {
    val c = URL(LATEST).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", APP_NAME)
        if (c.responseCode == 404) return null
        if (c.responseCode != 200) throw IOException("GitHub menjawab ${c.responseCode}")
        val data = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        val assets = data.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val url = assets.getJSONObject(i).optString("browser_download_url")
            if (url.startsWith("$GITHUB_URL/releases/download/", true) && url.endsWith(".apk")) {
                return Release(data.optString("tag_name").removePrefix("v"), data.optString("body"), url)
            }
        }
        return null
    } finally {
        c.disconnect()
    }
}

/** Sekali tiap aplikasi dibuka, tanpa pesan bila gagal. */
fun BaseActivity.checkUpdateOnStart() {
    if (checkedOnStart) return
    checkedOnStart = true
    checkUpdate(manual = false)
}

fun BaseActivity.checkUpdate(manual: Boolean) {
    if (manual) toast("Memeriksa pembaruan...")
    Thread {
        val result = runCatching { fetchRelease() }
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            val release = result.getOrNull()
            when {
                result.isFailure -> if (manual) toast("Tidak bisa memeriksa. Pastikan ada internet.")
                release != null && isNewer(release.version, installedVersion) -> offer(release)
                manual -> popup(Glyph.CHECK, Palette.accent, "Sudah terbaru",
                    "MeigLink $installedVersion adalah versi terbaru.")
            }
        }
    }.start()
}

/** Popup pembaruan; boleh ditutup. */
private fun BaseActivity.offer(release: Release) {
    // hanya daftar "Yang baru" (baris berawalan "- ") dari catatan rilis
    val notes = release.notes.lines().map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .take(8)
        .joinToString("\n") { "\u2022 " + it.drop(2).replace(Regex("[*`]"), "") }
    val message = "Versi ${release.version} tersedia (terpasang $installedVersion)." +
        if (notes.isEmpty()) "" else "\n\nYang baru:\n$notes"
    popup(Glyph.DOWN, Palette.accent, "Perbarui aplikasi", message, "Perbarui") { download(release) }
}

private fun BaseActivity.download(release: Release) {
    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val request = DownloadManager.Request(Uri.parse(release.apk))
        .setTitle("MeigLink ${release.version}")
        .setMimeType("application/vnd.android.package-archive")
        .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "MeigLink-${release.version}.apk")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
    val id = runCatching { manager.enqueue(request) }.getOrNull()
    if (id == null) {
        openLink(release.apk)
        return
    }

    val d = Dialog(this)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = column()
    box.background = glass(dp(28), Palette.solid, Palette.solid)
    box.setPadding(dp(24), dp(22), dp(24), dp(14))
    label(box, "Mengunduh pembaruan", 18f, bold = true).gravity = Gravity.CENTER
    val percent = label(box, "0%", 14f, Palette.muted)
    percent.gravity = Gravity.CENTER
    val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
    bar.max = 100
    box.addView(bar, LinearLayout.LayoutParams(MATCH, dp(12)))
    var active = true
    button(box, "Batal", Palette.text) {
        active = false
        manager.remove(id)
        d.dismiss()
    }
    d.setContentView(box)
    d.setCancelable(false)
    d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    d.show()

    // pantau kemajuan unduhan tiap setengah detik
    val watch = object : Runnable {
        override fun run() {
            if (!active || isFinishing || isDestroyed) return
            var status = DownloadManager.STATUS_FAILED
            manager.query(DownloadManager.Query().setFilterById(id))?.use {
                if (it.moveToFirst()) {
                    status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    if (total > 0) {
                        bar.progress = (done * 100 / total).toInt()
                        percent.text = "${bar.progress}% dari ${size(total.toDouble())}"
                    }
                }
            }
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    d.dismiss()
                    install(manager.getUriForDownloadedFile(id), release)
                }
                DownloadManager.STATUS_FAILED -> {
                    d.dismiss()
                    toast("Unduhan gagal")
                }
                else -> bar.postDelayed(this, 500)
            }
        }
    }
    watch.run()
}

/** Buka pemasang Android; pengguna tetap yang menyetujui pemasangan. */
private fun BaseActivity.install(file: Uri?, release: Release) {
    if (file == null) {
        openLink(release.apk)
        return
    }
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(file, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        openLink(release.apk)
    }
}
