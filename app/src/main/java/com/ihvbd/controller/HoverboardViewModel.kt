package com.ihvbd.controller

import android.app.Application
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ihvbd.controller.ble.DiagLine
import com.ihvbd.controller.ble.DualConnectPolicy
import com.ihvbd.controller.ble.LightsRouter
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.ble.PasswordPrompt
import com.ihvbd.controller.ble.ScannedBoard
import com.ihvbd.controller.ble.SessionSnapshot
import com.ihvbd.controller.data.BoardProfile
import com.ihvbd.controller.data.BoardStats
import com.ihvbd.controller.data.BoardStatsCodec
import com.ihvbd.controller.data.FavouriteColours
import com.ihvbd.controller.data.RideSessionTracker
import com.ihvbd.controller.debug.AppEventLog
import com.ihvbd.controller.debug.CrashStore
import com.ihvbd.controller.debug.DebugRedaction
import com.ihvbd.controller.debug.DebugReportFormatter
import com.ihvbd.controller.debug.DebugReportInput
import com.ihvbd.controller.debug.DebugSnapshotCollector
import com.ihvbd.controller.protocol.BatteryAlertTracker
import com.ihvbd.controller.protocol.BatteryDrainEstimator
import com.ihvbd.controller.protocol.BoardTelemetry
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.HoverUuids
import com.ihvbd.controller.protocol.LedScene
import com.ihvbd.controller.protocol.LedScenePlayer
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.protocol.PinLock
import com.ihvbd.controller.protocol.PinThrottle
import com.ihvbd.controller.ble.SlowDownAll
import com.ihvbd.controller.protocol.RgbColour
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.protocol.TelemetryParser
import com.ihvbd.controller.update.AppUpdater
import com.ihvbd.controller.update.GithubRelease
import com.ihvbd.controller.update.InstallResult
import com.ihvbd.controller.update.ReleaseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SessionBoardUi(
    val mac: String,
    val nickname: String,
    val linkState: LinkState,
    val status: String,
)

data class LiveBoardUi(
    val mac: String,
    val nickname: String,
    val linkState: LinkState,
    val telemetry: BoardTelemetry,
    val speed: Float,
    val odometer: Float,
    val trip: Float,
    val sessionElapsedMs: Long,
    val batteryEstimateLabel: String,
    val lowBattery: Boolean,
    val stats: BoardStats,
)

data class LightsUi(
    val mode: LightMode = LightMode.SOLID,
    val time: Int = 5,
    val red: Int = 0,
    val green: Int = 180,
    val blue: Int = 255,
)

data class HoverUiState(
    val permissionsGranted: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val linkState: LinkState = LinkState.DISCONNECTED,
    val status: String = "Disconnected",
    val devices: List<ScannedBoard> = emptyList(),
    val connectedMac: String? = null,
    val connectedName: String? = null,
    val telemetry: BoardTelemetry = BoardTelemetry(),
    val displayMph: Boolean = false,
    val speed: Float = 0f,
    val odometer: Float = 0f,
    val trip: Float = 0f,
    val lights: LightsUi = LightsUi(),
    val sendBgr: Boolean = true,
    val skipMutualAuth: Boolean = false,
    val autoReconnect: Boolean = true,
    val showAllDevices: Boolean = false,
    val scannerOpen: Boolean = false,
    val boardSwitcherOpen: Boolean = false,
    val boardStatsOpen: Boolean = false,
    val diagnosticsOpen: Boolean = false,
    val adminOpen: Boolean = false,
    val passwordPrompt: PasswordPrompt? = null,
    val passwordDraft: String = HoverUuids.DEFAULT_PASSWORD,
    val diag: List<DiagLine> = emptyList(),
    val selfCheckLog: List<String> = emptyList(),
    val selfCheckActive: Boolean = false,
    val authSummary: String = "Idle",
    val savedBoards: List<BoardProfile> = emptyList(),
    val activeNickname: String = "Boards",
    val nicknameDraft: String = "",
    val editingMac: String? = null,
    val pinEnabled: Boolean = false,
    val pinUnlocked: Boolean = false,
    val pinPadVisible: Boolean = false,
    val pinPadTarget: PinPadTarget? = null,
    val pinDraft: String = "",
    val pinError: String? = null,
    val pinSetupDraft: String = "",
    val pinSetupConfirm: String = "",
    val pinCurrentDraft: String = "",
    val lowBatteryVisible: Boolean = false,
    val boardStats: List<BoardStats> = emptyList(),
    val activeBoardStats: BoardStats = BoardStats(mac = ""),
    val sessionElapsedMs: Long = 0L,
    val batteryEstimateLabel: String = "Est. —",
    val favouriteColours: List<RgbColour> = emptyList(),
    val activeScene: LedScene? = null,
    val liveBoards: List<LiveBoardUi> = emptyList(),
    val sessionBoards: List<SessionBoardUi> = emptyList(),
    val scanning: Boolean = false,
    val connectAllBusy: Boolean = false,
    val dismissedConnectFailures: Set<String> = emptySet(),
    val adminTargetMac: String? = null,
    val lightsTarget: String = LightsRouter.BOTH,
    val availableUpdate: GithubRelease? = null,
    val updateBannerVisible: Boolean = false,
    val updateDialogVisible: Boolean = false,
    val updateDownloading: Boolean = false,
    val updateProgress: Float = 0f,
    val updateStatus: String? = null,
    val updateNeedsInstallPermission: Boolean = false,
    val updateApkPath: String? = null,
    val activeTab: Int = 0,
    val slowDownStatus: String? = null,
    val slowDownRetryVisible: Boolean = false,
    val pinLockoutText: String? = null,
)

