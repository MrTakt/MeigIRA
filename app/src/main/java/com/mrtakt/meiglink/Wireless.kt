package com.mrtakt.meiglink

import org.json.JSONObject

// Wi-Fi, Wi-Fi lanjutan, WPS, dan filter MAC

private fun bandName(index: Int) = if (index == 0) "5 GHz" else "2.4 GHz"

fun MainActivity.wifiPage() {
    val fields = listOf("wifi_state_", "wifi_ssid_", "wifi_security_", "xmg_wifi_psk_",
        "wifi_broadcast_ssid_", "wifi_max_client_")
    val keys = listOf("wifi_encrypt_support_list") + (0..1).flatMap { i -> fields.map { it + i } }
    read(*keys.toTypedArray()) { d ->
        val names = mapOf("open" to "Tanpa password", "wpa2" to "WPA2", "wpa_wpa2" to "WPA/WPA2",
            "wpa2_wpa3" to "WPA2/WPA3", "wpa3" to "WPA3")
        val securities = d.optString("wifi_encrypt_support_list").split(",").filter { it.isNotEmpty() }
            .map { it to (names[it] ?: it) }
        for (i in listOf(1, 0)) {
            val c = card(content)
            heading(c, Glyph.WIFI, bandName(i))
            val on = toggle(c, "Aktif", d.optString("wifi_state_$i") == "ap_enable")
            val hidden = toggle(c, "Sembunyikan nama Wi-Fi", d.optString("wifi_broadcast_ssid_$i") == "hidden")
            val ssid = input(c, "Nama Wi-Fi", d.optString("wifi_ssid_$i"))
            val security = choice(c, "Keamanan", securities, d.optString("wifi_security_$i"))
            val psk = input(c, "Password Wi-Fi", d.optString("wifi_psk_$i"), secret = true)
            val max = input(c, "Maksimal perangkat", d.optString("wifi_max_client_$i"), number = true)
            button(c, "Simpan ${bandName(i)}", Palette.accent, Glyph.CHECK) {
                val name = ssid.text.toString().trim()
                val key = psk.text.toString()
                val type = security()
                val clients = max.text.toString().toIntOrNull()
                when {
                    name.isEmpty() || name.toByteArray().size > 32 -> toast("Nama Wi-Fi harus 1-32 karakter")
                    name == d.optString("wifi_ssid_${1 - i}") -> toast("Nama 2.4 dan 5 GHz harus berbeda")
                    type != "open" && key.length !in 8..63 -> toast("Password harus 8-63 karakter")
                    clients == null || clients !in 1..32 -> toast("Maksimal perangkat tidak valid")
                    else -> {
                        val body = JSONObject()
                            .put("wifi_state_$i", if (on.isChecked) "ap_enable" else "ap_disable")
                            .put("wifi_ssid_$i", name)
                            .put("wifi_security_$i", type)
                            .put("wifi_psk_$i", key)
                            .put("wifi_broadcast_ssid_$i", if (hidden.isChecked) "hidden" else "visible")
                            .put("wifi_max_client_$i", clients.toString())
                        save("Simpan? Wi-Fi bisa terputus sebentar.", { it.write("wifi_set_basic_params", body) })
                    }
                }
            }
        }
    }
}

fun MainActivity.wifiAdvancedPage() {
    val fields = listOf("wifi_band_", "wifi_bandwidth_", "wifi_channel_", "wifi_80211_mode_", "wifi_channel_list_")
    val keys = (0..1).flatMap { i -> fields.map { it + i } }
    read(*keys.toTypedArray()) { d ->
        for (i in listOf(1, 0)) {
            val band = d.optString("wifi_band_$i")
            val five = band.startsWith("5")
            val c = card(content)
            heading(c, Glyph.WIFI, bandName(i))
            val modes = if (five) listOf("a" to "802.11a", "n" to "802.11a/n", "ac" to "802.11a/n/ac")
            else listOf("b" to "802.11b", "g" to "802.11b/g", "n" to "802.11b/g/n")
            val mode = choice(c, "Mode", modes, d.optString("wifi_80211_mode_$i"))
            val widths = mutableListOf("auto" to "Otomatis", "20M" to "20 MHz", "40M" to "40 MHz")
            if (five) widths.add("80M" to "80 MHz")
            val width = choice(c, "Lebar kanal", widths, d.optString("wifi_bandwidth_$i"))
            val channels = d.optString("wifi_channel_list_$i").split(",").filter { it.isNotEmpty() }
                .map { it to (if (it == "0") "Otomatis" else it) }
            val channel = choice(c, "Kanal", channels, d.optString("wifi_channel_$i"))
            button(c, "Simpan ${bandName(i)}", Palette.accent, Glyph.CHECK) {
                // mode lama hanya mendukung lebar tertentu
                val m = mode()
                val w = width()
                if ((m in listOf("a", "b", "g") && w != "20M") || (m == "n" && w == "80M")) {
                    toast("Lebar kanal tidak didukung mode ini")
                } else {
                    val body = JSONObject()
                        .put("wifi_advanced_index", band)
                        .put("wifi_band", "$i")
                        .put("wifi_80211_mode_$i", m)
                        .put("wifi_bandwidth_$i", w)
                        .put("wifi_channel_$i", channel())
                    save("Simpan? Wi-Fi bisa terputus sebentar.", { it.write("wifi_set_advanced_params", body) })
                }
            }
        }
    }
}

