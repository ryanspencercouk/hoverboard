package com.ihvbd.controller

import android.app.Application
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ihvbd.controller.ble.DiagLine
import com.ihvbd.controller.ble.LinkState
import com.ihvbd.controller.ble.PasswordPrompt
import com.ihvbd.controller.ble.ScannedBoard
import com.ihvbd.controller.data.BoardProfile
import com.ihvbd.controller.data.BoardStats
import com.ihvbd.controller.data.BoardStatsCodec
import com.ihvbd.controller.data.FavouriteColours
import com.ihvbd.controller.data.RideSessionTracker
import com.ihvbd.controller.protocol.BatteryAlertTracker
import com.ihvbd.controller.protocol.BatteryDrainEstimator
import com.ihvbd.controller.protocol.BoardTelemetry
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.HoverUuids
import com.ihvbd.controller.protocol.LedScene
import com.ihvbd.controller.protocol.LedScenePlayer
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.protocol.PinLock
import com.ihvbd.controller.protocol.RgbColour
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.protocol.TelemetryParser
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
    val renameDraft: String = "",
    val boardPasswordDraft: String = "",
    val lockPasswordDraft: String = "",
    val lockOldDraft: String = "",
    val lockNewDraft: String = "",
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
)

enum class PinPadTarget { TUNING, ADMIN }

class HoverboardViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HoverboardApp
    private val ble = app.ble
    private val prefs = app.preferences
    private val boards = app.boards
    private val statsStore = app.boardStats
    private val pinStore = app.pinStore
    private val pinLock = PinLock(pinStore.isEnabled())
    private val batteryTracker = BatteryAlertTracker()
    private val drainEstimator = BatteryDrainEstimator()
    private val sessionTracker = RideSessionTracker()
    private val scenePlayer = LedScenePlayer()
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        viewModelScope.launch {
            combine(ble.linkState, ble.telemetry, ble.connectedMac) { link, telemetry, mac ->
                RideSnapshot(link, telemetry, mac)
            }.collect { snapshot ->
                onRideSnapshot(snapshot)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                if (sessionTracker.active) {
                    local.update { it.copy(sessionElapsedMs = sessionTracker.elapsedMs(System.currentTimeMillis())) }
                }
            }
        }
        viewModelScope.launch {
            ble.linkState.collect { link ->
                if (link != LinkState.CONNECTED) stopScene()
            }
        }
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
        if (ble.linkState.value != LinkState.CONNECTED) ble.stopScan()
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

    fun connect(board: ScannedBoard) {
        local.update { it.copy(scannerOpen = false, boardSwitcherOpen = false, connectedName = board.name) }
        ble.connect(board.mac, board.name)
    }

    fun connectSaved(profile: BoardProfile) {
        local.update {
            it.copy(
                boardSwitcherOpen = false,
                scannerOpen = false,
                connectedName = profile.advertisedName.ifBlank { profile.nickname },
            )
        }
        if (ble.connectedMac.value.equals(profile.mac, ignoreCase = true) &&
            ble.linkState.value == LinkState.CONNECTED
        ) {
            return
        }
        ble.connect(profile.mac, profile.advertisedName.ifBlank { profile.nickname })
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
        if (ble.connectedMac.value.equals(mac, ignoreCase = true)) {
            ble.disconnect(userInitiated = true)
        }
        local.update { it.copy(editingMac = null, nicknameDraft = "") }
    }

    fun disconnect() = ble.disconnect(userInitiated = true)

    fun reconnect() {
        prefs.autoReconnect = true
        local.update { it.copy(autoReconnect = true) }
        val mac = prefs.lastMac
        if (mac != null) ble.connect(mac, prefs.lastName) else openBoardSwitcher()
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

    fun slowDown() = ble.slowDown()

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
        ble.setLights(lights.mode, lights.time, lights.red, lights.green, lights.blue)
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
                if (ble.linkState.value == LinkState.CONNECTED) {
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

    fun renameBoard(name: String) = ble.renameBoard(name)

    fun changeBoardPassword(password: String) = ble.changeBoardPassword(password)

    fun enterLockPassword(password: String) =
        ble.enterLockPassword(password)

    fun changeLockPassword(oldPassword: String, newPassword: String) =
        ble.changeLockPassword(oldPassword, newPassword)

    fun setRenameDraft(value: String) = local.update { it.copy(renameDraft = value.take(20)) }
    fun setBoardPasswordDraft(value: String) = local.update { it.copy(boardPasswordDraft = value.take(6)) }
    fun setLockPasswordDraft(value: String) = local.update { it.copy(lockPasswordDraft = value.take(6)) }
    fun setLockOldDraft(value: String) = local.update { it.copy(lockOldDraft = value.take(6)) }
    fun setLockNewDraft(value: String) = local.update { it.copy(lockNewDraft = value.take(6)) }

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

    fun requestTuning(): Boolean {
        if (!pinLock.requiresUnlock) return true
        local.update {
            it.copy(pinPadVisible = true, pinPadTarget = PinPadTarget.TUNING, pinDraft = "", pinError = null)
        }
        return false
    }

    fun openAdmin() {
        if (pinLock.requiresUnlock) {
            local.update {
                it.copy(pinPadVisible = true, pinPadTarget = PinPadTarget.ADMIN, pinDraft = "", pinError = null)
            }
            return
        }
        local.update { it.copy(adminOpen = true) }
    }

    fun closeAdmin() {
        local.update { it.copy(adminOpen = false) }
    }

    fun dismissPinPad() {
        local.update { it.copy(pinPadVisible = false, pinPadTarget = null, pinDraft = "", pinError = null) }
    }

    fun appendPinDigit(digit: Char): PinPadTarget? {
        if (!digit.isDigit()) return null
        val next = (local.value.pinDraft + digit).take(4)
        local.update { it.copy(pinDraft = next, pinError = null) }
        if (next.length < 4) return null
        return if (pinStore.matches(next)) {
            pinLock.unlock()
            val target = local.value.pinPadTarget
            local.update {
                it.copy(
                    pinUnlocked = true,
                    pinPadVisible = false,
                    pinPadTarget = null,
                    pinDraft = "",
                    pinError = null,
                    adminOpen = target == PinPadTarget.ADMIN || it.adminOpen,
                )
            }
            target
        } else {
            local.update { it.copy(pinDraft = "", pinError = "Wrong PIN") }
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
        batteryTracker.dismiss()
        local.update { it.copy(lowBatteryVisible = false) }
    }

    fun clearDiag() = ble.clearDiag()

    fun exportLogText(): String = ble.exportLogText()

    fun sendRaw(text: String) = ble.sendRaw(text)

    private fun onRideSnapshot(snapshot: RideSnapshot) {
        val now = System.currentTimeMillis()
        val connected = snapshot.link == LinkState.CONNECTED
        val fired = batteryTracker.onLink(connected, snapshot.mac, snapshot.telemetry.batteryPercent)
        if (fired) vibrateLowBattery()
        val estimate = drainEstimator.onLink(connected, snapshot.mac, snapshot.telemetry.batteryPercent, now)
        if (connected && snapshot.mac != null) {
            val started = sessionTracker.onConnected(snapshot.mac, now)
            if (started) statsStore.recordSessionStart(snapshot.mac)
            snapshot.telemetry.speedRaw?.let { speed ->
                sessionTracker.noteSpeed(speed)
                statsStore.recordTopSpeed(snapshot.mac, speed)
            }
            snapshot.telemetry.tripRaw?.let { trip ->
                sessionTracker.noteTrip(trip)
                statsStore.recordLongestRide(snapshot.mac, trip)
            }
        } else if (!connected) {
            sessionTracker.onDisconnected()
        }
        local.update {
            it.copy(
                lowBatteryVisible = batteryTracker.bannerVisible,
                batteryEstimateLabel = if (connected) estimate.label else "Est. —",
                sessionElapsedMs = sessionTracker.elapsedMs(now),
            )
        }
    }

    private fun persistFavourites(next: List<RgbColour>) {
        prefs.favouriteColours = next
        local.update { it.copy(favouriteColours = next) }
    }

    private fun applyLightsKeepingSceneStopped() {
        val lights = local.value.lights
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

    private data class RideSnapshot(
        val link: LinkState,
        val telemetry: BoardTelemetry,
        val mac: String?,
    )
}
