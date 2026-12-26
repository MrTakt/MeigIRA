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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meig.link.data.model.WifiBandConfig
import com.meig.link.ui.components.MinimalCard
import com.meig.link.ui.theme.BrandBlue
import com.meig.link.ui.theme.SurfaceBg
import com.meig.link.ui.theme.TextSecondary

@Composable
fun WifiScreen(
    wifi5g: WifiBandConfig,
    wifi24g: WifiBandConfig,
    wpsStatus: String,
    onSaveBand: (WifiBandConfig) -> Unit,
    onTriggerWps: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Pengaturan Wi-Fi",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Kelola SSID, kata sandi, dan visibilitas pita 5 GHz & 2.4 GHz",
            style = MaterialTheme.typography.bodySmall
        )

        WifiBandCard(initial = wifi5g, onSave = onSaveBand)
        WifiBandCard(initial = wifi24g, onSave = onSaveBand)

        MinimalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("WPS (Push Button)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Status: ${if (wpsStatus == "wps_idle") "Siap" else "Menghubungkan..."}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedButton(
                    onClick = onTriggerWps,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Aktifkan WPS")
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun WifiBandCard(
    initial: WifiBandConfig,
    onSave: (WifiBandConfig) -> Unit
) {
    var enabled by remember(initial) { mutableStateOf(initial.enabled) }
    var ssid by remember(initial) { mutableStateOf(initial.ssid) }
    var password by remember(initial) { mutableStateOf(initial.password) }
    var security by remember(initial) { mutableStateOf(initial.security) }
    var visible by remember(initial) { mutableStateOf(initial.isVisible) }
    var showPass by remember { mutableStateOf(false) }

    val securities = listOf("open", "wpa2", "wpa_wpa2", "wpa2_wpa3", "wpa3")

    MinimalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Wi-Fi ${initial.freqLabel}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Kanal ${initial.channel} • ${initial.bandwidth} • Maks ${initial.maxClients} klien",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(checked = enabled, onCheckedChange = { enabled = it })
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = ssid,
            onValueChange = { ssid = it },
            label = { Text("Nama Wi-Fi (SSID)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))
        if (security != "open") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Kata Sandi Wi-Fi") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPass = !showPass }) {
                        Icon(
                            imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Tampilkan sandi"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        Text("Keamanan", fontSize = 12.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            securities.take(3).forEach { mode ->
                FilterChip(
                    selected = security == mode,
                    onClick = { security = mode },
                    label = { Text(mode.uppercase(), fontSize = 10.sp) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            securities.drop(3).forEach { mode ->
                FilterChip(
                    selected = security == mode,
                    onClick = { security = mode },
                    label = { Text(mode.uppercase(), fontSize = 10.sp) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Siarkan SSID (Terlihat)", fontSize = 14.sp)
            Switch(checked = visible, onCheckedChange = { visible = it })
        }

        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = {
                onSave(
                    initial.copy(
                        enabled = enabled,
                        ssid = ssid.trim(),
                        password = password,
                        security = security,
                        isVisible = visible
                    )
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Simpan Wi-Fi ${initial.freqLabel}", fontWeight = FontWeight.SemiBold)
        }
    }
}
