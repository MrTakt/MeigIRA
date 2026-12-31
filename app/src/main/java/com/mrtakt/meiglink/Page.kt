package com.mrtakt.meiglink

/** Semua halaman; inMenu menentukan tujuan tombol kembali. */
enum class Page(val title: String, val glyph: Glyph, val show: MainActivity.() -> Unit, val inMenu: Boolean = true) {
    HOME("Beranda", Glyph.HOME, { homePage() }, false),
    DEVICES("Perangkat", Glyph.DEVICE, { devicesPage() }, false),
    MENU("Menu", Glyph.GRID, { menuPage() }, false),
    SETTINGS("Tentang", Glyph.INFO, { settingsPage() }, false),
    STATS("Statistik Data", Glyph.CHART, { statsPage() }),
    LIMIT("Batas Data", Glyph.DATA, { limitPage() }),
    SIGNAL("Detail Sinyal", Glyph.SIGNAL, { signalPage() }),
    CONNECTION("Info Koneksi", Glyph.INFO, { connectionPage() }),
    MOBILE("Data Seluler", Glyph.TOWER, { mobilePage() }),
    APN("Profil APN", Glyph.SIM, { apnPage() }),
    WIFI("Wi-Fi", Glyph.WIFI, { wifiPage() }),
    WIFI_ADVANCED("Wi-Fi Lanjutan", Glyph.SETTINGS, { wifiAdvancedPage() }),
    WPS("WPS", Glyph.RESTART, { wpsPage() }),
    MAC_FILTER("Filter MAC", Glyph.BLOCK, { macFilterPage() }),
    ACCESS("Kontrol Akses", Glyph.SHIELD, { accessPage() }),
    ETHERNET("Ethernet", Glyph.DATA, { ethernetPage() }),
    DHCP("DHCP & DNS", Glyph.GRID, { dhcpPage() }),
    UPNP("UPnP", Glyph.UP, { upnpPage() }),
    VPN("VPN", Glyph.LOCK, { vpnPage() }),
    SNTP("Waktu & NTP", Glyph.CLOCK, { sntpPage() }),
    SPEEDTEST("Speedtest", Glyph.CHART, { speedtestPage() }),
    FINDER("Cari Sinyal", Glyph.TARGET, { finderPage() }),
    WIFI_QR("QR Wi-Fi", Glyph.QR, { wifiQrPage() }),
    PING("Ping", Glyph.PING, { pingPage() }),
    DEVICE_INFO("Info Perangkat", Glyph.DEVICE, { deviceInfoPage() }),
    AUTO_RESTART("Restart Otomatis", Glyph.CLOCK, { autoRestartPage() });
}
