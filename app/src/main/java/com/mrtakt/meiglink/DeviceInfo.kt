package com.mrtakt.meiglink

import org.json.JSONObject

// Info perangkat: data yang sama dengan halaman "Device Information" di web admin

private val fields = listOf(
    "device_manufacturer" to "Pabrikan",
    "device_product_name" to "Nama perangkat",
    "device_sn" to "Nomor seri",
    "device_software_version" to "Versi software",
    "device_modem_inter_version" to "Versi modem",
    "device_ap_version" to "Versi AP",
    "device_hardware_version" to "Versi hardware",
    "ftm_device_mac" to "Alamat MAC",
    "device_imei" to "IMEI",
    "mnet_sim_imsi" to "IMSI",
    "mnet_sim_iccid" to "ICCID",
    "device_meid" to "MEID"
)

private class DeviceData(val info: JSONObject, val state: JSONObject?)

fun MainActivity.deviceInfoPage() {
    load(key = "info", job = { client ->
        val info = client.get(*(fields.map { it.first } + "ftm_wan_mac_0").toTypedArray())
        DeviceData(info, runCatching { client.read("get_device_state") }.getOrNull())
    }) { result ->
        fun value(key: String): String {
            val text = result.info.optString(key)
            return if (text.isEmpty() && key == "ftm_device_mac") result.info.optString("ftm_wan_mac_0") else text
        }
        // nama di atas, nilai di bawah, agar nomor panjang tetap rapi
        val c = card(content)
        for ((key, name) in fields) {
            val text = value(key)
            if (text.isEmpty()) continue
            label(c, name, 12f, Palette.muted)
            label(c, if (key == "ftm_device_mac") text.uppercase() else text, 15f, bold = true).apply {
                setTextIsSelectable(true)
                setPadding(0, 0, 0, dp(8))
            }
        }
        result.state?.let {
            val s = card(content)
            row(s, Glyph.CLOCK, "Router aktif", duration(it.optLong("uptime", -1)))
            row(s, Glyph.DEVICE, "Jumlah proses", it.optString("procs"))
        }
    }
}
