package com.mrtakt.meiglink

import org.json.JSONObject
import java.util.Calendar

// Waktu & NTP

/** Urutan sama dengan daftar di web admin; nomor urut adalah nilai ntp_timezone. */
private val zones = listOf(
    "GMT-12:00 Kwajalein", "GMT-11:00 Midway", "GMT-10:00 Hawaii", "GMT-09:00 Alaska",
    "GMT-08:00 Tijuana", "GMT-07:00 Arizona", "GMT-07:00 Mazatlan", "GMT-07:00 Chihuahua",
    "GMT-07:00 Mountain", "GMT-06:00 Central", "GMT-06:00 Mexico City", "GMT-06:00 Saskatchewan",
    "GMT-05:00 Bogota", "GMT-05:00 Eastern", "GMT-05:00 Indiana", "GMT-04:00 La Paz",
    "GMT-04:00 Atlantic", "GMT-04:00 Caracas", "GMT-04:00 Santiago", "GMT-03:30 Newfoundland",
    "GMT-03:00 Argentina/Buenos Aires", "GMT-03:00 Godthab", "GMT-02:00 Cairo", "GMT-01:00 Azores",
    "GMT-01:00 Cape Verde", "GMT Casablanca", "GMT Monrovia", "GMT Greenwich",
    "GMT Dublin", "GMT Lisbon", "GMT London", "GMT+01:00 Amsterdam",
    "GMT+01:00 Belgrade", "GMT+01:00 Brussels", "GMT+01:00 Sarajevo", "GMT+02:00 Athens",
    "GMT+02:00 Istanbul", "GMT+02:00 Minsk", "GMT+02:00 Bucharest", "GMT+02:00 Cairo",
    "GMT+02:00 Harare", "GMT+02:00 Helsinki", "GMT+02:00 Jerusalem", "GMT+03:00 Baghdad",
    "GMT+03:00 Kuwait", "GMT+03:00 Moscow", "GMT+03:00 Volgograd", "GMT+03:00 Nairobi",
    "GMT+03:30 Tehran", "GMT+04:00 Muscat", "GMT+04:00 Baku", "GMT+04:00 Tbilisi",
    "GMT+04:00 Yerevan", "GMT+04:30 Kabul", "GMT+05:00 Karachi", "GMT+05:30 Calcutta",
    "GMT+05:45 Kathmandu", "GMT+06:00 Almaty", "GMT+06:00 Dhaka", "GMT+06:00 Dhaka",
    "GMT+06:30 Rangoon", "GMT+07:00 Novosibirsk", "GMT+07:00 Jakarta", "GMT+07:00 Krasnoyarsk",
    "GMT+08:00 Beijing", "GMT+08:00 Hong Kong", "GMT+08:00 Urumqi", "GMT+08:00 Irkutsk",
    "GMT+08:00 Kuala Lumpur", "GMT+08:00 Perth", "GMT+08:00 Taipei", "GMT+09:00 Tokyo",
    "GMT+09:00 Seoul", "GMT+09:00 Yakutsk", "GMT+09:30 Adelaide", "GMT+09:30 Darwin",
    "GMT+10:00 Brisbane", "GMT+10:00 Canberra", "GMT+10:00 Guam", "GMT+10:00 Hobart",
    "GMT+10:00 Vladivostok", "GMT+11:00 Magadan", "GMT+11:00 Magadan", "GMT+12:00 Auckland",
    "GMT+12:00 Fiji", "GMT+12:00 Kamchatka", "GMT+13:00 Tongatapu", "GMT-04:00 Rico",
    "GMT+09:00 Dili", "GMT-04:00 West", "GMT-03:00 East", "GMT-02:00 DeNoronha",
    "GMT+01:00 Libreville", "GMT+01:00 Lagos"
)

fun MainActivity.sntpPage() {
    val keys = listOf("ntp_current_time", "ntp_enable_state", "ntp_sync_state", "ntp_last_success", "ntp_timezone",
        "ntp_daylight_state", "ntp_daylight_start", "ntp_daylight_end", "ntp_daylight_offset") +
        (1..5).map { "ntp_server_$it" }
    read(*keys.toTypedArray()) { d ->
        val status = card(content)
        heading(status, Glyph.CLOCK, "Waktu router")
        row(status, Glyph.CLOCK, "Sekarang", d.optString("ntp_current_time").ifEmpty { "--" })
        row(status, Glyph.CHECK, "Sinkron", if (d.optString("ntp_sync_state") == "success") "Berhasil" else "Belum")
        row(status, Glyph.CALENDAR, "Terakhir", d.optString("ntp_last_success").ifEmpty { "--" })
        button(status, "Samakan dengan jam HP", Palette.text, Glyph.RESTART) {
            save("Ubah waktu router mengikuti jam HP?", {
                val now = Calendar.getInstance()
                it.write("ntp_set_local_time", JSONObject()
                    .put("year", now.get(Calendar.YEAR).toString())
                    .put("month", (now.get(Calendar.MONTH) + 1).toString())
                    .put("day", now.get(Calendar.DAY_OF_MONTH).toString())
                    .put("hour", now.get(Calendar.HOUR_OF_DAY).toString())
                    .put("min", now.get(Calendar.MINUTE).toString())
                    .put("sec", now.get(Calendar.SECOND).toString()))
            }) { open(Page.SNTP) }
        }

        val c = card(content)
        heading(c, Glyph.SETTINGS, "Pengaturan NTP")
        val auto = toggle(c, "Sinkron otomatis", d.optString("ntp_enable_state") == "enable")
        val zone = choice(c, "Zona waktu", zones.mapIndexed { i, name -> "$i" to name }, d.optString("ntp_timezone"))
        val servers = (1..5).map { input(c, "Server $it", d.optString("ntp_server_$it")) }
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            // pengaturan daylight saving tidak diubah, dikirim kembali apa adanya
            fun keep(key: String, fallback: String) = d.optString(key).ifEmpty { fallback }
            val body = JSONObject()
                .put("ntp_enable_state", if (auto.isChecked) "enable" else "disable")
                .put("ntp_daylight_state", keep("ntp_daylight_state", "disable"))
                .put("ntp_timezone", zone())
                .put("ntp_daylight_start", keep("ntp_daylight_start", "1.1.0/00:00:00"))
                .put("ntp_daylight_end", keep("ntp_daylight_end", "1.1.0/00:00:00"))
                .put("ntp_daylight_offset", keep("ntp_daylight_offset", "00:00:00"))
            servers.forEachIndexed { i, field -> body.put("ntp_server_${i + 1}", field.text.toString().trim()) }
            save("Simpan pengaturan waktu?", { it.write("ntp_set_ntp_params", body) }) { open(Page.SNTP) }
        }
    }
}
