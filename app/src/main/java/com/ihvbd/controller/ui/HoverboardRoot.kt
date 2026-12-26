package com.ihvbd.controller.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ihvbd.controller.HoverUiState
import com.ihvbd.controller.HoverboardViewModel
import com.ihvbd.controller.MainActivity
import com.ihvbd.controller.ui.theme.Mute

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun HoverboardRoot(
    state: HoverUiState,
    viewModel: HoverboardViewModel,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
) {
    val activity = LocalContext.current as MainActivity
    val width = calculateWindowSizeClass(activity).widthSizeClass
    val wide = width != WindowWidthSizeClass.Compact
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tab) { viewModel.setActiveTab(tab) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    BackHandler(enabled = state.pinPadVisible) { viewModel.dismissPinPad() }
    BackHandler(enabled = state.adminOpen && !state.pinPadVisible) { viewModel.closeAdmin() }
    BackHandler(enabled = state.boardStatsOpen && !state.adminOpen && !state.pinPadVisible) {
        viewModel.closeBoardStats()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!state.adminOpen) {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = {
                            viewModel.dismissPinPad()
                            tab = 0
                        },
                        icon = { Icon(Icons.Outlined.Speed, contentDescription = "Dashboard") },
                        label = { Text("Dashboard") },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = {
                            viewModel.dismissPinPad()
                            tab = 1
                        },
                        icon = { Icon(Icons.Outlined.Lightbulb, contentDescription = "Lights") },
                        label = { Text("Lights") },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.permissionsGranted -> PermissionGate(onRequestPermissions)
                !state.bluetoothEnabled -> BluetoothGate(onEnableBluetooth)
                state.adminOpen -> AdminScreen(state, viewModel, showMessage)
                tab == 1 -> LightsScreen(state, viewModel)
                else -> DashboardScreen(state, viewModel, wide)
            }
            PinPadOverlay(state, viewModel)
        }
    }

    ScannerSheet(state, viewModel)
    BoardSwitcherSheet(state, viewModel)
    BoardStatsSheet(state, viewModel)
    UpdateDialog(state, viewModel)

    state.passwordPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::cancelPassword,
            title = { Text("Board password") },
            text = {
                Column {
                    Text(prompt.reason)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.passwordDraft.ifBlank { prompt.prefill },
                        onValueChange = viewModel::setPasswordDraft,
                        singleLine = true,
                        label = { Text("6-character code") },
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val code = state.passwordDraft.ifBlank { prompt.prefill }
                    viewModel.submitPassword(code)
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelPassword) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun UpdateDialog(state: HoverUiState, viewModel: HoverboardViewModel) {
    val release = state.availableUpdate ?: return
    if (!state.updateDialogVisible) return
    AlertDialog(
        onDismissRequest = viewModel::closeUpdateDialog,
        title = { Text("Update v${release.version}") },
        text = {
            Column {
                Text(release.name)
                Spacer(Modifier.height(8.dp))
                Text(release.body.ifBlank { "A newer Hoverboard build is available." }, color = Mute)
                if (state.updateDownloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.updateProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.updateNeedsInstallPermission) {
                    Spacer(Modifier.height(8.dp))
                    Text("Allow Hoverboard to install updates, then tap Download & Install again.", color = Mute)
                }
                if (state.updateStatus != null && !state.updateDownloading) {
                    Spacer(Modifier.height(8.dp))
                    Text(state.updateStatus, color = Mute)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (state.updateNeedsInstallPermission) {
                        viewModel.openUnknownSourcesSettings()
                    } else {
                        viewModel.downloadAndInstallUpdate()
                    }
                },
                enabled = !state.updateDownloading,
            ) {
                Text(if (state.updateNeedsInstallPermission) "Allow installs" else "Download & Install")
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::openUpdateOnGithub) { Text("Open on GitHub") }
        },
    )
}

@Composable
private fun PermissionGate(onRequestPermissions: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Bluetooth permission needed", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("This controller talks only to the hoverboard over BLE.", color = Mute)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequestPermissions) { Text("Grant permission") }
    }
}

@Composable
private fun BluetoothGate(onEnableBluetooth: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Bluetooth is off", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onEnableBluetooth) { Text("Turn on Bluetooth") }
    }
}
