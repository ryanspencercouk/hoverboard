package com.ihvbd.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.BuildConfig
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.protocol.SlowDown
import com.ihvbd.controller.protocol.TuningPolicy
import com.ihvbd.controller.ui.theme.Amber
import com.ihvbd.controller.ui.theme.Mint
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Panel
import com.ihvbd.controller.ui.theme.Rose

private enum class AdminConfirm {
    BOARD_PASSWORD,
    LOCK_ENTER,
    LOCK_CHANGE,
    PIN_DISABLE,
}

@Composable
fun AdminScreen(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
    onUserMessage: (String) -> Unit,
) {
    val connected = state.linkState == LinkState.CONNECTED
    var confirm by remember { mutableStateOf<AdminConfirm?>(null) }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    val gear = state.telemetry.gear ?: Gear.BEGINNER

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = viewModel::closeAdmin) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Admin",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (state.pinEnabled) {
                IconButton(onClick = viewModel::lockParent) {
                    Icon(Icons.Outlined.Lock, contentDescription = "Lock Admin")
                }
            }
        }

        if (state.liveBoards.size >= 2) {
            AdminCard {
                Text("Target Board", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    state.liveBoards.take(2).forEach { board ->
                        FilterChip(
                            selected = state.adminTargetMac.equals(board.mac, ignoreCase = true),
                            onClick = { viewModel.setAdminTarget(board.mac) },
                            label = { Text(board.nickname) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val target = state.liveBoards.firstOrNull { it.mac.equals(state.adminTargetMac, ignoreCase = true) }
                if (target != null) {
                    Text("${target.nickname} · ${target.mac}", color = Mute, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        AdminCard {
            Text("App Preferences", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Units")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !state.displayMph,
                        onClick = { viewModel.setUnits(false) },
                        enabled = connected,
                        label = { Text("km/h") },
                    )
                    FilterChip(
                        selected = state.displayMph,
                        onClick = { viewModel.setUnits(true) },
                        enabled = connected,
                        label = { Text("mph") },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Auto-reconnect")
                Switch(checked = state.autoReconnect, onCheckedChange = viewModel::setAutoReconnect)
            }
            Text("Parent PIN", color = Mute)
            Text(
                if (state.pinEnabled) {
                    "Admin asks for this 4-digit PIN. Dashboard and Lights stay open."
                } else {
                    "Off until you set a 4-digit PIN. Kids can keep using Dashboard and Lights."
                },
            )
            if (state.pinEnabled) {
                OutlinedTextField(
                    value = state.pinCurrentDraft,
                    onValueChange = viewModel::setPinCurrentDraft,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Current PIN") },
                )
            }
            OutlinedTextField(
                value = state.pinSetupDraft,
                onValueChange = viewModel::setPinSetupDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(if (state.pinEnabled) "New 4-digit PIN" else "4-digit PIN") },
            )
            OutlinedTextField(
                value = state.pinSetupConfirm,
                onValueChange = viewModel::setPinSetupConfirm,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Confirm PIN") },
            )
            if (pinMessage != null) {
                Text(pinMessage!!, color = Rose)
            }
            if (!state.pinEnabled) {
                Button(onClick = {
                    pinMessage = viewModel.enableParentPin()
                    if (pinMessage == null) onUserMessage("Parent PIN enabled")
                }) { Text("Set Parent PIN") }
            } else {
                Button(onClick = {
                    pinMessage = viewModel.changeParentPin()
                    if (pinMessage == null) onUserMessage("Parent PIN updated")
                }) { Text("Change PIN") }
                OutlinedButton(onClick = { confirm = AdminConfirm.PIN_DISABLE }) { Text("Disable PIN") }
            }
        }

        AdminCard {
            Text("Board Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Power", color = Mute, style = MaterialTheme.typography.labelMedium)
                    Text(if (state.telemetry.poweredOn == true) "On" else "Standby")
                }
                Switch(
                    checked = state.telemetry.poweredOn == true,
                    onCheckedChange = { viewModel.toggleStandby() },
                    enabled = connected,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Gear.entries.forEach { option ->
                    FilterChip(
                        selected = gear == option,
                        onClick = { viewModel.setGear(option) },
                        enabled = connected,
                        label = { Text(option.label) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RidingPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyPreset(preset) },
                        enabled = connected,
                        label = { Text(preset.label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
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

        AdminCard {
            Text("Experimental Tuning", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Some ihvbd01 motor controllers ignore these speed, power, and steering limits.",
                color = Mute,
                style = MaterialTheme.typography.bodySmall,
            )
            CompactTuneSlider(
                title = "Max speed",
                value = state.telemetry.maxSpeed ?: 0,
                range = 0..9,
                enabled = TuningPolicy.maxSpeedSliderEnabled(connected),
                mph = state.displayMph,
                hint = "Tilt-back warning, not a hard brake",
                onChange = viewModel::setMaxSpeed,
            )
            CompactTuneSlider(
                title = "Power intensity",
                value = state.telemetry.powerIntensity ?: 0,
                range = 0..6,
                enabled = connected,
                mph = state.displayMph,
                onChange = viewModel::setPower,
            )
            CompactTuneSlider(
                title = "Steering sensitivity",
                value = state.telemetry.steeringSensitivity ?: 1,
                range = 0..10,
                enabled = connected,
                mph = state.displayMph,
                onChange = viewModel::setSteering,
            )
        }

        AdminCard {
            Text("Board Security & Identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Board rename", color = Mute)
            OutlinedTextField(
                value = state.renameDraft,
                onValueChange = viewModel::setRenameDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Bluetooth name") },
            )
            Button(
                onClick = { viewModel.renameBoard(state.renameDraft) },
                enabled = connected && state.renameDraft.isNotBlank(),
            ) { Text("Rename board") }
            Text("Change board password", color = Mute)
            OutlinedTextField(
                value = state.boardPasswordDraft,
                onValueChange = viewModel::setBoardPasswordDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("New 6-character code") },
            )
            Button(
                onClick = { confirm = AdminConfirm.BOARD_PASSWORD },
                enabled = connected && state.boardPasswordDraft.length == 6,
            ) { Text("Update password") }
            Text("Lock password", color = Mute)
            OutlinedTextField(
                value = state.lockPasswordDraft,
                onValueChange = viewModel::setLockPasswordDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Enter 6-character lock code") },
            )
            Button(
                onClick = { confirm = AdminConfirm.LOCK_ENTER },
                enabled = connected && state.lockPasswordDraft.length == 6,
            ) { Text("Enter lock code") }
            OutlinedTextField(
                value = state.lockOldDraft,
                onValueChange = viewModel::setLockOldDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Current lock code") },
            )
            OutlinedTextField(
                value = state.lockNewDraft,
                onValueChange = viewModel::setLockNewDraft,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("New lock code") },
            )
            OutlinedButton(
                onClick = { confirm = AdminConfirm.LOCK_CHANGE },
                enabled = connected && state.lockOldDraft.length == 6 && state.lockNewDraft.length == 6,
            ) { Text("Change lock password") }
        }

        AdminCard {
            Text("Diagnostics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Self-check", color = Mute)
            Text("Starts the board diagnostic stream and decodes AA A3 frames into component rows.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::startSelfCheck, enabled = connected && !state.selfCheckActive) {
                    Text("Start")
                }
                OutlinedButton(onClick = viewModel::stopSelfCheck, enabled = connected && state.selfCheckActive) {
                    Text("Stop")
                }
            }
            if (state.telemetry.selfCheck.isEmpty()) {
                Text("No AA A3 self-check result yet.", color = Mute)
            } else {
                state.telemetry.selfCheck.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.name)
                        Text(
                            if (item.ok) "OK" else "Fault",
                            color = if (item.ok) Mint else Rose,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background((if (item.ok) Mint else Rose).copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        DiagnosticsPanel(state, viewModel, onUserMessage)

        Spacer(Modifier.padding(top = 4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Hoverboard v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    color = Mute,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.updateStatus != null) {
                    Text(state.updateStatus, color = Mute, style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { viewModel.checkForUpdates(force = true) }) {
                Text("Check for updates")
            }
            if (state.availableUpdate != null) {
                TextButton(onClick = viewModel::openUpdateDialog) { Text("Update") }
            }
        }
    }

    confirm?.let { action ->
        val (title, body) = when (action) {
            AdminConfirm.BOARD_PASSWORD -> "Update board password?" to
                "The board will use the new 6-character code on the next connection."
            AdminConfirm.LOCK_ENTER -> "Send lock code?" to
                "This sends the lock password to the board."
            AdminConfirm.LOCK_CHANGE -> "Change lock password?" to
                "This replaces the current lock code on the board."
            AdminConfirm.PIN_DISABLE -> "Disable Parent PIN?" to
                "Admin will open without a PIN."
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                Button(onClick = {
                    when (action) {
                        AdminConfirm.BOARD_PASSWORD -> viewModel.changeBoardPassword(state.boardPasswordDraft)
                        AdminConfirm.LOCK_ENTER -> viewModel.enterLockPassword(state.lockPasswordDraft)
                        AdminConfirm.LOCK_CHANGE -> viewModel.changeLockPassword(state.lockOldDraft, state.lockNewDraft)
                        AdminConfirm.PIN_DISABLE -> {
                            pinMessage = viewModel.disableParentPin()
                            if (pinMessage == null) onUserMessage("Parent PIN disabled")
                        }
                    }
                    confirm = null
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdminCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = { content() },
    )
}
