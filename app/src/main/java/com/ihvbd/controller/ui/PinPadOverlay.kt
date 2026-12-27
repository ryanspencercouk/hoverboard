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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.Night
import com.ihvbd.controller.ui.theme.Panel
import com.ihvbd.controller.ui.theme.Rose

@Composable
fun PinPadOverlay(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
) {
    if (!state.pinPadVisible) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Night.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Panel)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Parent PIN", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("Enter the 4-digit PIN to open Admin.", color = Mute)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { index ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(
                                if (index < state.pinDraft.length) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                }
            }
            if (state.pinError != null) {
                Spacer(Modifier.height(8.dp))
                Text(state.pinError, color = Rose)
            }
            if (state.pinLockoutText != null && state.pinLockoutText != state.pinError) {
                Spacer(Modifier.height(8.dp))
                Text(state.pinLockoutText, color = Rose)
            }
            Spacer(Modifier.height(16.dp))
            listOf(
                listOf('1', '2', '3'),
                listOf('4', '5', '6'),
                listOf('7', '8', '9'),
                listOf('⌫', '0', 'C'),
            ).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .clickable {
                                    when (key) {
                                        '⌫' -> viewModel.deletePinDigit()
                                        'C' -> viewModel.dismissPinPad()
                                        else -> viewModel.appendPinDigit(key)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                key.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        }
                    }
                }
            }
            TextButton(onClick = viewModel::dismissPinPad) { Text("Cancel") }
        }
    }
}
