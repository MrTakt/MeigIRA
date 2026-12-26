package com.meig.link.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meig.link.data.model.RouterDashboardState
import com.meig.link.ui.components.MinimalCard
import com.meig.link.ui.theme.HairlineBorder
import com.meig.link.ui.theme.StatusRed
import com.meig.link.ui.theme.SurfaceBg
import com.meig.link.ui.theme.TextSecondary
import com.meig.link.util.FormatUtils

@Composable
fun SettingsScreen(
    state: RouterDashboardState,
    onToggleData: (Boolean) -> Unit,
    onToggleRoam: (Boolean) -> Unit,
    onToggleUpnp: (Boolean) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onClearStatistics: () -> Unit,
    onReboot: () -> Unit,
    onLogout: () -> Unit
) {
    var showRebootDialog by remember { mutableStateOf(false) }
    var showResetStatsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Pengaturan",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        MinimalCard {
            Text("Informasi Router", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            InfoRow("Perangkat", state.deviceTitle)
            InfoRow("Gateway LAN", state.lanGateway)
            InfoRow("Rentang DHCP", state.dhcpRange)
            InfoRow("DNS", state.dnsServers)
            InfoRow("IP WAN", state.wanIp)
            InfoRow("Cell ID", state.rfMetrics.cellId)
            InfoRow("Uptime", FormatUtils.formatDuration(state.uptimeSec))
            InfoRow("Status Firmware", state.fotaStatus.ifBlank { "-" })
        }

        MinimalCard {
            Text("Jaringan & Layanan", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow("Data Seluler", state.dataSwitchOn, onToggleData)
            HorizontalDivider(color = HairlineBorder)
            ToggleRow("Roaming Data", state.roamSwitchOn, onToggleRoam)
            HorizontalDivider(color = HairlineBorder)
            ToggleRow("UPnP", state.upnpEnabled, onToggleUpnp)
        }

        MinimalCard {
            Text("Bahasa Web UI Router", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.languageCode == "id_id",
                    onClick = { onChangeLanguage("id_id") },
                    label = { Text("Indonesia") }
                )
                FilterChip(
                    selected = state.languageCode == "en_us",
                    onClick = { onChangeLanguage("en_us") },
                    label = { Text("English") }
                )
            }
        }

        MinimalCard {
            Text("Pemeliharaan", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showResetStatsDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset Statistik Data")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { showRebootDialog = true },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mulai Ulang (Reboot) Router", fontWeight = FontWeight.SemiBold)
            }
        }

        OutlinedButton(
            onClick = onLogout,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Keluar dari Sesi")
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showRebootDialog) {
        AlertDialog(
            onDismissRequest = { showRebootDialog = false },
            title = { Text("Reboot Router?") },
            text = { Text("Koneksi internet akan terputus sementara selama 1–2 menit.") },
            confirmButton = {
                TextButton(onClick = {
                    showRebootDialog = false
                    onReboot()
                }) {
                    Text("Reboot", color = StatusRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebootDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showResetStatsDialog) {
        AlertDialog(
            onDismissRequest = { showResetStatsDialog = false },
            title = { Text("Reset Statistik Data?") },
            text = { Text("Total penggunaan data pada router akan direset ke nol.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetStatsDialog = false
                    onClearStatistics()
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetStatsDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 13.sp, color = TextSecondary)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
