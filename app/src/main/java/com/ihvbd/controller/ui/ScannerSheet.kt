package com.ihvbd.controller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.DualConnectPolicy
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.ui.theme.Cyan
import com.ihvbd.controller.ui.theme.Mint
import com.ihvbd.controller.ui.theme.Mute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerSheet(state: HoverUiState, viewModel: HoverboardViewModel) {
    if (!state.scannerOpen) return
    ModalBottomSheet(
        onDismissRequest = viewModel::closeScanner,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nearby boards", style = MaterialTheme.typography.headlineSmall)
                    if (state.scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
                TextButton(onClick = { if (state.scanning) viewModel.stopScan() else viewModel.rescan() }) {
                    Text(if (state.scanning) "Stop" else "Rescan")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Show all BLE devices")
                    Text("Fallback if the board UUID filter misses it.", color = Mute)
                }
                Switch(checked = state.showAllDevices, onCheckedChange = viewModel::setShowAllDevices)
            }
            Spacer(Modifier.height(12.dp))
            if (state.devices.isEmpty()) {
                Text(
                    if (state.scanning) "Scanning…" else "No boards found yet.",
                    color = Mute,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.devices, key = { it.mac }) { device ->
                    val session = state.sessionBoards.firstOrNull { it.mac.equals(device.mac, ignoreCase = true) }
                    val busy = session != null && DualConnectPolicy.shouldIgnoreDuplicateConnect(session.linkState)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { viewModel.connect(device) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(device.name)
                            Text(device.mac, color = Mute, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            when (session?.linkState) {
                                LinkState.CONNECTED -> "Connected"
                                LinkState.CONNECTING, LinkState.AUTHENTICATING, LinkState.RECONNECTING ->
                                    session.status.ifBlank { "Connecting…" }
                                else -> if (device.matchesBoard) "ihvbd  ${device.rssi} dBm" else "${device.rssi} dBm"
                            },
                            color = when (session?.linkState) {
                                LinkState.CONNECTED -> Mint
                                LinkState.CONNECTING, LinkState.AUTHENTICATING, LinkState.RECONNECTING -> Cyan
                                else -> if (device.matchesBoard) Cyan else Mute
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
