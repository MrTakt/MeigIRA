<div align="center">

# 📶 MeigLink

**Kelola router 5G MeiG SRT838CX langsung dari HP Android.**<br>
Ringan, rapi, dan tanpa perlu membuka web admin di browser.<br>
**Hanya untuk router MeiG SRT838CX milik Internet Rakyat.**

<br>

<a href="https://github.com/MrTakt/MeigIRA/releases/latest">
  <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20UNDUH%20APLIKASI-APK%20TERBARU-0CA678?style=for-the-badge&logo=android&logoColor=white&labelColor=08150F" height="64" alt="Unduh aplikasi MeigLink (APK terbaru)">
</a>

<sub>Ketuk tombol di atas, lalu pilih file <b>.apk</b> di bagian <b>Assets</b>.</sub>

<sub>🐞 <a href="https://github.com/MrTakt/MeigIRA/issues/new?template=bug.yml">Lapor bug</a> &nbsp;•&nbsp; 💡 <a href="https://github.com/MrTakt/MeigIRA/issues/new?template=fitur.yml">Request fitur</a></sub>

[![Build APK](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml/badge.svg)](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Tanpa library pihak ketiga](https://img.shields.io/badge/library%20pihak%20ketiga-tidak%20ada-0CA678)

</div>

---

## 📱 Tampilan

| Beranda | Perangkat | Menu | Tentang |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/beranda.jpg" width="200" alt="Beranda"> | <img src="docs/screenshots/perangkat.jpg" width="200" alt="Perangkat"> | <img src="docs/screenshots/menu.jpg" width="200" alt="Menu"> | <img src="docs/screenshots/atur.jpg" width="200" alt="Tentang"> |

## ✨ Fitur

### 🏠 Beranda
- Operator, jenis jaringan, dan mutu sinyal (**RSRP, RSRQ, SNR, SINR**) dalam satu kartu
- Kecepatan unduh dan unggah bersama pemakaian data dan batas kuota
- Penggunaan **CPU** dan **RAM** router, waktu aktif, dan IP WAN
- Jumlah perangkat dan lama terhubung
- Urutan kartu bisa diatur: tahan lalu geser

### 📡 Seluler
| Fitur | Keterangan |
|---|---|
| Statistik data | Grafik 7 atau 31 hari |
| Batas data | Kuota, peringatan, dan pembatasan kecepatan |
| Detail sinyal | Band, PCI, Cell ID, carrier aggregation |
| Info koneksi | IP, gateway, DNS, IPv6 |
| Data seluler | Data, roaming, coba ulang APN |
| Profil APN | Tambah, ubah, pakai, hapus |

### 📶 Wi-Fi
- Nama, password, keamanan, dan sembunyikan SSID (2.4 GHz dan 5 GHz)
- Mode, lebar kanal, dan kanal
- WPS (tombol atau PIN)
- Filter MAC (daftar blokir atau izin)

### 🌐 Jaringan
- Blokir perangkat dan kontrol akses
- Ethernet: otomatis, LAN, DHCP, IP statis, PPPoE
- DHCP & DNS, UPnP, klien VPN (PPTP/L2TP)
- Waktu & NTP
- Info perangkat: nomor seri, IMEI, versi firmware, dan lainnya

### ⚡ Speedtest dan Ping
- Ping, unduh, dan unggah, dengan riwayat hasil
- Server unduh: Cloudflare, Linode, dan Hetzner (unggah lewat Cloudflare)
- Ping ke URL atau alamat IP mana saja, dengan grafik tiap balasan

### 🧰 Alat bantu
- Nama panggilan perangkat; HP yang dipakai ditandai otomatis
- QR Wi-Fi untuk tamu
- Cari sinyal untuk menentukan posisi router

### 🎨 Kenyamanan
- Tema Aurora (glassmorphism), AMOLED, dan Material You, mode terang dan gelap
- Pilihan warna; warna wallpaper di Android 12 ke atas
- Splash screen dan animasi halus
- Cek pembaruan otomatis atau manual, unduh dan pasang dari aplikasi
- "Ingat password", terenkripsi dengan Android Keystore
- Pemberitahuan saat sambungan terputus, lalu menyambung ulang sendiri

> [!NOTE]
> Reset pabrik **sengaja tidak disediakan**. Aplikasi hanya menyediakan restart.

## 🚀 Cara Pakai

1. Hubungkan HP ke Wi-Fi router.
2. Buka MeigLink.
3. Masukkan alamat router (bawaan `192.168.1.1`), username, dan password admin. Username dan password ada di bagian bawah router.

Gagal terhubung? Matikan data seluler HP, lalu coba lagi.

## ⬇️ Unduh

APK siap pasang ada di halaman [**Releases**](https://github.com/MrTakt/MeigIRA/releases/latest).


```bash
keytool -genkeypair -keystore meiglink.p12 -storetype PKCS12 -alias meiglink -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 meiglink.p12
```

## 💬 Request Fitur & Lapor Bug

Ada bug atau ingin fitur baru? Buat **Issue** di GitHub agar aplikasi ini bisa terus saya perbaiki.

- 🐞 [**Lapor bug**](https://github.com/MrTakt/MeigIRA/issues/new?template=bug.yml): ceritakan langkahnya, versi aplikasi, tipe HP, dan sertakan screenshot bila ada.
- 💡 [**Request fitur**](https://github.com/MrTakt/MeigIRA/issues/new?template=fitur.yml): jelaskan fitur yang diinginkan dan kegunaannya.

Perlu akun GitHub (gratis). Issue bisa dilihat semua orang, jadi **sensor password, nomor seri, IMEI, dan data pribadi lain** pada screenshot.

## 🔒 Keamanan

- Aplikasi berkomunikasi dengan router di jaringan lokal lewat **HTTP**, karena web admin router tidak memakai HTTPS. Gunakan hanya di Wi-Fi yang Anda percaya.

## ⚠️ Catatan

Ini proyek **tidak resmi** dan tidak berafiliasi dengan MeiG. Dibuat untuk tipe SRT838CX; tipe atau firmware lain mungkin berbeda. Salah mengubah pengaturan jaringan bisa memutus koneksi, jadi gunakan dengan hati-hati.

---

<div align="center">

**Dibuat oleh : Yuki** · dibantu oleh Claude

[github.com/MrTakt/MeigIRA](https://github.com/MrTakt/MeigIRA)

</div>
