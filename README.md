<div align="center">

# 📶 MeigLink

**Kelola router 5G MeiG SRT838CX langsung dari HP Android.**<br>
Ringan, rapi, dan tanpa perlu membuka web admin di browser.

[![Build APK](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml/badge.svg)](https://github.com/MrTakt/MeigIRA/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Tanpa library pihak ketiga](https://img.shields.io/badge/library%20pihak%20ketiga-tidak%20ada-0CA678)

</div>

---

## 📱 Tampilan

| Beranda | Perangkat | Menu | Atur |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/beranda.png" width="200" alt="Beranda"> | <img src="docs/screenshots/perangkat.png" width="200" alt="Perangkat"> | <img src="docs/screenshots/menu.png" width="200" alt="Menu"> | <img src="docs/screenshots/atur.png" width="200" alt="Atur"> |

## ✨ Fitur

### 🏠 Beranda
- Operator, status koneksi, jenis jaringan, dan jumlah perangkat
- Sinyal **RSRP, RSRQ, SNR, SINR** dengan indikator warna
- Penggunaan **CPU** dan **RAM** router
- Lingkaran pemakaian data: hari ini, bulan ini, dan batas kuota
- Kecepatan unduh dan unggah
- Lama terhubung, waktu router aktif, dan IP WAN

### 📡 Seluler
| Fitur | Keterangan |
|---|---|
| Statistik data | Grafik 7 atau 31 hari |
| Batas data | Kuota, peringatan, dan pembatasan kecepatan |
| Detail sinyal | Band, PCI, Cell ID, carrier aggregation |
| Info koneksi | IP, gateway, DNS, IPv6 |
| Data seluler | Data, roaming, coba ulang APN |
| Profil APN | Tambah, ubah, pakai, hapus |
| PIN SIM | Aktifkan, matikan, ganti PIN |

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

### 🎨 Kenyamanan
- Mode terang dan gelap
- Animasi halus dan popup konfirmasi
- "Ingat password", terenkripsi dengan Android Keystore
- Data terakhir tetap tampil saat berpindah halaman
- Pemberitahuan saat sambungan terputus, lalu menyambung ulang sendiri

> [!NOTE]
> Reset pabrik **sengaja tidak disediakan**. Aplikasi hanya menyediakan restart.

## 🚀 Cara Pakai

1. Hubungkan HP ke Wi-Fi router.
2. Buka MeigLink.
3. Masukkan alamat router (bawaan `192.168.1.1`), username, dan password admin.

Gagal terhubung? Matikan data seluler HP, lalu coba lagi.

## 🛠️ Build APK

Build berjalan di GitHub Actions, jadi tidak perlu Android Studio.

1. Buka **Settings → Secrets and variables → Actions → New repository secret**.
2. Buat secret `SIGNING_KEY` berisi keystore (PKCS12) dalam format base64.
3. Buka **Actions → Build APK → Run workflow**.
4. Unduh **MeigLink-apk** di bagian *Artifacts*.

**Untuk fork:** buat keystore sendiri dengan alias `meiglink`, lalu sesuaikan password di `app/build.gradle`.

```bash
keytool -genkeypair -keystore meiglink.p12 -storetype PKCS12 -alias meiglink -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 meiglink.p12
```

## 🔒 Keamanan

- Aplikasi berkomunikasi dengan router di jaringan lokal lewat **HTTP**, karena web admin router tidak memakai HTTPS. Gunakan hanya di Wi-Fi yang Anda percaya.
- Jangan unggah file `.har`, keystore, atau `SIGNING_KEY` ke repositori.

## ⚠️ Catatan

Ini proyek **tidak resmi** dan tidak berafiliasi dengan MeiG. Dibuat untuk tipe SRT838CX; tipe atau firmware lain mungkin berbeda. Salah mengubah pengaturan jaringan bisa memutus koneksi, jadi gunakan dengan hati-hati.

---

<div align="center">

**Dibuat oleh : Yuki** · dibantu oleh Claude

[github.com/MrTakt/MeigIRA](https://github.com/MrTakt/MeigIRA)

</div>
