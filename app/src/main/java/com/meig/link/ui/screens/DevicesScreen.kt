package com.meig.link.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meig.link.data.model.ConnectedDevice
import com.meig.link.ui.components.MinimalCard
import com.meig.link.ui.components.StatusPill
import com.meig.link.ui.theme.BrandBlue
import com.meig.link.ui.theme.BrandBlueSoft
import com.meig.link.ui.theme.StatusGreen
import com.meig.link.ui.theme.StatusGreenSoft
import com.meig.link.ui.theme.StatusRed
import com.meig.link.ui.theme.StatusRedSoft
import com.meig.link.ui.theme.SurfaceBg
import com.meig.link.ui.theme.TextSecondary
import com.meig.link.util.FormatUtils

@Composable
fun DevicesScreen(
    devices: List<ConnectedDevice>,
    onToggleBlock: (ConnectedDevice) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Perangkat Terhubung",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${devices.size} perangkat aktif terdeteksi di jaringan lokal",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
        )

        if (devices.isEmpty()) {
            MinimalCard {
                Text(
                    text = "Belum ada perangkat terhubung.",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(devices, key = { it.mac }) { device ->
                    DeviceCard(device = device, onToggleBlock = { onToggleBlock(device) })
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: ConnectedDevice,
    onToggleBlock: () -> Unit
) {
    val isDesktop = device.hostname.contains("laptop", ignoreCase = true) ||
        device.hostname.contains("pc", ignoreCase = true) ||
        device.hostname.contains("tv", ignoreCase = true)

    MinimalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (device.isBlocked) StatusRedSoft else BrandBlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDesktop) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                    contentDescription = null,
                    tint = if (device.isBlocked) StatusRed else BrandBlue
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.hostname,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    StatusPill(
                        label = if (device.isBlocked) "Diblokir" else device.band.uppercase(),
                        containerColor = if (device.isBlocked) StatusRedSoft else StatusGreenSoft,
                        contentColor = if (device.isBlocked) StatusRed else StatusGreen
                    )
                }
                Text(
                    text = "${device.ip} • ${device.mac}",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                val rssiText = device.rssiDbm?.let { "$it dBm (${FormatUtils.rssiLabel(it)})" } ?: "Kabel/N/A"
                Text(
                    text = "Sinyal: $rssiText • Online ${FormatUtils.formatDuration(device.uptimeSec)}",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            IconButton(onClick = onToggleBlock) {
                Icon(
                    imageVector = if (device.isBlocked) Icons.Rounded.CheckCircleOutline else Icons.Rounded.Block,
                    contentDescription = if (device.isBlocked) "Buka blokir" else "Blokir",
                    tint = if (device.isBlocked) StatusGreen else StatusRed
                )
            }
        }
    }
}
