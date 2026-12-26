# MeiGLink — Aplikasi Android Manajemen Router MeiG 5G CPE

Aplikasi Android berbasis **Kotlin + Jetpack Compose (Material 3)** dengan tampilan modern dan minimalis terinspirasi dari **Huawei AI Life / HiLink**, dirancang berdasarkan endpoint yang diekstrak langsung dari file tangkapan `192.168.1.1.har`.

## Cara Membuka & Build
1. Ekstrak `MeiGLink-Android.zip`.
2. Buka folder `MeiGLink` di **Android Studio (Ladybug / terbaru)** dengan JDK 17.
3. Tunggu Gradle Sync selesai (membutuhkan koneksi internet untuk mengunduh dependensi).
4. Sambungkan ponsel Android ke Wi-Fi router `192.168.1.1`, lalu jalankan **Run**.
5. Jika belum terhubung ke router, gunakan tombol **Coba Mode Demo (Offline)** pada layar login untuk melihat seluruh antarmuka dengan data simulasi.

## Fitur Utama
- **Beranda**: Topologi visual (`Internet → 5G CPE → Perangkat`), kecepatan unduh/unggah real-time (polling 3 detik), kontrol cepat (Data Seluler, Roaming, Wi-Fi), metrik RF 5G NR / LTE (RSRP, RSRQ, SINR, Band, PCI), serta grafik penggunaan data 7 hari.
- **Perangkat**: Daftar klien terhubung dari `/action/router_get_hosts_info` yang digabung dengan RSSI dari `/action/wifi_get_client_rssi`, lengkap dengan tombol **Blokir / Buka Blokir**.
- **Wi-Fi**: Pengaturan terpisah untuk pita **5 GHz** (`index 0`) dan **2.4 GHz** (`index 1`) mencakup aktif/nonaktif, SSID, kata sandi, keamanan (`open`, `wpa2`, `wpa_wpa2`, `wpa2_wpa3`, `wpa3`), visibilitas SSID, dan tombol **WPS (PBC)**.
- **Pengaturan**: Informasi sistem (Gateway, DHCP, DNS, WAN IP, Cell ID, Uptime, status firmware), toggle Data/Roaming/UPnP, pilihan bahasa web UI (`id_id` / `en_us`), reset statistik data, dan reboot router.

## Endpoint Terverifikasi dari HAR
- Autentikasi & Sesi: `GET /goform/x_csrf_token`, `POST /goform/sync`, `POST /goform/login`, `POST /goform/get_login_info`, `POST /action/logout`
- Pembacaan Status & Data: `POST /action/get_mgdb_params`, `POST /goform/get_mgdb_params`, `POST /config/global/config.xml`, `POST /action/router_get_hosts_info`, `POST /action/wifi_get_client_rssi`, `POST /action/mnet_get_ca_list`
- Perubahan Konfigurasi: `POST /action/wifi_set_basic_params`, `POST /action/router_set_hosts_block_sta_params`, `POST /action/dialup_set_dataswitch`, `POST /action/dialup_set_roamswitch`, `POST /action/router_set_upnp_cfg_params`, `POST /action/wifi_wps_connect`, `POST /action/statistics_clear_dsflow`, `POST /goform/set_current_language`, `GET /action/reboot`

## Catatan Penting
- **Rotasi CSRF & Cookie**: `CsrfSessionInterceptor` otomatis menyimpan dan memperbarui `X-Csrf-Token` dari setiap header response serta mengelola cookie `-webs-session-`.
- **Enkripsi Payload**: File `MeiGCrypto.kt` adalah port dari `js/encryption.js`. Pada HAR saat ini `<encrypt>0</encrypt>`, sehingga request dikirim sebagai JSON biasa.
- **Hashing Login (`login.js`)**: File `login.js` tidak ikut terekam karena rekaman HAR dimulai pada `/goform/sync`. Layar login menyediakan pilihan mode hashing (`MD5`, `SHA256_FIRST32`, `RAW`) serta kolom override hex apabila firmware menggunakan skema salt/hash khusus.
- **Rumus RF 3GPP**: Diport langsung dari `js/rfparamters.js` (`nr5g`: `RSRP = raw - 157`, `RSRQ = (raw - 1)/2 - 43`, `SNR = (raw - 1)/2 - 23`).
- Tidak ada kredensial, password Wi-Fi, atau MAC asli dari HAR yang disimpan di dalam kode sumber.
