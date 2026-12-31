<div align="center">

<img src="docs/logo.png" width="110" alt="Logo MeigLink">

# MeigLink

**Kelola router 5G MeiG SRT838CX langsung dari HP Android.**<br>
Pantau sinyal, atur Wi-Fi, dan lihat siapa saja yang tersambung tanpa membuka browser.

<img src="docs/router.png" width="420" alt="Router MeiG SRT838CX Internet Rakyat">

<sub>Khusus router <b>MeiG SRT838CX</b> milik Internet Rakyat</sub>

<br><br>

<a href="https://github.com/MrTakt/MeigIRA/releases/latest">
  <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20UNDUH%20APLIKASI-APK%20TERBARU-0CA678?style=for-the-badge&logo=android&logoColor=white&labelColor=08150F" height="64" alt="Unduh aplikasi MeigLink (APK terbaru)">
</a>

<br>

[![Build APK](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml/badge.svg)](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Tanpa library pihak ketiga](https://img.shields.io/badge/library%20pihak%20ketiga-tidak%20ada-0CA678)

**[Fitur](#-fitur-utama)** • **[Tampilan](#-tampilan)** • **[Cara pasang](#-pasang-dalam-3-langkah)** • **[Bantuan](#-ada-kendala)**

</div>

---

## ✨ Fitur Utama

| | Fitur | Yang bisa dilakukan |
|:---:|---|---|
| 📡 | **Pantau sinyal** | Operator, 5G, RSRP, RSRQ, SNR, dan SINR dalam satu kartu |
| 📊 | **Pemakaian data** | Kecepatan saat ini, grafik 7 atau 31 hari, dan batas kuota |
| 📱 | **Perangkat tersambung** | Lihat kekuatan Wi-Fi, beri nama panggilan, atau blokir |
| 📶 | **Atur Wi-Fi** | Nama, password, kanal, WPS, filter MAC, dan QR untuk tamu |
| ⚡ | **Speedtest dan Ping** | Uji unduh, unggah, dan ping, lengkap dengan riwayat |
| 🎯 | **Cari sinyal** | Bantu menentukan posisi router terbaik |
| ⏰ | **Restart otomatis** | Restart router sesuai jam dan hari; HP harus tersambung ke Wi-Fi router |
| 🎨 | **Tema** | Aurora (kaca), AMOLED, Pelangi (Material You), dan Komet (Neo-Brutalism); mode terang, gelap, atau ikut sistem |

<details>
<summary><b>Lihat semua fitur</b></summary>

<br>

- **Beranda:** CPU dan RAM router, waktu aktif, IP WAN, serta kartu yang urutannya bisa diatur (tahan lalu geser)
- **Seluler:** detail band, PCI, Cell ID, carrier aggregation, info koneksi, data seluler, roaming, dan profil APN
- **Wi-Fi:** 2.4 GHz dan 5 GHz, keamanan, sembunyikan SSID, mode dan lebar kanal
- **Jaringan:** Ethernet (Auto, Dynamic IP, Static IP, PPPoE, LAN only), DHCP & DNS, kontrol akses, UPnP, VPN (PPTP/L2TP), Waktu & NTP
- **Speedtest:** server Cloudflare, Vultr, dan Hetzner (unggah lewat Cloudflare), serta ping ke URL atau IP mana saja
- **Kenyamanan:** geser untuk pindah menu, pilihan warna, splash screen, cek pembaruan dari aplikasi, kata sandi tersimpan terenkripsi (Android Keystore), dan menyambung ulang otomatis
- **Sistem:** info perangkat (nomor seri, IMEI, firmware) dan restart router

</details>

> [!NOTE]
> Reset pabrik **sengaja tidak disediakan** demi keamanan.

## 📱 Tampilan

<table align="center">
<tr><th>Masuk</th><th>Beranda</th><th>Perangkat</th></tr>
<tr><td><img src="docs/screenshots/login.jpg" width="220" alt="Halaman Masuk"></td><td><img src="docs/screenshots/beranda.jpg" width="220" alt="Halaman Beranda"></td><td><img src="docs/screenshots/perangkat.jpg" width="220" alt="Halaman Perangkat"></td></tr>
</table>

<table align="center">
<tr><th>Menu</th><th>Tentang</th></tr>
<tr><td><img src="docs/screenshots/menu.jpg" width="220" alt="Halaman Menu"></td><td><img src="docs/screenshots/tentang.jpg" width="220" alt="Halaman Tentang"></td></tr>
</table>

## 🚀 Pasang dalam 3 Langkah

1. **Unduh** file **.apk** di bagian **Assets** pada halaman [Releases](https://github.com/MrTakt/MeigIRA/releases/latest), lalu pasang. Jika diminta, izinkan pemasangan dari sumber tersebut.
2. **Sambungkan** HP ke Wi-Fi router.
3. **Masuk** dengan alamat `192.168.1.1` serta nama pengguna dan kata sandi yang tertera di **bagian bawah router**.

> [!TIP]
> Gagal terhubung? Matikan data seluler HP, lalu coba lagi.

## 💬 Ada Kendala?

- 🐞 [**Lapor bug**](https://github.com/MrTakt/MeigIRA/issues/new?template=bug.yml): ceritakan langkahnya, versi aplikasi, dan tipe HP.
- 💡 [**Request fitur**](https://github.com/MrTakt/MeigIRA/issues/new?template=fitur.yml): jelaskan fitur yang diinginkan dan kegunaannya.

Perlu akun GitHub (gratis). Issue bisa dilihat semua orang, jadi **sensor password, nomor seri, IMEI, dan data pribadi lain**.

<details>
<summary><b>Untuk pengembang: membuat kunci tanda tangan APK</b></summary>

```bash
keytool -genkeypair -keystore meiglink.p12 -storetype PKCS12 -alias meiglink -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 meiglink.p12
```

</details>

## 🔒 Keamanan

- Aplikasi berkomunikasi dengan router di jaringan lokal lewat **HTTP**, karena web admin router tidak memakai HTTPS. Gunakan hanya di Wi-Fi yang Anda percaya.

## ⚠️ Catatan

Ini proyek **tidak resmi** dan tidak berafiliasi dengan MeiG. Dibuat untuk tipe SRT838CX; tipe atau firmware lain mungkin berbeda. Salah mengubah pengaturan jaringan bisa memutus koneksi, jadi gunakan dengan hati-hati.

---

<div align="center">

**Dibuat oleh : Yuki** · dibantu oleh Claude

[github.com/MrTakt/MeigIRA](https://github.com/MrTakt/MeigIRA)

</div>
