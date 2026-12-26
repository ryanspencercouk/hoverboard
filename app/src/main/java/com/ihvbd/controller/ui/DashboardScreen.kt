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
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.LiveBoardUi
import com.ihvbd.controller.ble.DualConnectPolicy
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.data.BoardStatsCodec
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DashboardHeader(state, viewModel)
        if (state.updateBannerVisible && state.availableUpdate != null) {
            UpdateBanner(
                version = state.availableUpdate.version,
                onUpdate = viewModel::openUpdateDialog,
                onDismiss = viewModel::dismissUpdateBanner,
            )
        }
        state.sessionBoards.filter { DualConnectPolicy.isBusyHandshake(it.linkState) }.forEach { board ->
            ConnectingCard(
                nickname = board.nickname,
                status = board.status.ifBlank { "Connecting…" },
                onCancel = { viewModel.cancelBoardConnect(board.mac) },
            )
        }
        state.sessionBoards.filter { board ->
            board.linkState == LinkState.DISCONNECTED &&
                board.status.isNotBlank() &&
                board.status != "Disconnected" &&
                board.mac.uppercase() !in state.dismissedConnectFailures
        }.forEach { board ->
            ConnectFailedCard(
                nickname = board.nickname,
                status = board.status,
                onRetry = { viewModel.retryBoardConnect(board.mac, board.nickname) },
                onDismiss = { viewModel.dismissConnectFailure(board.mac) },
            )
        }
        if (state.liveBoards.size >= 2) {
            DualBoardDashboard(state, unit, distUnit, viewModel::openBoardStats, Modifier.weight(1f))
        } else {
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
                    size = if (wide) 260.dp else 220.dp,
                )
            }
            BatteryCard(
                battery = state.telemetry.batteryPercent,
                estimateLabel = state.batteryEstimateLabel,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DistanceCard("Odometer", "%.1f %s".format(state.odometer, distUnit), Modifier.weight(1f))
                DistanceCard("Trip", "%.1f %s".format(state.trip, distUnit), Modifier.weight(1f))
            }
            StatsStrip(
                topSpeed = TelemetryParser.displaySpeed(state.activeBoardStats.topSpeedRaw, state.displayMph),
                unit = unit,
                sessionLabel = BoardStatsCodec.formatSessionTime(state.sessionElapsedMs),
                onOpen = viewModel::openBoardStats,
            )
        }
    }
}

@Composable
private fun DualBoardDashboard(
    state: HoverUiState,
    unit: String,
    distUnit: String,
    onOpenStats: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.liveBoards.take(2).forEach { board ->
            DualBoardCard(board, unit, distUnit, state.displayMph, onOpenStats, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DualBoardCard(
    board: LiveBoardUi,
    unit: String,
    distUnit: String,
    mph: Boolean,
    onOpenStats: () -> Unit,
    modifier: Modifier,
) {
    val battery = board.telemetry.batteryPercent
    val batteryColor = when {
        battery == null -> Mute
        battery <= 20 -> if (battery <= 15) Rose else Amber
        battery <= 35 -> Amber
        else -> Mint
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (board.lowBattery) Amber.copy(alpha = 0.12f) else Panel)
            .clickable(onClick = onOpenStats)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(board.nickname, color = Cyan, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                if (battery == null) "—" else "$battery%",
                color = batteryColor,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            "%.1f %s".format(board.speed, unit),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(board.batteryEstimateLabel, color = Mute, style = MaterialTheme.typography.labelSmall)
        LinearProgressIndicator(
            progress = { (battery ?: 0) / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(6.dp)),
            color = batteryColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Trip %.1f %s".format(board.trip, distUnit), color = Mute, style = MaterialTheme.typography.labelMedium)
            Text("Odo %.1f %s".format(board.odometer, distUnit), color = Mute, style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Session ${BoardStatsCodec.formatSessionTime(board.sessionElapsedMs)}",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "Top %.1f %s".format(TelemetryParser.displaySpeed(board.stats.topSpeedRaw, mph), unit),
                style = MaterialTheme.typography.labelMedium,
            )
        }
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
        if (state.liveBoards.isEmpty()) {
            IconButton(onClick = viewModel::openBoardSwitcher) {
                Icon(Icons.AutoMirrored.Outlined.BluetoothSearching, contentDescription = "Boards")
            }
            IconButton(onClick = viewModel::reconnect) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reconnect")
            }
        } else {
            StatusPill(state.linkState, compactStatus(state))
        }
        IconButton(onClick = viewModel::openAdmin) {
            Icon(Icons.Outlined.AdminPanelSettings, contentDescription = "Admin")
        }
    }
}

@Composable
private fun ConnectingCard(
    nickname: String,
    status: String,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Cyan.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Cyan)
        Column(Modifier.weight(1f)) {
            Text(nickname, color = Cyan, style = MaterialTheme.typography.labelLarge)
            Text(status, color = Mute, style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun ConnectFailedCard(
    nickname: String,
    status: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Rose.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(nickname, color = Rose, style = MaterialTheme.typography.labelLarge)
            Text(status, color = Mute, style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = onRetry) { Text("Retry") }
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss connect failure", tint = Rose)
        }
    }
}

@Composable
private fun UpdateBanner(
    version: String,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Cyan.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Update v$version available",
            color = Cyan,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onUpdate) { Text("Update") }
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss update", tint = Cyan)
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
private fun BatteryCard(
    battery: Int?,
    estimateLabel: String,
) {
    val batteryColor = when {
        battery == null -> Mute
        battery <= 15 -> Rose
        battery <= 35 -> Amber
        else -> Mint
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Battery", color = Mute, style = MaterialTheme.typography.labelMedium)
            Text(estimateLabel, color = Mute, style = MaterialTheme.typography.labelSmall)
        }
        Text(
            if (battery == null) "—" else "$battery%",
            color = batteryColor,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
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
}

@Composable
private fun DistanceCard(label: String, value: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = Mute, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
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
        Column(Modifier.weight(1f)) {
            Text("Top speed", color = Mute, style = MaterialTheme.typography.labelMedium)
            Text("%.1f %s".format(topSpeed, unit), style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f)) {
            Text("Session time", color = Mute, style = MaterialTheme.typography.labelMedium)
            Text(sessionLabel, style = MaterialTheme.typography.titleMedium)
        }
        Text("Stats", color = Cyan, style = MaterialTheme.typography.labelMedium)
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
