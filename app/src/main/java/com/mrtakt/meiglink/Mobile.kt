package com.mrtakt.meiglink

import org.json.JSONObject

// Data seluler, batas data, APN, dan PIN SIM

private val onOff = listOf("on" to "Aktif", "off" to "Mati")

fun MainActivity.mobilePage() {
    read("dialup_dataswitch", "dialup_roamswitch", "dialup_apn_retry_switch") { d ->
        fun setting(title: String, key: String, action: String, warning: String) {
            val c = card(content)
            val on = d.optString(key) == "on"
            row(c, Glyph.TOWER, title, if (on) "Aktif" else "Mati")
            button(c, if (on) "Matikan" else "Nyalakan", Palette.accent) {
                save(warning, { it.write(action, JSONObject().put(key, if (on) "off" else "on")) }) { open(Page.MOBILE) }
            }
        }
        setting("Data seluler", "dialup_dataswitch", "dialup_set_dataswitch", "Ubah data seluler? Internet bisa terputus.")
        setting("Roaming data", "dialup_roamswitch", "dialup_set_roamswitch", "Ubah roaming? Roaming bisa dikenai biaya.")
        setting("Coba ulang APN", "dialup_apn_retry_switch", "dialup_set_apn_retry_switch", "Ubah pengaturan coba ulang APN?")
    }
}

fun MainActivity.limitPage() {
    read(
        "statistics_mgmt_switch", "statistics_limit_source", "statistics_limit_unit_source",
        "statistics_threshold_percent", "statistics_overtake_action", "statistics_notify_switch",
        "statistics_auto_clean_switch", "statistics_auto_clean_mode", "statistics_auto_clean_day"
    ) { d ->
        val c = card(content)
        heading(c, Glyph.DATA, "Batas pemakaian")
        row(c, Glyph.INFO, "Pembatasan", if (d.optString("statistics_mgmt_switch") == "on") "Aktif" else "Belum diatur")
        val limit = input(c, "Batas data (1-999)", d.optString("statistics_limit_source"), number = true)
        val unit = choice(c, "Satuan", listOf("MB" to "MB", "GB" to "GB", "TB" to "TB"), d.optString("statistics_limit_unit_source"))
        val threshold = input(c, "Peringatan pada (1-100 %)", d.optString("statistics_threshold_percent"), number = true)
        val over = choice(c, "Jika melewati batas", listOf("0" to "Tidak dibatasi", "2" to "Perlambat kecepatan"),
            d.optString("statistics_overtake_action"))
        val notify = choice(c, "Notifikasi", onOff, d.optString("statistics_notify_switch"))
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            val value = limit.text.toString().toIntOrNull()
            val percent = threshold.text.toString().toIntOrNull()
            if (value == null || value !in 1..999 || percent == null || percent !in 1..100) {
                toast("Batas 1-999 dan peringatan 1-100")
            } else {
                val body = JSONObject()
                    .put("statistics_mgmt_switch", "on")
                    .put("statistics_data_limit", value.toString())
                    .put("statistics_threshold_percent", percent.toString())
                    .put("statistics_data_limit_unit", unit())
                    .put("statistics_overtake_action", over())
                    .put("statistics_notify_switch", notify())
                    .put("statistics_auto_clean_switch", d.optString("statistics_auto_clean_switch"))
                    .put("statistics_auto_clean_mode", d.optString("statistics_auto_clean_mode"))
                    .put("statistics_billing_day", 1)
                if (d.optString("statistics_auto_clean_mode") == "3") {
                    body.put("statistics_auto_clean_day", d.optString("statistics_auto_clean_day"))
                }
                save("Simpan batas data?", { it.write("statistics_set_dsflow", body) }) { open(Page.LIMIT) }
            }
        }
    }
}

/** Satu profil APN: nama,apn,user,password,auth,tipe_ip,jenis */
private class Profile(val index: Int, raw: String) {
    private val parts = raw.split(",").map { it.replace("&#39;", ",").replace("&amp;", "&") }
    private fun part(i: Int) = parts.getOrNull(i).orEmpty()
    val name = part(0)
    val apn = part(1)
    val user = part(2)
    val password = part(3)
    val auth = part(4)
    val ipType = part(5)
    val fixed = part(6) == "preset" || part(6) == "auto"
}

private fun encodeProfile(vararg fields: String) =
    fields.joinToString(",") { it.replace("&", "&amp;").replace(",", "&#39;") } + ",manual"

