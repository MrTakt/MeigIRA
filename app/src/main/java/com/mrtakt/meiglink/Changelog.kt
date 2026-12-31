package com.mrtakt.meiglink

import android.widget.LinearLayout

// Catatan perubahan. Tambahkan versi baru di paling atas setiap akan rilis.

private val CHANGES = listOf(
    "0.3.4" to listOf(
        "4 tema baru: Aurora, AMOLED, Pelangi, Komet",
        "Mode Sistem, Terang, dan Gelap",
        "Auto restart router terjadwal (via Wi-Fi)",
        "Geser layar untuk pindah menu",
        "Server speedtest baru",
        "Perbaikan bug dan tampilan menu"
    ),
    "0.3.0" to listOf(
        "Beranda baru: sinyal menyatu dengan operator, kecepatan menyatu dengan pemakaian data",
        "Kartu Beranda bisa dipindah dengan tahan lalu geser",
        "Tema Aurora, AMOLED, dan Material You dengan pilihan warna",
        "Logo hitam putih dan splash screen beranimasi",
        "Halaman login baru dengan foto router",
        "Navigasi bawah dengan sorotan yang meluncur halus",
        "Tampilan Speedtest dan Ping dirombak, dengan satu tombol mulai/henti",
        "Pilihan server speedtest",
        "Menu Ethernet menyesuaikan mode sambungan",
        "Perbaikan: perangkat terakhir tidak tampil bila jumlahnya ganjil",
        "Notifikasi perangkat baru dihapus"
    ),
    "0.2.0" to listOf(
        "Logo dan ikon aplikasi baru",
        "Ping ke URL atau alamat IP mana saja",
        "Nama panggilan untuk perangkat",
        "QR Wi-Fi untuk tamu",
        "Cari sinyal: grafik langsung dan bunyi untuk mencari posisi router",
        "Riwayat speedtest dan perbandingan per jam",
        "Navigasi dan layar terputus bergaya kaca buram",
        "Beranda disusun ulang",
        "Mode tampilan, restart, dan keluar pindah ke Menu",
        "Halaman Atur menjadi Tentang"
    ),
    "0.1.0" to listOf(
        "Tampilan baru bergaya kaca, mode terang dan gelap",
        "Operator dan sinyal dalam satu kartu",
        "HP ini dikenali di daftar perangkat",
        "Speedtest",
        "Perbaikan buka blokir perangkat",
        "Cek pembaruan dari aplikasi"
    )
)

/** Versi terbaru selalu tampil; versi lama dibuka lewat tombol. */
fun MainActivity.changelogCard() {
    val c = card(content)
    heading(c, Glyph.INFO, "Yang baru")
    val older = column()
    CHANGES.forEachIndexed { i, (version, items) ->
        val target: LinearLayout = if (i == 0) c else older
        label(target, "Versi $version", 14f, Palette.accent, true)
        for (item in items) label(target, "\u2022 $item", 13f)
    }
    if (CHANGES.size < 2) return
    var open = false
    lateinit var toggleOlder: android.widget.Button
    toggleOlder = button(c, "Lihat versi sebelumnya", Palette.text) {
        open = !open
        if (open) c.addView(older, c.indexOfChild(toggleOlder)) else c.removeView(older)
        toggleOlder.text = if (open) "Sembunyikan versi sebelumnya" else "Lihat versi sebelumnya"
    }
}
