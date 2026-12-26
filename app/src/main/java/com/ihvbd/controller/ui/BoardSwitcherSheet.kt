package com.ihvbd.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.DualConnectPolicy
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.data.BoardProfile
import com.ihvbd.controller.ui.theme.Cyan
import com.ihvbd.controller.ui.theme.Mint
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Rose

private val NicknameChips = listOf("Jack's Board", "Charlie's Board")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoardSwitcherSheet(state: HoverUiState, viewModel: HoverboardViewModel) {
    if (!state.boardSwitcherOpen) return
    val savedLive = state.savedBoards.count { board ->
        state.sessionBoards.any { it.mac.equals(board.mac, ignoreCase = true) && it.linkState == LinkState.CONNECTED }
    }
    val allConnected = state.savedBoards.isNotEmpty() && savedLive >= state.savedBoards.take(2).size &&
        state.savedBoards.take(2).all { board ->
            state.sessionBoards.any { it.mac.equals(board.mac, ignoreCase = true) && it.linkState == LinkState.CONNECTED }
        }
    ModalBottomSheet(
        onDismissRequest = viewModel::closeBoardSwitcher,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Boards", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            if (state.savedBoards.isEmpty()) {
                Text("No saved boards yet. Scan to add Jack's or Charlie's board.", color = Mute)
            }
            if (state.savedBoards.isNotEmpty()) {
                Button(
                    onClick = viewModel::connectAllSaved,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.connectAllBusy && !allConnected,
                ) {
                    if (state.connectAllBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Connecting boards…")
                    } else {
                        Text(if (allConnected) "All connected" else "Connect All")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.savedBoards, key = { it.mac }) { board ->
                    SavedBoardRow(board, state, viewModel)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = viewModel::openScanner,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Scan for new board") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedBoardRow(
    board: BoardProfile,
    state: HoverUiState,
    viewModel: HoverboardViewModel,
) {
    val session = state.sessionBoards.firstOrNull { it.mac.equals(board.mac, ignoreCase = true) }
    val link = session?.linkState ?: LinkState.DISCONNECTED
    val editing = state.editingMac.equals(board.mac, ignoreCase = true)
    val connecting = DualConnectPolicy.isBusyHandshake(link)
    val connected = link == LinkState.CONNECTED
    val failed = session != null && link == LinkState.DISCONNECTED &&
        session.status.isNotBlank() && session.status != "Disconnected"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(board.displayName)
                Text(
                    "${board.advertisedName.ifBlank { "Board" }} · ${board.mac}",
                    color = Mute,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    connected -> Mint
                                    connecting -> Cyan
                                    failed -> Rose
                                    else -> Mute
                                },
                            ),
                    )
                    if (connecting) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        when {
                            connected -> "Connected"
                            connecting -> session?.status?.ifBlank { "Connecting…" } ?: "Connecting…"
                            failed -> session?.status ?: "Connect failed"
                            else -> "Disconnected"
                        },
                        color = when {
                            connected -> Mint
                            connecting -> Cyan
                            failed -> Rose
                            else -> Mute
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            when {
                connected -> TextButton(onClick = { viewModel.toggleSavedBoard(board) }) { Text("Disconnect") }
                connecting -> TextButton(onClick = { viewModel.cancelBoardConnect(board.mac) }) { Text("Cancel") }
                failed -> TextButton(onClick = { viewModel.retryBoardConnect(board.mac, board.advertisedName) }) { Text("Retry") }
                else -> TextButton(onClick = { viewModel.connectSaved(board) }) { Text("Connect") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { viewModel.startNicknameEdit(board) }) { Text("Rename") }
            TextButton(onClick = { viewModel.forgetBoard(board.mac) }) { Text("Forget") }
        }
        if (editing) {
            OutlinedTextField(
                value = state.nicknameDraft,
                onValueChange = viewModel::setNicknameDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Nickname") },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                NicknameChips.forEach { chip ->
                    FilterChip(
                        selected = state.nicknameDraft == chip,
                        onClick = { viewModel.applyNicknameChip(chip) },
                        label = { Text(chip) },
                    )
                }
            }
            OutlinedButton(
                onClick = viewModel::saveNickname,
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Save nickname") }
        }
    }
}
