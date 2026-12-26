package com.meig.link.data.api

import com.meig.link.data.model.RfMetrics

/**
 * Konversi nilai mentah parameter RF dari `js/rfparamters.js` MeiG 5G CPE.
 */
object RfSignalParser {

    fun parse(networkMode: String, raw: Map<String, String>): RfMetrics {
        val isNr5g = networkMode.equals("nr5g", ignoreCase = true)

        val rsrpRaw = raw["mnet_rsrp"]?.toFloatOrNull() ?: 0f
        val rsrqRaw = raw["mnet_rsrq"]?.toFloatOrNull() ?: 0f
        val snrRaw = raw["mnet_snr"]?.toFloatOrNull() ?: 0f
        val sinrRaw = raw["mnet_sinr"]?.toFloatOrNull()
        val rssiRaw = raw["mnet_rssi"]?.toFloatOrNull() ?: 0f

        val rsrpDbm = when {
            rsrpRaw == 0f -> null
            isNr5g -> rsrpRaw - 157f
            else -> rsrpRaw - 141f
        }
        val rsrqDb = when {
            rsrqRaw == 0f -> null
            isNr5g -> (rsrqRaw - 1f) / 2f - 43f
            else -> (rsrqRaw - 40f) / 2f
        }
        val snrDb = when {
            sinrRaw != null -> sinrRaw
            snrRaw == 0f -> null
            isNr5g -> (snrRaw - 1f) / 2f - 23f
            else -> (snrRaw * 2f - 202f) / 10f
        }
        val rssiDbm = if (rssiRaw == 0f) null else rssiRaw - 111f

        return RfMetrics(
            rsrpDbm = rsrpDbm,
            rsrqDb = rsrqDb,
            sinrDb = snrDb,
            rssiDbm = rssiDbm,
            band = raw["mnet_wnw_band"].orEmpty().ifBlank { "-" },
            pci = raw["mnet_wnw_pci"].orEmpty().ifBlank { "-" },
            cellId = raw["mnet_wnw_cellid"].orEmpty().ifBlank { "-" }
        )
    }

    fun signalBars(level: String): Int {
        return when (level.lowercase()) {
            "perfect", "excellent" -> 5
            "good" -> 4
            "moderate", "normal" -> 3
            "poor", "weak" -> 2
            "bad" -> 1
            else -> 0
        }
    }
}
