package com.ihvbd.controller.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.data.BoardProfile
import com.ihvbd.controller.data.BoardStats
import com.ihvbd.controller.data.BoardStatsCodec
import com.ihvbd.controller.protocol.TelemetryParser
import com.ihvbd.controller.ui.theme.Cyan
import com.ihvbd.controller.ui.theme.Mute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardStatsSheet(state: HoverUiState, viewModel: HoverboardViewModel) {
    if (!state.boardStatsOpen) return
    val unit = if (state.displayMph) "mph" else "km/h"
    val distUnit = if (state.displayMph) "mi" else "km"
    ModalBottomSheet(
        onDismissRequest = viewModel::closeBoardStats,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Board Stats", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "High scores stay with each board MAC. Session time is the current connection.",
                color = Mute,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            val boards = statsBoards(state)
            if (boards.isEmpty()) {
                Text("Connect Jack's Board or Charlie's Board to start recording scores.", color = Mute)
            }
            boards.forEach { board ->
                val stats = BoardStatsCodec.get(state.boardStats, board.mac)
                BoardStatsRow(
                    title = board.displayName,
                    mac = board.mac,
                    stats = stats,
                    unit = unit,
                    distUnit = distUnit,
                    mph = state.displayMph,
                    sessionLabel = if (state.connectedMac.equals(board.mac, ignoreCase = true)) {
                        BoardStatsCodec.formatSessionTime(state.sessionElapsedMs)
                    } else {
                        "—"
                    },
                    onReset = { viewModel.resetBoardStats(board.mac) },
                )
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BoardStatsRow(
    title: String,
    mac: String,
    stats: BoardStats,
    unit: String,
    distUnit: String,
    mph: Boolean,
    sessionLabel: String,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(mac, color = Mute, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onReset) { Text("Reset") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCell(
                "Top speed",
                "%.1f %s".format(TelemetryParser.displaySpeed(stats.topSpeedRaw, mph), unit),
                Modifier.weight(1f),
            )
            StatCell(
                "Longest ride",
                "%.1f %s".format(TelemetryParser.displayDistance(stats.longestRideRaw, mph), distUnit),
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCell("Sessions", stats.totalSessions.toString(), Modifier.weight(1f))
            StatCell("Session time", sessionLabel, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Mute, style = MaterialTheme.typography.labelMedium)
        Text(value, color = Cyan, style = MaterialTheme.typography.titleMedium)
    }
}

private fun statsBoards(state: HoverUiState): List<BoardProfile> {
    if (state.savedBoards.isNotEmpty()) return state.savedBoards
    val mac = state.connectedMac ?: return emptyList()
    return listOf(
        BoardProfile(
            mac = mac,
            nickname = state.activeNickname,
            advertisedName = state.connectedName.orEmpty(),
        ),
    )
}
