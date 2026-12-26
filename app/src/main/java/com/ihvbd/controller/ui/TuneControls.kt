package com.ihvbd.controller.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.ui.theme.Mute

@Composable
internal fun CompactTuneSlider(
    title: String,
    value: Int,
    range: IntRange,
    enabled: Boolean,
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