fun MainActivity.apnPage() {
    val keys = listOf("dialup_profile_default") + (1..30).map { "dialup_profile_$it" }
    read(*keys.toTypedArray()) { d ->
        val active = d.optString("dialup_profile_default")
        for (i in 1..30) {
            val raw = d.optString("dialup_profile_$i")
            if (raw.isEmpty()) continue
            val p = Profile(i, raw)
            val c = card(content)
            heading(c, Glyph.SIM, p.name)
            row(c, Glyph.TOWER, "APN", p.apn)
            if ("$i" == active) row(c, Glyph.CHECK, "Status", "Dipakai")
            button(c, if (p.fixed) "Gunakan profil ini" else "Ubah / gunakan", Palette.accent) { apnEditor(p) }
            if (!p.fixed && "$i" != active) button(c, "Hapus", Palette.bad, Glyph.BLOCK) {
                save("Hapus profil ${p.name}?", { it.write("dialup_del_profile", JSONObject().put("index", i)) }) {
                    open(Page.APN)
                }
            }
        }
        button(content, "Tambah profil", Palette.accent, Glyph.PLUS) { apnEditor(null) }
    }
}

private fun MainActivity.apnEditor(p: Profile?) {
    content.removeAllViews()
    val c = card(content)
    heading(c, Glyph.SIM, if (p == null) "Profil baru" else p.name)
    if (p != null && p.fixed) {
        row(c, Glyph.TOWER, "APN", p.apn)
        label(c, "Profil bawaan tidak bisa diubah.", 13f, Palette.muted)
        button(c, "Gunakan", Palette.accent, Glyph.CHECK) {
            val body = JSONObject().put("index", p.index)
                .put("dialup_profile", encodeProfile(p.name, p.apn, p.user, p.password, p.auth, p.ipType))
            save("Gunakan profil ${p.name}? Internet tersambung ulang.", { it.write("dialup_set_profile", body) }) {
                open(Page.APN)
            }
        }
    } else {
        val name = if (p == null) input(c, "Nama profil", "") else null
        val apn = input(c, "APN", p?.apn ?: "")
        val user = input(c, "Username", p?.user ?: "")
        val pass = input(c, "Password", p?.password ?: "", secret = true)
        val auth = choice(c, "Autentikasi",
            listOf("none" to "Tidak ada", "pap" to "PAP", "chap" to "CHAP", "pap_chap" to "Otomatis"), p?.auth ?: "none")
        val ip = choice(c, "Tipe IP",
            listOf("ipv4" to "IPv4", "ipv6" to "IPv6", "ipv4v6" to "IPv4 & IPv6"), p?.ipType ?: "ipv4v6")
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            val title = p?.name ?: name!!.text.toString().trim()
            if (title.isEmpty() || title.length > 31 || apn.text.toString().isBlank()) {
                toast("Isi nama (maksimal 31 huruf) dan APN")
            } else {
                val body = JSONObject().put("dialup_profile", encodeProfile(
                    title, apn.text.toString().trim(), user.text.toString().trim(), pass.text.toString(), auth(), ip()))
                if (p != null) body.put("index", p.index)
                val action = if (p == null) "dialup_add_profile" else "dialup_set_profile"
                save("Simpan profil APN? Internet bisa tersambung ulang.", { it.write(action, body) }) { open(Page.APN) }
            }
        }
    }
    button(c, "Batal", Palette.text) { open(Page.APN) }
}

fun MainActivity.pinPage() {
    read("mnet_sim_pin_protect", "mnet_sim_pin_rtimes") { d ->
        val enabled = d.optString("mnet_sim_pin_protect") == "enable"
        val c = card(content)
        heading(c, Glyph.LOCK, "Kunci PIN SIM")
        row(c, Glyph.LOCK, "Status", if (enabled) "Aktif" else "Mati")
        row(c, Glyph.INFO, "Sisa percobaan", d.optString("mnet_sim_pin_rtimes"))
        label(c, "Salah berulang kali akan mengunci SIM dan butuh kode PUK.", 13f, Palette.warn)
        val pin = input(c, "PIN saat ini", "", secret = true, number = true)
        fun valid(value: String) = value.length in 4..8 && value.all { it.isDigit() }
        button(c, if (enabled) "Matikan kunci PIN" else "Aktifkan kunci PIN", Palette.accent) {
            val code = pin.text.toString()
            if (!valid(code)) toast("PIN 4-8 angka") else {
                val body = JSONObject().put("mnet_sim_pin_protect", if (enabled) "disable" else "enable")
                    .put("mnet_sim_pin", code)
                save("Lanjutkan?", { it.write("mnet_sim_pin_protect_set", body) }) { open(Page.PIN) }
            }
        }
        if (enabled) {
            val new = input(c, "PIN baru", "", secret = true, number = true)
            val again = input(c, "Ulangi PIN baru", "", secret = true, number = true)
            button(c, "Ganti PIN", Palette.text) {
                val old = pin.text.toString()
                val value = new.text.toString()
                if (!valid(old) || !valid(value) || value != again.text.toString()) {
                    toast("Periksa PIN lama, PIN baru, dan ulangannya")
                } else {
                    val body = JSONObject().put("mnet_sim_opin", old).put("mnet_sim_npin", value)
                    save("Ganti PIN SIM?", { it.write("mnet_sim_pin_modify", body) }) { open(Page.PIN) }
                }
            }
        }
    }
}