fun MainActivity.wpsPage() {
    read("wifi_wps_enable_state", "wifi_wps_status") { d ->
        val enabled = d.optString("wifi_wps_enable_state") == "wps_enable"
        val c = card(content)
        heading(c, Glyph.RESTART, "WPS")
        row(c, Glyph.INFO, "WPS", if (enabled) "Aktif" else "Mati")
        row(c, Glyph.INFO, "Status", d.optString("wifi_wps_status"))
        button(c, if (enabled) "Matikan WPS" else "Nyalakan WPS", Palette.text) {
            val body = JSONObject().put("wifi_wps_enable_state", if (enabled) "wps_disable" else "wps_enable")
            save("Ubah WPS? Wi-Fi bisa terputus sebentar.", { it.write("wifi_set_wps_status", body) }) { open(Page.WPS) }
        }
        if (enabled) {
            button(c, "Sambungkan dengan tombol (PBC)", Palette.accent, Glyph.WIFI) {
                save("Mulai WPS sekarang?", {
                    it.write("wifi_wps_connect", JSONObject().put("wifi_wps_mode", "pbc"))
                }) { open(Page.WPS) }
            }
            val pin = input(c, "PIN dari perangkat", "", number = true)
            button(c, "Sambungkan dengan PIN", Palette.text) {
                val code = pin.text.toString()
                if (code.length != 4 && code.length != 8) toast("PIN 4 atau 8 angka") else {
                    val body = JSONObject().put("wifi_wps_mode", "sta_pin").put("wifi_wps_pin_value", code)
                    save("Mulai WPS sekarang?", { it.write("wifi_wps_connect", body) }) { open(Page.WPS) }
                }
            }
        }
    }
}

private val macPattern = Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")

fun isMac(value: String) = macPattern.matches(value)

fun MainActivity.macFilterPage() {
    read("wifi_macfilter_mode", "wifi_macfilter_accept_list", "wifi_macfilter_deny_list") { d ->
        val c = card(content)
        heading(c, Glyph.BLOCK, "Filter MAC Wi-Fi")
        val mode = choice(c, "Mode", listOf("acl_disable" to "Mati", "deny" to "Daftar blokir", "accept" to "Daftar izin"),
            d.optString("wifi_macfilter_mode"))
        label(c, "Satu alamat MAC per baris, maksimal 8. Pada daftar izin, masukkan juga MAC HP ini.", 13f, Palette.warn)
        fun list(title: String, key: String) = input(c, title, d.optString(key).replace(";", " ")).also {
            it.setSingleLine(false)
            it.minLines = 2
        }
        val deny = list("Daftar blokir", "wifi_macfilter_deny_list")
        val accept = list("Daftar izin", "wifi_macfilter_accept_list")
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            fun parse(text: String) = text.uppercase().split(Regex("[\\s;,]+")).filter { it.isNotEmpty() }
            val selected = mode()
            val entries = if (selected == "accept") parse(accept.text.toString()) else parse(deny.text.toString())
            when {
                selected != "acl_disable" && (entries.size > 8 || !entries.all { isMac(it) }) ->
                    toast("Periksa format MAC (AA:BB:CC:DD:EE:FF), maksimal 8")
                selected == "accept" && entries.isEmpty() -> toast("Daftar izin tidak boleh kosong")
                else -> {
                    val body = JSONObject().put("wifi_macfilter_mode", selected)
                    if (selected == "deny") body.put("wifi_macfilter_deny_list", entries.joinToString(";"))
                    if (selected == "accept") body.put("wifi_macfilter_accept_list", entries.joinToString(";"))
                    save("Simpan filter MAC? Perangkat bisa terputus.", { it.write("wifi_set_macfilter_params", body) }) {
                        open(Page.MAC_FILTER)
                    }
                }
            }
        }
    }
}
