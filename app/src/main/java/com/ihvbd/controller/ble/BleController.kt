package com.ihvbd.controller.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.ihvbd.controller.data.AppPreferences
import com.ihvbd.controller.data.BoardStore
import com.ihvbd.controller.data.PasswordStore
import com.ihvbd.controller.debug.AppEventLog
import com.ihvbd.controller.protocol.BoardTelemetry
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.HoverUuids
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.protocol.ScanMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

data class SessionSnapshot(
    val mac: String,
    val name: String?,
    val linkState: LinkState,
    val status: String,
    val telemetry: BoardTelemetry,
    val diag: List<DiagLine>,
    val selfCheckLog: List<String>,
    val authSummary: String,
)

class BleController(
    context: Context,
    private val passwords: PasswordStore,
    private val prefs: AppPreferences,
    private val boards: BoardStore,
) : BleBoardSession.Listener {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val sessions = ConcurrentHashMap<String, BleBoardSession>()
    private val userDisconnected = ConcurrentHashMap.newKeySet<String>()

    private val _sessions = MutableStateFlow<List<SessionSnapshot>>(emptyList())
    val sessionsFlow: StateFlow<List<SessionSnapshot>> = _sessions.asStateFlow()

    private val _linkState = MutableStateFlow(LinkState.DISCONNECTED)
    val linkState: StateFlow<LinkState> = _linkState.asStateFlow()

    private val _devices = MutableStateFlow<List<ScannedBoard>>(emptyList())
    val devices: StateFlow<List<ScannedBoard>> = _devices.asStateFlow()

    private val _telemetry = MutableStateFlow(BoardTelemetry())
    val telemetry: StateFlow<BoardTelemetry> = _telemetry.asStateFlow()

    private val _connectedMac = MutableStateFlow<String?>(null)
    val connectedMac: StateFlow<String?> = _connectedMac.asStateFlow()

    private val _connectedName = MutableStateFlow<String?>(null)
    val connectedName: StateFlow<String?> = _connectedName.asStateFlow()

    private val _status = MutableStateFlow("Disconnected")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _diag = MutableStateFlow<List<DiagLine>>(emptyList())
    val diag: StateFlow<List<DiagLine>> = _diag.asStateFlow()

    private val _passwordPrompt = MutableStateFlow<PasswordPrompt?>(null)
    val passwordPrompt: StateFlow<PasswordPrompt?> = _passwordPrompt.asStateFlow()

    private val _selfCheckLog = MutableStateFlow<List<String>>(emptyList())
    val selfCheckLog: StateFlow<List<String>> = _selfCheckLog.asStateFlow()

    private val _authSummary = MutableStateFlow("Idle")
    val authSummary: StateFlow<String> = _authSummary.asStateFlow()

    private val found = ConcurrentHashMap<String, ScannedBoard>()
    private var scanning = false
    private var scanPausedForConnect = false
    private var reconnectJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var reconnectAttempt = 0
    private val connectQueueMutex = Mutex()
    private var focusedMac: String? = null
    var adminTargetMac: String? = null
        private set
    var lightsTarget: String = LightsRouter.BOTH
        private set

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::handleScanResult)
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            scanTimeoutJob?.cancel()
            _status.value = "Scan failed ($errorCode)"
            AppEventLog.add("ble", "Scan failed error=$errorCode")
        }
    }

    fun bluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun connectedMacs(): List<String> =
        sessions.values.filter { it.linkState.value == LinkState.CONNECTED }.map { it.mac }

    fun scanningActive(): Boolean = scanning

    private fun activeSessionCount(): Int =
        DualConnectPolicy.activeCount(sessions.values.map { it.linkState.value })

    fun setAdminTarget(mac: String?) {
        adminTargetMac = mac?.uppercase()
        publish()
    }

    fun setLightsTarget(target: String) {
        lightsTarget = target
    }

    @SuppressLint("MissingPermission")
    fun startScan(showAll: Boolean = prefs.showAllDevices) {
        val scanner = adapter?.bluetoothLeScanner
        if (adapter?.isEnabled != true || scanner == null) {
            _status.value = "Bluetooth is off"
            return
        }
        stopScan()
        found.clear()
        _devices.value = emptyList()
        prefs.showAllDevices = showAll
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        val filters = if (showAll) {
            emptyList()
        } else {
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HoverUuids.SERVICE)).build())
        }
        scanning = true
        AppEventLog.add("ble", "Scan start showAll=$showAll filters=${if (showAll) "none" else HoverUuids.SERVICE}")
        if (connectedMacs().isEmpty() && _linkState.value == LinkState.DISCONNECTED) {
            _linkState.value = LinkState.SCANNING
            _status.value = "Scanning"
        }
        scanner.startScan(filters.ifEmpty { null }, settings, scanCallback)
        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(ReconnectPolicy.SCAN_TIMEOUT_MS)
            if (scanning) {
                AppEventLog.add("ble", "Scan timeout")
                stopScan()
                if (connectedMacs().isEmpty()) {
                    _status.value = "Scan timed out"
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanning) return
        scanning = false
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        AppEventLog.add("ble", "Scan stop")
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (_linkState.value == LinkState.SCANNING && connectedMacs().isEmpty()) {
            _linkState.value = LinkState.DISCONNECTED
            _status.value = "Disconnected"
        }
    }

    fun connect(mac: String, name: String? = null, fromAutoReconnect: Boolean = false) {
        if (DualConnectPolicy.shouldCancelReconnectJob(fromAutoReconnect)) {
            reconnectJob?.cancel()
        }
        scope.launch { connectSerialized(mac, name, fromAutoReconnect) }
    }

    fun connectAll(saved: List<Pair<String, String?>>) {
        reconnectJob?.cancel()
        scope.launch {
            saved.take(MAX_SESSIONS).forEach { (mac, name) ->
                if (sessions[mac.uppercase()]?.linkState?.value != LinkState.CONNECTED) {
                    connectSerialized(mac, name, fromAutoReconnect = false)
                }
            }
        }
    }

    private suspend fun connectSerialized(mac: String, name: String?, fromAutoReconnect: Boolean) {
        if (adapter?.isEnabled != true) {
            _status.value = "Bluetooth is off"
            publish()
            return
        }
        connectQueueMutex.withLock {
            val key = mac.uppercase()
            userDisconnected.remove(key)
            val existing = sessions[key]
            if (DualConnectPolicy.shouldIgnoreDuplicateConnect(existing?.linkState?.value)) {
                existing?.connectAndWait(name, fromAutoReconnect)
                publish()
                return
            }
            if (existing == null && activeSessionCount() >= MAX_SESSIONS) {
                _status.value = "Two boards are already connected"
                publish()
                return
            }
            pauseScanForConnect()
            val session = existing ?: BleBoardSession(appContext, key, name, passwords, prefs, boards, this).also {
                sessions[key] = it
            }
            focusedMac = focusedMac ?: key
            adminTargetMac = adminTargetMac ?: key
            session.connectAndWait(name, fromAutoReconnect)
            if (session.linkState.value == LinkState.DISCONNECTED &&
                (session.status.value.contains("timeout", ignoreCase = true) ||
                    session.status.value.contains("not found", ignoreCase = true))
            ) {
                // Keep the failed session visible so the UI can offer Retry.
            }
            delay(DualConnectPolicy.CONNECT_GAP_MS)
            resumeScanAfterConnect()
            publish()
        }
    }

    fun disconnect(mac: String? = null, userInitiated: Boolean = true) {
        val key = (mac ?: focusedMac ?: connectedMacs().firstOrNull())?.uppercase() ?: return
        if (userInitiated) {
            userDisconnected.add(key)
            reconnectJob?.cancel()
            reconnectJob = null
        }
        sessions[key]?.close()
        sessions.remove(key)
        if (focusedMac.equals(key, ignoreCase = true)) {
            focusedMac = connectedMacs().firstOrNull()
        }
        if (adminTargetMac.equals(key, ignoreCase = true)) {
            adminTargetMac = connectedMacs().firstOrNull()
        }
        publish()
    }

    fun disconnectAll(userInitiated: Boolean = true) {
        reconnectJob?.cancel()
        reconnectJob = null
        sessions.keys.toList().forEach { disconnect(it, userInitiated) }
        if (userInitiated) prefs.autoReconnect = false
    }

    fun enableAutoReconnect() {
        prefs.autoReconnect = true
        maybeReconnect()
    }

    fun submitPassword(password: String) {
        val prompt = _passwordPrompt.value ?: return
        sessions[prompt.mac.uppercase()]?.submitPassword(password)
    }

    fun cancelPasswordPrompt() {
        val prompt = _passwordPrompt.value ?: return
        sessions[prompt.mac.uppercase()]?.cancelPasswordPrompt()
        _passwordPrompt.value = null
    }

    fun maybeReconnect() {
        if (!prefs.autoReconnect) return
        if (adapter?.isEnabled != true) {
            _status.value = "Bluetooth is off"
            return
        }
        val targets = reconnectTargets()
        if (targets.isEmpty()) return
        if (targets.all { sessions[it]?.linkState?.value == LinkState.CONNECTED }) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            reconnectAttempt = 0
            while (ReconnectPolicy.shouldRetry(reconnectAttempt + 1)) {
                reconnectAttempt += 1
                if (connectedMacs().isEmpty()) {
                    _linkState.value = LinkState.RECONNECTING
                    _status.value = "Looking for saved boards"
                }
                startScan(showAll = false)
                val deadline = System.currentTimeMillis() + ReconnectPolicy.SCAN_TIMEOUT_MS
                while (System.currentTimeMillis() < deadline) {
                    targets.forEach { mac ->
                        val board = found.entries.firstOrNull { it.key.equals(mac, ignoreCase = true) }?.value
                        val live = sessions[mac.uppercase()]?.linkState?.value
                        if (mac.uppercase() !in userDisconnected &&
                            DualConnectPolicy.canStartConnect(live)
                        ) {
                            connectSerialized(board?.mac ?: mac, board?.name, fromAutoReconnect = true)
                        }
                    }
                    if (targets.all { mac ->
                            sessions[mac.uppercase()]?.linkState?.value == LinkState.CONNECTED ||
                                mac.uppercase() in userDisconnected
                        }
                    ) {
                        reconnectAttempt = 0
                        return@launch
                    }
                    delay(250)
                }
                stopScan()
                if (!ReconnectPolicy.shouldRetry(reconnectAttempt + 1)) break
                delay(ReconnectPolicy.delayMs(reconnectAttempt))
            }
            if (connectedMacs().isEmpty() && _linkState.value == LinkState.RECONNECTING) {
                _linkState.value = LinkState.DISCONNECTED
                _status.value = "Saved boards not in range"
            }
        }
    }

    fun setStandby(on: Boolean) = targetSession()?.setStandby(on)
    fun setGear(target: Gear) = targetSession()?.setGear(target)
    fun setPowerIntensity(level: Int) = targetSession()?.setPowerIntensity(level)
    fun setMaxSpeed(level: Int) = targetSession()?.setMaxSpeed(level)
    fun setSteering(level: Int) = targetSession()?.setSteering(level)
    fun applyPreset(preset: RidingPreset) = targetSession()?.applyPreset(preset)
    fun slowDown() = targetSession()?.slowDown()

    suspend fun slowDownAll(nicknames: (String) -> String): List<BoardWriteResult> {
        val live = connectedSessions()
        return live.map { session ->
            BoardWriteResult(
                nickname = nicknames(session.mac),
                success = session.slowDownAndWait(),
            )
        }
    }

    fun setUnits(mph: Boolean) {
        connectedSessions().forEach { it.setUnits(mph) }
        prefs.displayMph = mph
    }

    fun setLights(mode: LightMode, time: Int, red: Int, green: Int, blue: Int) {
        val macs = LightsRouter.targets(connectedMacs(), lightsTarget)
        macs.forEach { mac -> sessions[mac]?.setLights(mode, time, red, green, blue) }
    }

    fun startSelfCheck() = targetSession()?.startSelfCheck()
    fun stopSelfCheck() = targetSession()?.stopSelfCheck()
    fun clearDiag() {
        sessions.values.forEach { it.clearDiag() }
    }

    fun debugSnapshotLines(): List<String> = buildList {
        add("scanning=$scanning scanPausedForConnect=$scanPausedForConnect showAll=${prefs.showAllDevices}")
        add("scanFilter=${if (prefs.showAllDevices) "none" else HoverUuids.SERVICE}")
        add("reconnectJobActive=${reconnectJob?.isActive == true}")
        add("adapterEnabled=${bluetoothEnabled()}")
        if (found.isEmpty()) {
            add("discovered=none")
        } else {
            found.values.sortedByDescending { it.rssi }.forEach { board ->
                add("discovered mac=${board.mac} name=${board.name} rssi=${board.rssi} match=${board.matchesBoard}")
            }
        }
        if (sessions.isEmpty()) {
            add("sessions=none")
        } else {
            sessions.values.sortedBy { it.mac }.forEach { session ->
                addAll(session.debugSnapshotLines())
            }
        }
    }

    fun interleavedBleEvents(): List<String> {
        val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US)
        val bleLines = sessions.values.flatMap { session ->
            session.diagLines().map { line ->
                Triple(line.timestampMs, session.mac, "${line.direction} ${line.payload}")
            }
        }
        val appLines = AppEventLog.snapshot().map { event ->
            Triple(event.timestampMs, event.category, event.message)
        }
        return (bleLines + appLines)
            .sortedBy { it.first }
            .takeLast(2_000)
            .map { (ts, source, payload) -> "${time.format(java.util.Date(ts))}  $source  $payload" }
    }

    fun exportLogText(nickname: String? = null): String {
        val summary = buildString {
            appendLine("iHVBD multi-board session summary")
            if (sessions.isEmpty()) {
                appendLine("sessions=none")
            } else {
                sessions.values.sortedBy { it.mac }.forEach { session ->
                    appendLine(
                        "session mac=${session.mac} name=${session.connectedName.value ?: "-"} " +
                            "link=${session.linkState.value} status=${session.status.value}",
                    )
                }
            }
            appendLine("---")
        }
        val focused = targetSession()?.exportLogText(nickname) ?: DiagExport.format(
            lines = emptyList(),
            deviceName = nickname,
            mac = adminTargetMac,
            model = null,
            writeInfo = null,
            authSummary = null,
            linkState = _linkState.value.name,
        )
        return summary + focused
    }

    override fun onSessionChanged(session: BleBoardSession) {
        publish()
    }

    override fun onPasswordPrompt(session: BleBoardSession, prompt: PasswordPrompt?) {
        if (prompt != null) {
            _passwordPrompt.value = prompt
        } else if (_passwordPrompt.value?.mac.equals(session.mac, ignoreCase = true)) {
            _passwordPrompt.value = sessions.values.firstNotNullOfOrNull { it.passwordPrompt.value }
        }
    }

    override fun onSessionDropped(session: BleBoardSession, reason: String) {
        if (prefs.autoReconnect && session.mac !in userDisconnected) {
            maybeReconnect()
        }
        publish()
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val mac = device.address ?: return
        val record = result.scanRecord
        val uuids = record?.serviceUuids?.map { it.uuid.toString() }.orEmpty()
        val matches = ScanMatcher.matchesAdvertisement(uuids, record?.bytes, showAll = false)
        if (!prefs.showAllDevices && !matches) return
        val name = record?.deviceName ?: device.name ?: "Unknown"
        val board = ScannedBoard(mac, name, result.rssi, matches)
        val firstSeen = found.put(mac, board) == null
        if (firstSeen) {
            AppEventLog.add("ble", "Scan result mac=$mac name=$name rssi=${result.rssi} match=$matches")
        }
        _devices.value = found.values.sortedWith(
            compareByDescending<ScannedBoard> { it.matchesBoard }.thenByDescending { it.rssi },
        )
        val saved = boards.profile(mac) != null || prefs.lastMac.equals(mac, ignoreCase = true)
        val existing = sessions[mac.uppercase()]?.linkState?.value
        if (prefs.autoReconnect && saved && mac.uppercase() !in userDisconnected &&
            DualConnectPolicy.canStartConnect(existing) &&
            (existing != null || activeSessionCount() < MAX_SESSIONS)
        ) {
            connect(mac, name, fromAutoReconnect = true)
        }
    }

    @SuppressLint("MissingPermission")
    private fun pauseScanForConnect() {
        if (!scanning) return
        scanPausedForConnect = true
        scanning = false
        AppEventLog.add("ble", "Scan paused for GATT connect")
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
    }

    private fun resumeScanAfterConnect() {
        if (!scanPausedForConnect) return
        scanPausedForConnect = false
        val needsDiscovery = reconnectTargets().any { mac ->
            DualConnectPolicy.canStartConnect(sessions[mac]?.linkState?.value)
        }
        if (needsDiscovery || prefs.autoReconnect) {
            startScan(showAll = prefs.showAllDevices)
        }
    }

    private fun reconnectTargets(): List<String> {
        val saved = boards.boards.value.map { it.mac.uppercase() }
        val last = listOfNotNull(prefs.lastMac?.uppercase())
        return (saved + last).distinct().filter { it !in userDisconnected }.take(MAX_SESSIONS)
    }

    private fun connectedSessions(): List<BleBoardSession> =
        sessions.values.filter { it.linkState.value == LinkState.CONNECTED }

    private fun targetSession(): BleBoardSession? {
        val mac = adminTargetMac ?: focusedMac ?: connectedMacs().firstOrNull()
        return mac?.let { sessions[it.uppercase()] } ?: connectedSessions().firstOrNull()
    }

    private fun publish() {
        val snapshots = sessions.values.map { session ->
            SessionSnapshot(
                mac = session.mac,
                name = session.connectedName.value,
                linkState = session.linkState.value,
                status = session.status.value,
                telemetry = session.telemetry.value,
                diag = session.diag.value,
                selfCheckLog = session.selfCheckLog.value,
                authSummary = session.authSummary.value,
            )
        }.sortedBy { it.mac }
        _sessions.value = snapshots
        val live = snapshots.filter { it.linkState == LinkState.CONNECTED }
        val focus = snapshots.firstOrNull { it.mac.equals(adminTargetMac, ignoreCase = true) }
            ?: live.firstOrNull()
            ?: snapshots.firstOrNull()
        focusedMac = live.firstOrNull()?.mac ?: focus?.mac
        _connectedMac.value = live.firstOrNull()?.mac
        _connectedName.value = live.firstOrNull()?.name
        _telemetry.value = focus?.telemetry ?: BoardTelemetry()
        _diag.value = focus?.diag.orEmpty()
        _selfCheckLog.value = focus?.selfCheckLog.orEmpty()
        _authSummary.value = focus?.authSummary ?: "Idle"
        _linkState.value = when {
            live.isNotEmpty() -> LinkState.CONNECTED
            snapshots.any { it.linkState == LinkState.AUTHENTICATING } -> LinkState.AUTHENTICATING
            snapshots.any { it.linkState == LinkState.CONNECTING } -> LinkState.CONNECTING
            snapshots.any { it.linkState == LinkState.RECONNECTING } -> LinkState.RECONNECTING
            scanning -> LinkState.SCANNING
            else -> LinkState.DISCONNECTED
        }
        _status.value = when {
            live.size >= 2 -> "2 boards live"
            live.size == 1 -> live.first().status
            else -> focus?.status ?: if (scanning) "Scanning" else "Disconnected"
        }
    }

    companion object {
        const val MAX_SESSIONS = DualConnectPolicy.MAX_SESSIONS
    }
}
