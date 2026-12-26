package com.meig.link.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meig.link.data.api.RfSignalParser
import com.meig.link.data.model.RouterDashboardState
import com.meig.link.ui.components.MetricItem
import com.meig.link.ui.components.MinimalCard
import com.meig.link.ui.components.SignalBars
import com.meig.link.ui.components.StatusPill
import com.meig.link.ui.theme.BrandBlue
import com.meig.link.ui.theme.BrandBlueSoft
import com.meig.link.ui.theme.HairlineBorder
import com.meig.link.ui.theme.StatusAmber
import com.meig.link.ui.theme.StatusAmberSoft
import com.meig.link.ui.theme.StatusGreen
import com.meig.link.ui.theme.StatusGreenSoft
import com.meig.link.ui.theme.StatusRed
import com.meig.link.ui.theme.StatusRedSoft
import com.meig.link.ui.theme.SurfaceBg
import com.meig.link.ui.theme.TextSecondary
import com.meig.link.util.FormatUtils
import java.util.Locale

@Composable
fun HomeScreen(
    state: RouterDashboardState,
    onToggleData: (Boolean) -> Unit,
    onToggleRoam: (Boolean) -> Unit,
    onNavigateDevices: () -> Unit,
    onNavigateWifi: () -> Unit
) {
    val isConnected = state.dialupStatus.equals("connected", ignoreCase = true)
    val bars = RfSignalParser.signalBars(state.signalLevel)
    val modeLabel = when (state.networkMode.lowercase()) {
        "nr5g" -> "5G NR"
        "nsa" -> "5G NSA"
        "lte" -> "4G LTE"
        else -> state.networkMode.uppercase()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header bergaya Huawei AI Life
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = state.deviceTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${state.operatorName} • Uptime ${FormatUtils.formatDuration(state.uptimeSec)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            StatusPill(
                label = if (isConnected) "Terhubung" else "Terputus",
                containerColor = if (isConnected) StatusGreenSoft else StatusRedSoft,
                contentColor = if (isConnected) StatusGreen else StatusRed
            )
        }

        // Hero Card Topologi + Kecepatan Real-Time
        MinimalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopologyNode(
                    icon = Icons.Rounded.Public,
                    title = "Internet",
                    subtitle = modeLabel,
                    tint = if (isConnected) StatusGreen else StatusRed,
                    bg = if (isConnected) StatusGreenSoft else StatusRedSoft
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .padding(horizontal = 8.dp)
                        .background(if (isConnected) StatusGreen else HairlineBorder)
                )
                TopologyNode(
                    icon = Icons.Rounded.Router,
                    title = "5G CPE",
                    subtitle = state.lanGateway,
                    tint = BrandBlue,
                    bg = BrandBlueSoft
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .padding(horizontal = 8.dp)
                        .background(BrandBlue.copy(alpha = 0.45f))
                )
                TopologyNode(
                    icon = Icons.Rounded.Devices,
                    title = "${state.devices.size} Unit",
                    subtitle = "Aktif",
                    tint = BrandBlue,
                    bg = BrandBlueSoft
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = HairlineBorder)
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SpeedStat(
                    icon = Icons.Rounded.ArrowDownward,
                    label = "Unduh",
                    value = FormatUtils.formatSpeed(state.rxBytesPerSec),
                    color = StatusGreen
                )
                SpeedStat(
                    icon = Icons.Rounded.ArrowUpward,
                    label = "Unggah",
                    value = FormatUtils.formatSpeed(state.txBytesPerSec),
                    color = BrandBlue
                )
            }
        }

        // Kontrol Cepat
        MinimalCard {
            Text(text = "Kontrol Cepat", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.dataSwitchOn,
                    onClick = { onToggleData(!state.dataSwitchOn) },
                    label = { Text("Data Seluler") },
                    leadingIcon = {
                        Icon(Icons.Rounded.CellTower, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
                FilterChip(
                    selected = state.roamSwitchOn,
                    onClick = { onToggleRoam(!state.roamSwitchOn) },
                    label = { Text("Roaming") }
                )
                FilterChip(
                    selected = state.wifi24g.enabled || state.wifi5g.enabled,
                    onClick = onNavigateWifi,
                    label = { Text("Wi-Fi") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        // Kartu Kualitas Sinyal 5G / RF
        MinimalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Sinyal Seluler ($modeLabel)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Band ${state.rfMetrics.band} • PCI ${state.rfMetrics.pci}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.caStatus.equals("on", ignoreCase = true)) {
                        StatusPill("CA+", StatusAmberSoft, StatusAmber)
                    }
                    SignalBars(bars = bars)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MetricItem(
                    label = "RSRP",
                    value = state.rfMetrics.rsrpDbm?.let { String.format(Locale.US, "%.1f dBm", it) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MetricItem(
                    label = "RSRQ",
                    value = state.rfMetrics.rsrqDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MetricItem(
                    label = "SINR",
                    value = state.rfMetrics.sinrDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MetricItem(label = "IP WAN", value = state.wanIp, modifier = Modifier.weight(1f))
                MetricItem(label = "SIM", value = state.simStatus.uppercase(), modifier = Modifier.weight(1f))
            }
        }

        // Ringkasan Penggunaan Data + Grafik 7 Hari
        MinimalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Penggunaan Data", style = MaterialTheme.typography.titleMedium)
                    Text(text = "Total tercatat pada router", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = FormatUtils.formatBytes(state.totalDataUsedBytes),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = BrandBlue
                )
            }

            if (state.dailyUsageBytes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                UsageBarChart(values = state.dailyUsageBytes)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("H-6", fontSize = 10.sp, color = TextSecondary)
                    Text("H-3", fontSize = 10.sp, color = TextSecondary)
                    Text("Hari Ini", fontSize = 10.sp, color = TextSecondary)
                }
            }
        }

        // Shortcut Perangkat Terhubung
        Surface(
            onClick = onNavigateDevices,
            shape = RoundedCornerShape(16.dp),
            color = BrandBlueSoft,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.devices.size} perangkat sedang terhubung",
                    color = BrandBlue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Kelola →",
                    color = BrandBlue,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TopologyNode(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    bg: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(text = subtitle, fontSize = 10.sp, color = TextSecondary)
    }
}

@Composable
private fun SpeedStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(text = label, fontSize = 11.sp, color = TextSecondary)
            Text(text = value, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun UsageBarChart(values: List<Long>) {
    val maxVal = (values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val count = values.size
        val gap = 12.dp.toPx()
        val barWidth = (size.width - gap * (count - 1)) / count
        values.forEachIndexed { idx, value ->
            val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
            val barHeight = size.height * ratio
            val x = idx * (barWidth + gap)
            val y = size.height - barHeight
            drawRoundRect(
                color = if (idx == count - 1) BrandBlue else BrandBlue.copy(alpha = 0.30f),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
        }
    }
}
