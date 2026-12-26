package com.ihvbd.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.data.BoardStatsCodec
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.SlowDown
import com.ihvbd.controller.protocol.TelemetryParser
import com.ihvbd.controller.ui.theme.Amber
import com.ihvbd.controller.ui.theme.Cyan
import com.ihvbd.controller.ui.theme.Mint
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Panel
import com.ihvbd.controller.ui.theme.Rose

@Composable
fun DashboardScreen(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
    wide: Boolean,
) {
    val unit = if (state.displayMph) "mph" else "km/h"
    val distUnit = if (state.displayMph) "mi" else "km"
    val connected = state.linkState == LinkState.CONNECTED
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DashboardHeader(state, viewModel)
        if (state.lowBatteryVisible) {
            LowBatteryBanner(
                battery = state.telemetry.batteryPercent,
                onDismiss = viewModel::dismissLowBattery,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Panel),
            contentAlignment = Alignment.Center,
        ) {
            SpeedGauge(
                speed = state.speed,
                unit = unit,
                size = if (wide) 220.dp else 176.dp,
            )
        }
        MetricsStrip(
            battery = state.telemetry.batteryPercent,
            estimateLabel = state.batteryEstimateLabel,
            odometer = state.odometer,
            trip = state.trip,
            distUnit = distUnit,
        )
        StatsStrip(
            topSpeed = TelemetryParser.displaySpeed(state.activeBoardStats.topSpeedRaw, state.displayMph),
            unit = unit,
            sessionLabel = BoardStatsCodec.formatSessionTime(state.sessionElapsedMs),
            onOpen = viewModel::openBoardStats,
        )
        ControlsCard(state, viewModel, connected)
    }
}

@Composable
private fun DashboardHeader(state: HoverUiState, viewModel: HoverboardViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Dashboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                state.activeNickname,
                color = Cyan,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Cyan.copy(alpha = 0.16f))
                    .clickable(onClick = viewModel::openBoardSwitcher)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        StatusPill(state.linkState, compactStatus(state))
        Spacer(Modifier.width(4.dp))
        if (state.linkState == LinkState.CONNECTED) {
            IconButton(onClick = viewModel::disconnect) {
                Icon(Icons.Outlined.LinkOff, contentDescription = "Disconnect")
            }
        } else {
            IconButton(onClick = viewModel::openBoardSwitcher) {
                Icon(Icons.AutoMirrored.Outlined.BluetoothSearching, contentDescription = "Boards")
            }
            IconButton(onClick = viewModel::reconnect) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reconnect")
            }
        }
    }
}

@Composable
private fun LowBatteryBanner(battery: Int?, onDismiss: () -> Unit) {
    val color = if ((battery ?: 0) <= 15) Rose else Amber
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Low battery ${battery ?: "—"}%",
            color = color,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss low battery", tint = color)
        }
    }
}

@Composable
private fun MetricsStrip(
    battery: Int?,
    estimateLabel: String,
    odometer: Float,
    trip: Float,
    distUnit: String,
) {
    val batteryColor = when {
        battery == null -> Mute
        battery <= 15 -> Rose
        battery <= 35 -> Amber
        else -> Mint
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1.15f)) {
            Text("Battery", color = Mute, style = MaterialTheme.typography.labelMedium)
            Text(
                if (battery == null) "—" else "$battery%",
                color = batteryColor,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(estimateLabel, color = Mute, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (battery ?: 0) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = batteryColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        MetricCell("Odometer", "%.1f %s".format(odometer, distUnit), Modifier.weight(1f))
        MetricCell("Trip", "%.1f %s".format(trip, distUnit), Modifier.weight(1f))
    }
}

@Composable
private fun StatsStrip(
    topSpeed: Float,
    unit: String,
    sessionLabel: String,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Panel)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetricCell("Top speed", "%.1f %s".format(topSpeed, unit), Modifier.weight(1f))
        MetricCell("Session time", sessionLabel, Modifier.weight(1f))
        Text("Stats", color = Cyan, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Mute, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ControlsCard(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
    connected: Boolean,
) {
    val gear = state.telemetry.gear ?: Gear.BEGINNER
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column {
                Text("Power", color = Mute, style = MaterialTheme.typography.labelMedium)
                Text(
                    if (state.telemetry.poweredOn == true) "On" else "Standby",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Switch(
                checked = state.telemetry.poweredOn == true,
                onCheckedChange = { viewModel.toggleStandby() },
                enabled = connected,
            )
            Spacer(Modifier.weight(1f))
            Text(
                SlowDown.LABEL,
                color = if (connected) Amber else Mute,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Amber.copy(alpha = if (connected) 0.22f else 0.10f))
                    .clickable(enabled = connected, onClick = viewModel::slowDown)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Gear.entries.forEach { option ->
                FilterChip(
                    selected = gear == option,
                    onClick = { viewModel.setGear(option) },
                    enabled = connected,
                    label = { Text(option.label) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun StatusPill(link: LinkState, status: String) {
    val color = when (link) {
        LinkState.CONNECTED -> Mint
        LinkState.CONNECTING, LinkState.AUTHENTICATING, LinkState.RECONNECTING, LinkState.SCANNING -> Cyan
        LinkState.DISCONNECTED -> Mute
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(status, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

private fun compactStatus(state: HoverUiState): String = when (state.linkState) {
    LinkState.CONNECTED -> "Live"
    LinkState.CONNECTING -> "Connecting"
    LinkState.AUTHENTICATING -> "Auth"
    LinkState.RECONNECTING -> "Reconnecting"
    LinkState.SCANNING -> "Scanning"
    LinkState.DISCONNECTED -> if (state.status.contains("not in range", ignoreCase = true)) "Out of range" else "Offline"
}
