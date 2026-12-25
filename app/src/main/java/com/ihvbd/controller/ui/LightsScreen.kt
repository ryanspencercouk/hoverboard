package com.ihvbd.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Panel

private val Swatches = listOf(
    Triple(255, 40, 40),
    Triple(255, 140, 0),
    Triple(255, 220, 40),
    Triple(40, 220, 90),
    Triple(0, 180, 255),
    Triple(80, 80, 255),
    Triple(180, 60, 255),
    Triple(255, 255, 255),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LightsScreen(state: HoverUiState, viewModel: HoverboardViewModel) {
    val lights = state.lights
    val preview = Color(lights.red, lights.green, lights.blue)
    val connected = state.linkState == LinkState.CONNECTED
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Lights", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(preview)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Swatches.forEach { (r, g, b) ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(r, g, b))
                        .clickable(enabled = connected) {
                            viewModel.updateLights { it.copy(red = r, green = g, blue = b) }
                            viewModel.applyLights()
                        },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Panel)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            CompactColorSlider("Red", lights.red, Color(0xFFFF6B7A), connected, viewModel::applyLights) {
                viewModel.updateLights { lightsUi -> lightsUi.copy(red = it) }
            }
            CompactColorSlider("Green", lights.green, Color(0xFF7CFFB2), connected, viewModel::applyLights) {
                viewModel.updateLights { lightsUi -> lightsUi.copy(green = it) }
            }
            CompactColorSlider("Blue", lights.blue, Color(0xFF4DE2FF), connected, viewModel::applyLights) {
                viewModel.updateLights { lightsUi -> lightsUi.copy(blue = it) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Panel)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Mode", color = Mute, style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LightMode.entries.forEach { mode ->
                    FilterChip(
                        selected = lights.mode == mode,
                        onClick = { viewModel.setLightMode(mode) },
                        enabled = connected,
                        label = { Text(mode.label) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Animation speed", color = Mute, style = MaterialTheme.typography.labelMedium)
                Text(lights.time.toString().padStart(2, '0'), color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = lights.time.toFloat(),
                onValueChange = { viewModel.updateLights { lightsUi -> lightsUi.copy(time = it.toInt()) } },
                onValueChangeFinished = { viewModel.applyLights() },
                valueRange = 1f..20f,
                steps = 18,
                enabled = connected && lights.mode != LightMode.OFF,
            )
        }
    }
}

@Composable
private fun CompactColorSlider(
    label: String,
    value: Int,
    accent: Color,
    enabled: Boolean,
    onFinished: () -> Unit,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Mute, modifier = Modifier.size(width = 48.dp, height = 20.dp), style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            onValueChangeFinished = onFinished,
            valueRange = 0f..255f,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text("$value", color = accent, style = MaterialTheme.typography.labelMedium)
    }
}
