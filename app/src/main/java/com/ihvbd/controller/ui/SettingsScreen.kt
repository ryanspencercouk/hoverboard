package com.ihvbd.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Panel

@Composable
fun SettingsScreen(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
) {
    val connected = state.linkState == LinkState.CONNECTED
    val beginner = (state.telemetry.gear ?: Gear.BEGINNER) == Gear.BEGINNER
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Tuning",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (state.pinEnabled && state.pinUnlocked) {
                IconButton(onClick = viewModel::lockParent) {
                    Icon(Icons.Outlined.Lock, contentDescription = "Lock Tuning")
                }
            }
            TextButton(onClick = viewModel::openAdmin) {
                Icon(Icons.Outlined.AdminPanelSettings, contentDescription = "Admin")
                Text("Admin", modifier = Modifier.padding(start = 4.dp))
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Panel)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CompactTuneSlider(
                title = "Max speed",
                value = state.telemetry.maxSpeed ?: 0,
                range = 0..9,
                enabled = connected && !beginner,
                valueLabel = maxSpeedLabel(state.telemetry.maxSpeed ?: 0, state.displayMph),
                mph = state.displayMph,
                hint = if (beginner) "Available in Sport gear" else null,
                onChange = viewModel::setMaxSpeed,
            )
            CompactTuneSlider(
                title = "Power intensity",
                value = state.telemetry.powerIntensity ?: 0,
                range = 0..6,
                enabled = connected,
                valueLabel = "${state.telemetry.powerIntensity ?: 0}",
                mph = state.displayMph,
                onChange = viewModel::setPower,
            )
            CompactTuneSlider(
                title = "Steering sensitivity",
                value = state.telemetry.steeringSensitivity ?: 1,
                range = 0..10,
                enabled = connected,
                valueLabel = "${state.telemetry.steeringSensitivity ?: 1}",
                mph = state.displayMph,
                onChange = viewModel::setSteering,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Panel)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
        }
    }
}

@Composable
private fun CompactTuneSlider(
    title: String,
    value: Int,
    range: IntRange,
    enabled: Boolean,
    valueLabel: String,
    mph: Boolean,
    hint: String? = null,
    onChange: (Int) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var localValue by remember { mutableIntStateOf(value) }
    LaunchedEffect(value, dragging) {
        if (!dragging) localValue = value
    }
    val shownLabel = if (title == "Max speed") {
        maxSpeedLabel(localValue, mph)
    } else {
        "$localValue"
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(shownLabel, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
        Slider(
            value = localValue.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = {
                dragging = true
                localValue = it.toInt().coerceIn(range.first, range.last)
            },
            onValueChangeFinished = {
                dragging = false
                onChange(localValue)
            },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            enabled = enabled,
            modifier = Modifier.height(28.dp),
        )
        if (hint != null) {
            Text(hint, color = Mute, style = MaterialTheme.typography.labelSmall)
        }
    }
}

internal fun maxSpeedLabel(level: Int, mph: Boolean): String {
    val kmh = level.coerceIn(0, 9) + 6
    return if (mph) {
        "${kotlin.math.round(kmh * 0.62f).toInt()} mph"
    } else {
        "$kmh km/h"
    }
}