enum class PinPadTarget { ADMIN }

class HoverboardViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HoverboardApp
    private val ble = app.ble
    private val prefs = app.preferences
    private val boards = app.boards
    private val statsStore = app.boardStats
    private val pinStore = app.pinStore
    private val pinLock = PinLock(pinStore.isEnabled())
    private val pinThrottle = PinThrottle()
    private val batteryTrackers = mutableMapOf<String, BatteryAlertTracker>()
    private val drainEstimators = mutableMapOf<String, BatteryDrainEstimator>()
    private val sessionTrackers = mutableMapOf<String, RideSessionTracker>()
    private val scenePlayer = LedScenePlayer()
    private val updater = AppUpdater(application)
    private var sceneJob: Job? = null

    private val local = MutableStateFlow(
        HoverUiState(
            displayMph = prefs.displayMph,
            sendBgr = prefs.sendBgr,
            skipMutualAuth = prefs.skipMutualAuth,
            autoReconnect = prefs.autoReconnect,
            showAllDevices = prefs.showAllDevices,
            bluetoothEnabled = ble.bluetoothEnabled(),
            pinEnabled = pinLock.enabled,
            savedBoards = boards.boards.value,
            activeNickname = nicknameFor(ble.connectedMac.value, ble.connectedName.value),
            boardStats = statsStore.stats.value,
            activeBoardStats = statsStore.get(ble.connectedMac.value ?: prefs.lastMac),
            favouriteColours = prefs.favouriteColours,
        ),
    )

    val ui: StateFlow<HoverUiState> = combine(
        local,
        ble.linkState,
        ble.status,
        ble.devices,
        ble.telemetry,
    ) { localState, link, status, devices, telemetry ->
        localState.copy(
            linkState = link,
            status = status,
            devices = devices,
            telemetry = telemetry,
            connectedMac = ble.connectedMac.value,
            connectedName = ble.connectedName.value,
            displayMph = telemetry.unitsMph ?: localState.displayMph,
            speed = TelemetryParser.displaySpeed(telemetry.speedRaw, telemetry.unitsMph ?: localState.displayMph),
            odometer = TelemetryParser.displayDistance(telemetry.odometerRaw, telemetry.unitsMph ?: localState.displayMph),
            trip = TelemetryParser.displayDistance(telemetry.tripRaw, telemetry.unitsMph ?: localState.displayMph),
        )
    }.combine(ble.passwordPrompt) { state, prompt ->
        state.copy(passwordPrompt = prompt)
    }.combine(ble.diag) { state, diag ->
        state.copy(diag = diag)
    }.combine(ble.selfCheckLog) { state, log ->
        state.copy(selfCheckLog = log)
    }.combine(ble.authSummary) { state, auth ->
        state.copy(authSummary = auth, connectedMac = ble.connectedMac.value, connectedName = ble.connectedName.value)
    }.combine(boards.boards) { state, saved ->
        state.copy(
            savedBoards = saved,
            activeNickname = nicknameFor(state.connectedMac ?: prefs.lastMac, state.connectedName ?: prefs.lastName),
        )
    }.combine(statsStore.stats) { state, stats ->
        val mac = state.connectedMac ?: prefs.lastMac
        state.copy(
            boardStats = stats,
            activeBoardStats = BoardStatsCodec.get(stats, mac),
        )
    }.combine(ble.sessionsFlow) { state, sessions ->
        val live = sessions.filter { it.linkState == LinkState.CONNECTED }.map { snapshot ->
            liveBoardUi(snapshot, state.displayMph)
        }
        val target = ble.adminTargetMac ?: live.firstOrNull()?.mac
        val focused = live.firstOrNull { it.mac.equals(target, ignoreCase = true) } ?: live.firstOrNull()
        val sessionBoards = sessions.map { snapshot ->
            SessionBoardUi(
                mac = snapshot.mac,
                nickname = nicknameFor(snapshot.mac, snapshot.name),
                linkState = snapshot.linkState,
                status = snapshot.status,
            )
        }
        state.copy(
            liveBoards = live,
            sessionBoards = sessionBoards,
            scanning = ble.scanningActive() || state.linkState == LinkState.SCANNING,
            connectAllBusy = sessionBoards.any {
                it.linkState == LinkState.CONNECTING ||
                    it.linkState == LinkState.AUTHENTICATING ||
                    it.linkState == LinkState.RECONNECTING
            },
            adminTargetMac = target,
            lightsTarget = ble.lightsTarget,
            telemetry = focused?.telemetry ?: state.telemetry,
            speed = focused?.speed ?: 0f,
            odometer = focused?.odometer ?: 0f,
            trip = focused?.trip ?: 0f,
            sessionElapsedMs = focused?.sessionElapsedMs ?: 0L,
            batteryEstimateLabel = focused?.batteryEstimateLabel ?: "Est. —",
            activeBoardStats = focused?.stats ?: state.activeBoardStats,
            activeNickname = when {
                live.size >= 2 -> "2 boards live"
                live.size == 1 -> live.first().nickname
                else -> nicknameFor(prefs.lastMac, prefs.lastName)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        viewModelScope.launch {
            ble.sessionsFlow.collect { sessions ->
                onSessions(sessions)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val now = System.currentTimeMillis()
                if (sessionTrackers.values.any { it.active }) {
                    local.update { it.copy(sessionElapsedMs = sessionTrackers.values.maxOf { tracker -> tracker.elapsedMs(now) }) }
                }
            }
        }
        viewModelScope.launch {
            ble.sessionsFlow.collect { sessions ->
                if (sessions.none { it.linkState == LinkState.CONNECTED }) stopScene()
            }
        }
        checkForUpdates(force = false)
    }

    fun checkForUpdates(force: Boolean) {
        viewModelScope.launch {
            if (!force && !updater.shouldAutoCheck()) return@launch
            AppEventLog.add("updater", if (force) "Check for updates (manual)" else "Check for updates (auto)")
            local.update { it.copy(updateStatus = if (force) "Checking…" else it.updateStatus) }
            val result = withContext(Dispatchers.IO) {
                runCatching { updater.fetchLatest() }
            }
            updater.markChecked()
            result.onSuccess { release ->
                updater.recordSuccess(release.version)
                AppEventLog.add("updater", "Latest version ${release.version}")
                val newer = ReleaseParser.isNewerVersion(release.version, BuildConfig.VERSION_NAME)
                val dismissed = updater.dismissedTag().equals(release.tagName, ignoreCase = true)
                local.update {
                    it.copy(
                        availableUpdate = if (newer) release else null,
                        updateBannerVisible = newer && !dismissed,
                        updateStatus = when {
                            newer -> "Update available: v${release.version}"
                            force -> "Up to date (v${BuildConfig.VERSION_NAME})"
                            else -> it.updateStatus
                        },
                    )
                }
            }.onFailure {
                val message = it.message ?: "Couldn't reach GitHub"
                updater.recordError(message)
                AppEventLog.addCaught("updater", it)
                if (force) {
                    local.update { state -> state.copy(updateStatus = "Couldn't reach GitHub") }
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        local.value.availableUpdate?.tagName?.let(updater::dismissTag)
        local.update { it.copy(updateBannerVisible = false) }
    }

    fun openUpdateDialog() {
        local.update { it.copy(updateDialogVisible = true, updateNeedsInstallPermission = false) }
    }

    fun closeUpdateDialog() {
        local.update { it.copy(updateDialogVisible = false, updateDownloading = false) }
    }

    fun downloadAndInstallUpdate() {
        val release = local.value.availableUpdate ?: return
        if (!updater.canInstallPackages()) {
            local.update { it.copy(updateNeedsInstallPermission = true) }
            return
        }
        viewModelScope.launch {
            AppEventLog.add("updater", "Download update v${release.version}")
            local.update { it.copy(updateDownloading = true, updateProgress = 0f, updateNeedsInstallPermission = false) }
            val downloaded = withContext(Dispatchers.IO) {
                runCatching {
                    updater.downloadApk(release) { progress ->
                        local.update { it.copy(updateProgress = progress) }
                    }
                }
            }
            downloaded.onSuccess { file ->
                local.update { it.copy(updateDownloading = false, updateApkPath = file.absolutePath, updateProgress = 1f) }
                when (val install = updater.installApk(file)) {
                    InstallResult.Launched -> AppEventLog.add("updater", "Install intent launched")
                    InstallResult.NeedsUnknownSources -> {
                        AppEventLog.add("updater", "Install needs unknown-sources permission")
                        local.update { it.copy(updateNeedsInstallPermission = true) }
                    }
                    is InstallResult.Failed -> {
                        updater.recordError(install.message)
                        AppEventLog.add("updater", "Install failed: ${install.message}")
                        local.update { it.copy(updateStatus = install.message) }
                    }
                }
            }.onFailure {
                val message = it.message ?: "Couldn't download the update"
                updater.recordError(message)
                AppEventLog.addCaught("updater", it)
                local.update {
                    it.copy(updateDownloading = false, updateStatus = "Couldn't download the update")
                }
            }
        }
    }

    fun openUnknownSourcesSettings() {
        getApplication<Application>().startActivity(updater.unknownSourcesIntent())
    }

    fun openUpdateOnGithub() {
        val url = local.value.availableUpdate?.htmlUrl?.ifBlank { null }
            ?: "https://github.com/ryanspencercouk/hoverboard/releases/latest"
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(intent)
    }

    fun onPermissionsResult(granted: Boolean) {
        local.update { it.copy(permissionsGranted = granted) }
        refreshBluetoothState()
        if (granted) maybeAutoReconnect()
    }

    fun refreshBluetoothState() {
        local.update { it.copy(bluetoothEnabled = ble.bluetoothEnabled()) }
    }

    fun maybeAutoReconnect() {
        if (local.value.permissionsGranted && ble.bluetoothEnabled()) {
            ble.maybeReconnect()
        }
    }

    fun openScanner() {
        local.update { it.copy(scannerOpen = true, boardSwitcherOpen = false, boardStatsOpen = false) }
        ble.startScan(local.value.showAllDevices)
    }

    fun closeScanner() {
        local.update { it.copy(scannerOpen = false) }
        ble.stopScan()
    }

    fun openBoardSwitcher() {
        local.update { it.copy(boardSwitcherOpen = true, boardStatsOpen = false, editingMac = null, nicknameDraft = "") }
    }

    fun closeBoardSwitcher() {
        local.update { it.copy(boardSwitcherOpen = false, editingMac = null, nicknameDraft = "") }
    }

    fun openBoardStats() {
        local.update { it.copy(boardStatsOpen = true, boardSwitcherOpen = false, scannerOpen = false) }
    }

    fun closeBoardStats() {
        local.update { it.copy(boardStatsOpen = false) }
    }

    fun resetBoardStats(mac: String) {
        statsStore.reset(mac)
    }

    fun setShowAllDevices(showAll: Boolean) {
        prefs.showAllDevices = showAll
        local.update { it.copy(showAllDevices = showAll) }
        if (local.value.scannerOpen) ble.startScan(showAll)
    }

    fun stopScan() = ble.stopScan()

    fun rescan() {
        ble.startScan(local.value.showAllDevices)
    }

    fun connect(board: ScannedBoard) {
        val existing = ui.value.sessionBoards.firstOrNull { it.mac.equals(board.mac, ignoreCase = true) }
        if (existing != null && DualConnectPolicy.shouldIgnoreDuplicateConnect(existing.linkState)) {
            return
        }
        AppEventLog.add("ui", "Connect ${board.mac}")
        local.update { it.copy(scannerOpen = false, connectedName = board.name) }
        ble.connect(board.mac, board.name)
    }

    fun connectSaved(profile: BoardProfile) {
        AppEventLog.add("ui", "Connect saved ${profile.mac}")
        local.update {
            it.copy(
                scannerOpen = false,
                connectedName = profile.advertisedName.ifBlank { profile.nickname },
            )
        }
        ble.connect(profile.mac, profile.advertisedName.ifBlank { profile.nickname })
    }

    fun toggleSavedBoard(profile: BoardProfile) {
        val session = ui.value.sessionBoards.firstOrNull { it.mac.equals(profile.mac, ignoreCase = true) }
        when {
            session?.linkState == LinkState.CONNECTED -> ble.disconnect(profile.mac, userInitiated = true)
            session != null && DualConnectPolicy.isBusyHandshake(session.linkState) -> Unit
            else -> connectSaved(profile)
        }
    }

    fun cancelBoardConnect(mac: String) {
        ble.disconnect(mac, userInitiated = true)
    }

    fun retryBoardConnect(mac: String, name: String?) {
        local.update { it.copy(dismissedConnectFailures = it.dismissedConnectFailures - mac.uppercase()) }
        ble.connect(mac, name)
    }

    fun dismissConnectFailure(mac: String) {
        local.update { it.copy(dismissedConnectFailures = it.dismissedConnectFailures + mac.uppercase()) }
    }

    fun connectAllSaved() {
        AppEventLog.add("ui", "Connect All")
        ble.connectAll(
            boards.boards.value.take(2).map { profile ->
                profile.mac to profile.advertisedName.ifBlank { profile.nickname }
            },
        )
    }

    fun setAdminTarget(mac: String) {
        ble.setAdminTarget(mac)
        local.update { it.copy(adminTargetMac = mac.uppercase()) }
    }

    fun setLightsTarget(target: String) {
        ble.setLightsTarget(target)
        local.update { it.copy(lightsTarget = target) }
    }

    fun startNicknameEdit(profile: BoardProfile) {
        local.update { it.copy(editingMac = profile.mac, nicknameDraft = profile.nickname) }
    }

    fun setNicknameDraft(value: String) {
        local.update { it.copy(nicknameDraft = value.take(24)) }
    }

    fun applyNicknameChip(name: String) {
        local.update { it.copy(nicknameDraft = name) }
        local.value.editingMac?.let { boards.rename(it, name) }
    }

    fun saveNickname() {
        val mac = local.value.editingMac ?: return
        val name = local.value.nicknameDraft.trim()
        if (name.isNotEmpty()) boards.rename(mac, name)
        local.update { it.copy(editingMac = null, nicknameDraft = "") }
    }

    fun forgetBoard(mac: String) {
        boards.forget(mac)
        if (prefs.lastMac.equals(mac, ignoreCase = true)) {
            prefs.lastMac = null
            prefs.lastName = null
        }
        if (ble.connectedMacs().any { it.equals(mac, ignoreCase = true) }) {
            ble.disconnect(mac, userInitiated = true)
        }
        local.update { it.copy(editingMac = null, nicknameDraft = "") }
    }

    fun disconnect() {
        AppEventLog.add("ui", "Disconnect")
        ble.disconnectAll(userInitiated = true)
    }

    fun reconnect() {
        prefs.autoReconnect = true
        local.update { it.copy(autoReconnect = true) }
        ble.maybeReconnect()
        if (boards.boards.value.isEmpty() && prefs.lastMac == null) openBoardSwitcher()
    }

    fun submitPassword(password: String) {
        local.update { it.copy(passwordDraft = password) }
        ble.submitPassword(password)
    }

    fun cancelPassword() = ble.cancelPasswordPrompt()

    fun setPasswordDraft(value: String) {
        local.update { it.copy(passwordDraft = value.take(6)) }
    }

    fun toggleStandby() {
        val on = ui.value.telemetry.poweredOn != true
        ble.setStandby(on)
    }

    fun setGear(gear: Gear) = ble.setGear(gear)

    fun setPower(level: Int) = ble.setPowerIntensity(level)

    fun setMaxSpeed(level: Int) = ble.setMaxSpeed(level)

    fun setSteering(level: Int) = ble.setSteering(level)

    fun applyPreset(preset: RidingPreset) = ble.applyPreset(preset)

    fun slowDown() {
        viewModelScope.launch {
            val results = ble.slowDownAll { mac -> nicknameFor(mac, null) }
            val summary = SlowDownAll.summarize(results)
            local.update {
                it.copy(
                    slowDownStatus = summary,
                    slowDownRetryVisible = results.any { result -> !result.success },
                )
            }
            AppEventLog.add("ui", summary)
        }
    }

    fun setUnits(mph: Boolean) {
        prefs.displayMph = mph
        local.update { it.copy(displayMph = mph) }
        ble.setUnits(mph)
    }

    fun updateLights(transform: (LightsUi) -> LightsUi) {
        stopScene()
        local.update { it.copy(lights = transform(it.lights)) }
    }

    fun applyLights() {
        stopScene()
        val lights = local.value.lights
        sendLights(lights)
    }

    fun setLightMode(mode: LightMode) {
        stopScene()
        local.update {
            it.copy(lights = it.lights.copy(mode = mode, time = if (mode == LightMode.OFF) it.lights.time else mode.defaultTime))
        }
        applyLightsKeepingSceneStopped()
    }

    fun applyManualColour(red: Int, green: Int, blue: Int) {
        stopScene()
        local.update { it.copy(lights = it.lights.copy(red = red, green = green, blue = blue, mode = LightMode.SOLID, time = 5)) }
        applyLightsKeepingSceneStopped()
    }

    fun startScene(scene: LedScene) {
        if (local.value.activeScene == scene && scenePlayer.isRunning) {
            stopScene()
            return
        }
        stopScene()
        scenePlayer.start(scene)
        local.update { it.copy(activeScene = scene) }
        sceneJob = viewModelScope.launch {
            while (isActive && scenePlayer.isRunning) {
                val colour = scenePlayer.nextColour() ?: break
                local.update {
                    it.copy(
                        lights = it.lights.copy(
                            mode = LightMode.SOLID,
                            time = 5,
                            red = colour.red,
                            green = colour.green,
                            blue = colour.blue,
                        ),
                    )
                }
                if (ble.connectedMacs().isNotEmpty()) {
                    ble.setLights(LightMode.SOLID, 5, colour.red, colour.green, colour.blue)
                }
                delay(scene.intervalMs)
            }
        }
    }

    fun saveCurrentAsFavourite() {
        val lights = local.value.lights
        persistFavourites(FavouriteColours.save(prefs.favouriteColours, RgbColour(lights.red, lights.green, lights.blue)))
    }

    fun tapFavourite(index: Int) {
        val colours = local.value.favouriteColours
        val colour = colours.getOrNull(index)
        if (colour == null) {
            saveCurrentAsFavourite()
        } else {
            applyManualColour(colour.red, colour.green, colour.blue)
        }
    }

    fun replaceFavourite(index: Int) {
        val lights = local.value.lights
        persistFavourites(
            FavouriteColours.replace(
                prefs.favouriteColours,
                index,
                RgbColour(lights.red, lights.green, lights.blue),
            ),
        )
    }

    fun setSendBgr(enabled: Boolean) {
        prefs.sendBgr = enabled
        local.update { it.copy(sendBgr = enabled) }
    }

    fun setSkipMutualAuth(skip: Boolean) {
        prefs.skipMutualAuth = skip
        local.update { it.copy(skipMutualAuth = skip) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        prefs.autoReconnect = enabled
        local.update { it.copy(autoReconnect = enabled) }
        if (enabled) ble.enableAutoReconnect()
    }

    fun startSelfCheck() {
        local.update { it.copy(selfCheckActive = true) }
        ble.startSelfCheck()
    }

    fun stopSelfCheck() {
        local.update { it.copy(selfCheckActive = false) }
        ble.stopSelfCheck()
    }

    fun toggleDiagnostics() {
        local.update { it.copy(diagnosticsOpen = !it.diagnosticsOpen) }
    }

    fun openAdmin() {
        if (pinLock.requiresUnlock) {
            local.update {
                it.copy(pinPadVisible = true, pinPadTarget = PinPadTarget.ADMIN, pinDraft = "", pinError = null)
            }
            return
        }
        AppEventLog.add("ui", "Open Admin")
        local.update { it.copy(adminOpen = true) }
    }

    fun closeAdmin() {
        AppEventLog.add("ui", "Close Admin")
        if (pinLock.enabled) {
            lockParent()
        } else {
            local.update { it.copy(adminOpen = false) }
        }
    }

    fun setActiveTab(tab: Int) {
        val name = if (tab == 1) "Lights" else "Dashboard"
        if (local.value.activeTab != tab) AppEventLog.add("ui", "Tab $name")
        local.update { it.copy(activeTab = tab) }
    }

    fun dismissPinPad() {
        local.update { it.copy(pinPadVisible = false, pinPadTarget = null, pinDraft = "", pinError = null) }
    }

    fun appendPinDigit(digit: Char): PinPadTarget? {
        if (!digit.isDigit()) return null
        val next = (local.value.pinDraft + digit).take(4)
        local.update { it.copy(pinDraft = next, pinError = null) }
        if (next.length < 4) return null
        val now = System.currentTimeMillis()
        if (pinThrottle.isLocked(now)) {
            local.update { it.copy(pinDraft = "", pinError = pinThrottle.countdownText(now), pinLockoutText = pinThrottle.countdownText(now)) }
            return null
        }
        return if (pinStore.matches(next)) {
            pinThrottle.recordSuccess()
            pinLock.unlock()
            val target = local.value.pinPadTarget
            local.update {
                it.copy(
                    pinUnlocked = true,
                    pinPadVisible = false,
                    pinPadTarget = null,
                    pinDraft = "",
                    pinError = null,
                    pinLockoutText = null,
                    adminOpen = true,
                )
            }
            target
        } else {
            pinThrottle.recordFailure(now)
            val lockout = pinThrottle.countdownText(System.currentTimeMillis())
            local.update { it.copy(pinDraft = "", pinError = lockout ?: "Wrong PIN", pinLockoutText = lockout) }
            if (lockout != null) startPinLockoutTicker()
            null
        }
    }

    fun deletePinDigit() {
        local.update { it.copy(pinDraft = it.pinDraft.dropLast(1), pinError = null) }
    }

    fun lockParent() {
        pinLock.lock()
        local.update {
            it.copy(
                pinUnlocked = false,
                adminOpen = false,
                pinPadVisible = false,
                pinPadTarget = null,
                pinDraft = "",
                pinError = null,
            )
        }
    }

    fun onAppBackgrounded() {
        if (pinLock.enabled) lockParent()
    }

    fun onAppStopped() {
        if (pinLock.enabled) lockParent()
    }

    private var pinLockoutJob: Job? = null

    private fun startPinLockoutTicker() {
        pinLockoutJob?.cancel()
        pinLockoutJob = viewModelScope.launch {
            while (pinThrottle.isLocked(System.currentTimeMillis())) {
                val text = pinThrottle.countdownText(System.currentTimeMillis())
                local.update { it.copy(pinLockoutText = text, pinError = text) }
                delay(1_000)
            }
            local.update { it.copy(pinLockoutText = null, pinError = null) }
        }
    }

    fun setPinSetupDraft(value: String) = local.update { it.copy(pinSetupDraft = value.filter { ch -> ch.isDigit() }.take(4)) }
    fun setPinSetupConfirm(value: String) = local.update { it.copy(pinSetupConfirm = value.filter { ch -> ch.isDigit() }.take(4)) }
    fun setPinCurrentDraft(value: String) = local.update { it.copy(pinCurrentDraft = value.filter { ch -> ch.isDigit() }.take(4)) }

    fun enableParentPin(): String? {
        val pin = local.value.pinSetupDraft
        val confirm = local.value.pinSetupConfirm
        if (pin.length != 4) return "Enter a 4-digit PIN"
        if (pin != confirm) return "PIN confirmation does not match"
        pinStore.setPin(pin)
        pinLock.enable()
        pinLock.unlock()
        local.update {
            it.copy(
                pinEnabled = true,
                pinUnlocked = true,
                pinSetupDraft = "",
                pinSetupConfirm = "",
                pinCurrentDraft = "",
            )
        }
        return null
    }

    fun changeParentPin(): String? {
        if (!pinStore.matches(local.value.pinCurrentDraft)) return "Current PIN is wrong"
        val pin = local.value.pinSetupDraft
        val confirm = local.value.pinSetupConfirm
        if (pin.length != 4) return "Enter a 4-digit PIN"
        if (pin != confirm) return "PIN confirmation does not match"
        pinStore.setPin(pin)
        local.update { it.copy(pinSetupDraft = "", pinSetupConfirm = "", pinCurrentDraft = "") }
        return null
    }

    fun disableParentPin(): String? {
        if (!pinStore.matches(local.value.pinCurrentDraft)) return "Current PIN is wrong"
        pinStore.disable()
        pinLock.disable()
        local.update {
            it.copy(
                pinEnabled = false,
                pinUnlocked = false,
                pinSetupDraft = "",
                pinSetupConfirm = "",
                pinCurrentDraft = "",
            )
        }
        return null
    }

    fun dismissLowBattery() {
        batteryTrackers.values.forEach { it.dismiss() }
        local.update { it.copy(lowBatteryVisible = false) }
    }

    fun clearDiag() {
        ble.clearDiag()
        AppEventLog.clear()
        AppEventLog.add("ui", "Cleared debug log")
    }

    fun exportLogText(): String = exportDebugLog()

    fun exportDebugFileName(): String = DebugReportFormatter.fileName()

    fun exportDebugLog(): String {
        val context = getApplication<Application>()
        val state = ui.value
        val screen = when {
            state.adminOpen -> "Admin"
            state.activeTab == 1 -> "Lights"
            else -> "Dashboard"
        }
        val appState = buildList {
            add("activeScreen=$screen")
            add("linkState=${state.linkState}")
            add("status=${state.status}")
            add("scanning=${state.scanning}")
            add("units=${if (state.displayMph) "mph" else "kph"}")
            add("autoReconnect=${state.autoReconnect}")
            add("skipMutualAuth=${state.skipMutualAuth}")
            add("sendBgr=${state.sendBgr}")
            add("showAllDevices=${state.showAllDevices}")
            add("parentPinEnabled=${state.pinEnabled}")
            add(DebugRedaction.redactPinDrafts("pinDraft", state.pinDraft))
            add("updater.lastCheckMs=${updater.lastCheckMs()}")
            add("updater.latestVersion=${updater.lastFetchedVersion() ?: "-"}")
            add("updater.lastError=${updater.lastError() ?: "-"}")
            add("updater.status=${state.updateStatus ?: "-"}")
            add("updater.available=${state.availableUpdate?.version ?: "-"}")
            if (state.savedBoards.isEmpty()) {
                add("savedBoards=none")
            } else {
                state.savedBoards.forEach { profile ->
                    val live = state.sessionBoards.firstOrNull { it.mac.equals(profile.mac, ignoreCase = true) }
                    add(
                        "savedBoard nickname=${profile.nickname} mac=${profile.mac} " +
                            "advertised=${profile.advertisedName} link=${live?.linkState ?: "none"} " +
                            "autoConnect=${state.autoReconnect}",
                    )
                }
            }
        }
        val bleEvents = ble.interleavedBleEvents()
        return DebugReportFormatter.format(
            DebugReportInput(
                appSnapshot = DebugSnapshotCollector.collect(context),
                appState = appState,
                crashReport = CrashStore.read(context),
                bleSnapshot = ble.debugSnapshotLines(),
                appEvents = AppEventLog.snapshot(),
                bleEvents = bleEvents,
            ),
        )
    }

    private fun onSessions(sessions: List<SessionSnapshot>) {
        val now = System.currentTimeMillis()
        val liveMacs = sessions.filter { it.linkState == LinkState.CONNECTED }.map { it.mac.uppercase() }.toSet()
        sessionTrackers.keys.filter { it !in liveMacs }.forEach { mac ->
            sessionTrackers[mac]?.onDisconnected()
            batteryTrackers[mac]?.onLink(false, null, null)
            drainEstimators[mac]?.onLink(false, null, null, now)
        }
        var fired = false
        var banner = false
        sessions.filter { it.linkState == LinkState.CONNECTED }.forEach { snapshot ->
            val mac = snapshot.mac.uppercase()
            val tracker = batteryTrackers.getOrPut(mac) { BatteryAlertTracker() }
            val drain = drainEstimators.getOrPut(mac) { BatteryDrainEstimator() }
            val session = sessionTrackers.getOrPut(mac) { RideSessionTracker() }
            if (tracker.onLink(true, mac, snapshot.telemetry.batteryPercent)) fired = true
            if (tracker.bannerVisible) banner = true
            drain.onLink(true, mac, snapshot.telemetry.batteryPercent, now)
            if (session.onConnected(mac, now)) statsStore.recordSessionStart(mac)
            snapshot.telemetry.speedRaw?.let { speed ->
                session.noteSpeed(speed)
                statsStore.recordTopSpeed(mac, speed)
            }
            snapshot.telemetry.tripRaw?.let { trip ->
                session.noteTrip(trip)
                statsStore.recordLongestRide(mac, trip)
            }
        }
        if (fired) vibrateLowBattery()
        local.update { it.copy(lowBatteryVisible = banner) }
    }

    private fun liveBoardUi(snapshot: SessionSnapshot, displayMph: Boolean): LiveBoardUi {
        val mph = snapshot.telemetry.unitsMph ?: displayMph
        val mac = snapshot.mac.uppercase()
        val drain = drainEstimators[mac]
        return LiveBoardUi(
            mac = mac,
            nickname = nicknameFor(mac, snapshot.name),
            linkState = snapshot.linkState,
            telemetry = snapshot.telemetry,
            speed = TelemetryParser.displaySpeed(snapshot.telemetry.speedRaw, mph),
            odometer = TelemetryParser.displayDistance(snapshot.telemetry.odometerRaw, mph),
            trip = TelemetryParser.displayDistance(snapshot.telemetry.tripRaw, mph),
            sessionElapsedMs = sessionTrackers[mac]?.elapsedMs(System.currentTimeMillis()) ?: 0L,
            batteryEstimateLabel = drain?.estimate?.label ?: "Est. —",
            lowBattery = (snapshot.telemetry.batteryPercent ?: 100) <= 20,
            stats = statsStore.get(mac),
        )
    }

    private fun persistFavourites(next: List<RgbColour>) {
        prefs.favouriteColours = next
        local.update { it.copy(favouriteColours = next) }
    }

    private fun applyLightsKeepingSceneStopped() {
        sendLights(local.value.lights)
    }

    private fun sendLights(lights: LightsUi) {
        ble.setLights(lights.mode, lights.time, lights.red, lights.green, lights.blue)
    }

    private fun stopScene() {
        sceneJob?.cancel()
        sceneJob = null
        scenePlayer.stop()
        if (local.value.activeScene != null) {
            local.update { it.copy(activeScene = null) }
        }
    }

    private fun nicknameFor(mac: String?, fallback: String?): String {
        val profile = boards.profile(mac)
        return profile?.displayName ?: fallback?.takeIf { it.isNotBlank() } ?: "Boards"
    }

    private fun vibrateLowBattery() {
        val context = getApplication<Application>()
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
    }

}
