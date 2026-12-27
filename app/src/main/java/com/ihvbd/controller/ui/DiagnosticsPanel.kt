package com.ihvbd.controller.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.ble.DiagLine
import com.ihvbd.controller.protocol.TelemetryDecoder
import com.ihvbd.controller.ui.theme.Cyan
import com.ihvbd.controller.ui.theme.Mint
import com.ihvbd.controller.ui.theme.Mute
import com.ihvbd.controller.ui.theme.PanelHigh
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsPanel(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
    onUserMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    var txOnly by remember { mutableStateOf(false) }
    val visible = if (txOnly) {
        state.diag.filter { it.direction != DiagLine.Direction.RX }
    } else {
        state.diag
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = viewModel.exportDebugLog()
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(text.toByteArray(Charsets.UTF_8))
            }
        }.onSuccess {
            onUserMessage("Saved debug log")
        }.onFailure {
            onUserMessage("Could not save log")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PanelHigh)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Diagnostics / Export Debug Log", style = MaterialTheme.typography.titleLarge)
        Text(
            "Export a single App + BLE debug file even when no board is connected.",
            color = Mute,
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            onClick = {
                shareLog(context, viewModel.exportDebugLog(), viewModel.exportDebugFileName())
                onUserMessage("Share sheet opened")
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Export Debug Log") }
        Text("Decoded Telemetry", style = MaterialTheme.typography.titleMedium)
        TelemetryDecoder.summary(state.telemetry, state.displayMph).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodySmall)
        }
        Text("Mutual auth: ${state.authSummary}", color = Mute)
        ToggleRow("Skip mutual-auth handshake", state.skipMutualAuth, viewModel::setSkipMutualAuth)
        ToggleRow("Send lights as BGR (ihvbd01 default)", state.sendBgr, viewModel::setSendBgr)
        FilterChip(
            selected = txOnly,
            onClick = { txOnly = !txOnly },
            label = { Text("TX & status only") },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                copyLog(context, viewModel.exportDebugLog())
                onUserMessage("Debug log copied")
            }) { Text("Copy log") }
            OutlinedButton(onClick = { saveLauncher.launch(viewModel.exportDebugFileName()) }) { Text("Save log") }
            OutlinedButton(onClick = {
                shareLog(context, viewModel.exportDebugLog(), viewModel.exportDebugFileName())
                onUserMessage("Share sheet opened")
            }) { Text("Share log") }
            OutlinedButton(onClick = viewModel::clearDiag) { Text("Clear log") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (visible.isEmpty()) {
                Text("No traffic yet. Export still includes the app snapshot.", color = Mute)
            }
            visible.forEach { line ->
                val color = when (line.direction) {
                    DiagLine.Direction.TX -> Cyan
                    DiagLine.Direction.RX -> Mint
                    DiagLine.Direction.INFO -> Mute
                }
                Text(
                    "${time.format(Date(line.timestampMs))}  ${line.direction}  ${line.payload}",
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun copyLog(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("hoverboard-debug", text))
}

private fun shareLog(context: Context, text: String, fileName: String) {
    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportsDir, fileName)
    file.writeText(text)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri(fileName, uri)
    }
    context.startActivity(Intent.createChooser(intent, "Export debug log"))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
