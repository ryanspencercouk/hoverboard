package com.ihvbd.controller.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import com.ihvbd.controller.data.AppPreferences
import com.ihvbd.controller.data.BoardStore
import com.ihvbd.controller.data.PasswordStore
import com.ihvbd.controller.protocol.BoardTelemetry
import com.ihvbd.controller.protocol.Commands
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.HoverUuids
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.protocol.MutualAuthentication
import com.ihvbd.controller.protocol.RidingPreset
import com.ihvbd.controller.protocol.ScanMatcher
import com.ihvbd.controller.protocol.SlowDown
import com.ihvbd.controller.protocol.TelemetryParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class BleController(
    context: Context,
    private val passwords: PasswordStore,
    private val prefs: AppPreferences,
    private val boards: BoardStore,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val queue = GattQueue { message -> logInfo(message) }
    private val connectMutex = Mutex()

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
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var handshakeJob: Job? = null
    private var watchdogJob: Job? = null
    private var reconnectJob: Job? = null
    private var userDisconnect = false
    private var lastRxAt = 0L
    private var receivedAnyNotify = false
    private var wrongPasswordCount = 0
    private var pendingPassword: String? = null
    private var passwordWaiter: CompletableDeferred<Boolean>? = null
    private val incomingText = Channel<String>(Channel.UNLIMITED)
    private var servicesReady: CompletableDeferred<Boolean>? = null
    private var connectionReady: CompletableDeferred<Boolean>? = null
    private val mutualAuth = MutualAuthentication()
    private var selfCheckActive = false
    private var currentGear: Gear = Gear.BEGINNER
    private var pendingGear: Gear? = null
    private var pendingGearUntil = 0L
    private var pendingMaxSpeed: Int? = null
    private var pendingMaxSpeedUntil = 0L
    private var pendingPower: Int? = null
    private var pendingPowerUntil = 0L
    private var pendingSteering: Int? = null
    private var pendingSteeringUntil = 0L

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::handleScanResult)
        }

        override fun onScanFailed(errorCode: Int) {
            logInfo("Scan failed: $errorCode")
            _status.value = "Scan failed ($errorCode)"
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                logInfo("GATT connected")
                connectionReady?.complete(true)
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                logInfo("GATT disconnected status=$status")
                connectionReady?.complete(false)
                servicesReady?.complete(false)
                queue.failAll()
                handleDrop("Disconnected")
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(HoverUuids.SERVICE)
            writeChar = service?.getCharacteristic(HoverUuids.WRITE)
            notifyChar = service?.getCharacteristic(HoverUuids.NOTIFY)
            writeChar?.let { queue.configureWriteCharacteristic(it) }
            val ok = status == BluetoothGatt.GATT_SUCCESS && writeChar != null && notifyChar != null
            logInfo(
                "Services discovered ok=$ok writeProps=${writeChar?.properties} notifyProps=${notifyChar?.properties}",
            )
            servicesReady?.complete(ok)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            queue.onCharacteristicWrite(status)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            queue.onDescriptorWrite(status)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: return
            onNotifyBytes(value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            onNotifyBytes(value)
        }
    }

    fun bluetoothEnabled(): Boolean = adapter?.isEnabled == true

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
        if (_linkState.value == LinkState.DISCONNECTED) {
            _linkState.value = LinkState.SCANNING
            _status.value = "Scanning"
        }
        scanner.startScan(filters.ifEmpty { null }, settings, scanCallback)
        logInfo(if (showAll) "Scan started (all devices)" else "Scan started (board UUID filter)")
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanning) return
        scanning = false
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (_linkState.value == LinkState.SCANNING) {
            _linkState.value = LinkState.DISCONNECTED
            _status.value = "Disconnected"
        }
    }

    fun connect(mac: String, name: String? = null) {
        userDisconnect = false
        reconnectJob?.cancel()
        scope.launch { connectInternal(mac, name, fromReconnect = false) }
    }

    fun disconnect(userInitiated: Boolean = true) {
        userDisconnect = userInitiated
        reconnectJob?.cancel()
        handshakeJob?.cancel()
        watchdogJob?.cancel()
        closeGatt()
        _linkState.value = LinkState.DISCONNECTED
        _status.value = "Disconnected"
        _connectedMac.value = null
        _authSummary.value = "Idle"
        if (userInitiated) {
            prefs.autoReconnect = false
        }
    }

    fun enableAutoReconnect() {
        prefs.autoReconnect = true
        maybeReconnect()
    }

    fun submitPassword(password: String) {
        val prompt = _passwordPrompt.value ?: return
        pendingPassword = password
        _passwordPrompt.value = null
        passwordWaiter?.complete(true)
        if (_linkState.value != LinkState.AUTHENTICATING && _connectedMac.value == prompt.mac) {
            scope.launch { sendPasswordAndWait(password) }
        }
    }

    fun cancelPasswordPrompt() {
        _passwordPrompt.value = null
        passwordWaiter?.complete(false)
        disconnect(userInitiated = true)
    }

    fun maybeReconnect() {
        if (!prefs.autoReconnect) return
        val mac = prefs.lastMac ?: return
        if (_linkState.value == LinkState.CONNECTED || _linkState.value == LinkState.CONNECTING) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            _linkState.value = LinkState.RECONNECTING
            _status.value = "Looking for last board"
            startScan(showAll = false)
            val foundBoard = withTimeoutOrNull(20_000) {
                while (found[mac] == null && _linkState.value == LinkState.RECONNECTING) {
                    delay(250)
                }
                found[mac]
            }
            if (foundBoard != null && !userDisconnect) {
                connectInternal(mac, foundBoard.name, fromReconnect = true)
            } else if (_linkState.value == LinkState.RECONNECTING) {
                _linkState.value = LinkState.DISCONNECTED
                _status.value = "Last board not in range"
            }
        }
    }

    fun setStandby(on: Boolean) = sendBinary(Commands.standby(on), "standby ${if (on) "on" else "off"}")

    fun setGear(target: Gear) {
        scope.launch {
            val current = _telemetry.value.gear ?: currentGear
            if (current == target) return@launch
            pendingGear = target
            pendingGearUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
            currentGear = target
            _telemetry.update { it.copy(gear = target) }
            val sequence = if (target == Gear.SPORT) Commands.gearUpSequence() else Commands.gearDownSequence()
            sequence.forEachIndexed { index, frame ->
                writeBytes(frame, "gear ${Commands.toHex(frame)}")
                if (index != sequence.lastIndex) delay(Commands.GEAR_FRAME_SPACING_MS)
            }
        }
    }

    fun setPowerIntensity(level: Int) {
        pendingPower = level
        pendingPowerUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(powerIntensity = level) }
        sendBinary(Commands.powerIntensity(level), "power $level")
    }

    fun setMaxSpeed(level: Int) {
        val gear = _telemetry.value.gear ?: currentGear
        if (gear == Gear.BEGINNER && level > 0) {
            _status.value = "Max speed is locked in Beginner gear"
            return
        }
        pendingMaxSpeed = level
        pendingMaxSpeedUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(maxSpeed = level) }
        sendBinary(Commands.maxSpeed(level), "max speed $level")
    }

    fun setSteering(level: Int) {
        pendingSteering = level
        pendingSteeringUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(steeringSensitivity = level) }
        sendBinary(Commands.steeringSensitivity(level), "steering $level")
    }

    fun applyPreset(preset: RidingPreset) {
        applyHeldTargets(
            label = "preset ${preset.label}",
            gear = preset.gear,
            maxSpeed = preset.maxSpeed,
            power = preset.power,
            steering = preset.steering,
            frames = { current -> preset.frames(current) },
        )
    }

    fun slowDown() {
        applyHeldTargets(
            label = "slow down",
            gear = SlowDown.gear,
            maxSpeed = SlowDown.MAX_SPEED,
            power = SlowDown.POWER,
            steering = SlowDown.STEERING,
            frames = { current -> SlowDown.frames(current) },
        )
    }

    private fun applyHeldTargets(
        label: String,
        gear: Gear,
        maxSpeed: Int,
        power: Int,
        steering: Int,
        frames: (Gear) -> List<ByteArray>,
    ) {
        scope.launch {
            val current = _telemetry.value.gear ?: currentGear
            val until = System.currentTimeMillis() + PRESET_HOLD_MS
            pendingGear = gear
            pendingGearUntil = until
            pendingMaxSpeed = maxSpeed
            pendingMaxSpeedUntil = until
            pendingPower = power
            pendingPowerUntil = until
            pendingSteering = steering
            pendingSteeringUntil = until
            currentGear = gear
            _telemetry.update {
                it.copy(
                    gear = gear,
                    maxSpeed = maxSpeed,
                    powerIntensity = power,
                    steeringSensitivity = steering,
                )
            }
            val sequence = frames(current)
            sequence.forEachIndexed { index, frame ->
                writeBytes(frame, "$label ${Commands.toHex(frame)}")
                if (index != sequence.lastIndex) delay(Commands.GEAR_FRAME_SPACING_MS)
            }
        }
    }

    fun setUnits(mph: Boolean) {
        scope.launch {
            writeText(Commands.unitSet(mph))
            delay(80)
            writeBytes(Commands.unitBinary(mph), "unit binary")
            prefs.displayMph = mph
            _telemetry.update { it.copy(unitsMph = mph) }
        }
    }

    fun renameBoard(name: String) = sendText(Commands.rename(name))

    fun changeBoardPassword(password: String) {
        scope.launch {
            writeText(Commands.changeBoardPassword(password))
            _connectedMac.value?.let { passwords.save(it, password) }
        }
    }

    fun enterLockPassword(password: String) =
        sendBinary(Commands.lockPasswordEnter(password), "lock enter")

    fun changeLockPassword(oldPassword: String, newPassword: String) =
        sendBinary(Commands.lockPasswordChange(oldPassword, newPassword), "lock change")

    fun setLights(mode: LightMode, time: Int, red: Int, green: Int, blue: Int) {
        val command = Commands.lightsSet(mode, time, red, green, blue, prefs.sendBgr)
        sendText(command)
    }

    fun queryLights() = sendText(Commands.lightsQuery())

    fun startSelfCheck() {
        selfCheckActive = true
        _selfCheckLog.value = emptyList()
        _telemetry.update { it.copy(selfCheck = emptyList()) }
        sendBinary(Commands.selfCheck(true), "self-check start")
    }

    fun stopSelfCheck() {
        selfCheckActive = false
        sendBinary(Commands.selfCheck(false), "self-check stop")
    }

    fun sendRaw(text: String) = sendText(text)

    fun sendRawHex(hex: String) {
        val bytes = Commands.hexFrame(hex)
        sendBinary(bytes, "raw hex")
    }

    fun clearDiag() {
        _diag.value = emptyList()
    }

    fun exportLogText(): String = DiagExport.format(
        lines = _diag.value,
        deviceName = _connectedName.value ?: prefs.lastName,
        mac = _connectedMac.value ?: prefs.lastMac,
        model = _telemetry.value.model,
        writeInfo = queue.writeInfo(),
        authSummary = _authSummary.value,
        linkState = _linkState.value.name,
    )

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
        found[mac] = board
        _devices.value = found.values.sortedWith(
            compareByDescending<ScannedBoard> { it.matchesBoard }.thenByDescending { it.rssi },
        )
        if (prefs.autoReconnect && !userDisconnect &&
            mac.equals(prefs.lastMac, ignoreCase = true) &&
            (_linkState.value == LinkState.DISCONNECTED ||
                _linkState.value == LinkState.SCANNING ||
                _linkState.value == LinkState.RECONNECTING)
        ) {
            connect(mac, name)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectInternal(mac: String, name: String?, fromReconnect: Boolean) {
        connectMutex.withLock {
            val device = adapter?.getRemoteDevice(mac) ?: run {
                _status.value = "Bluetooth unavailable"
                return
            }
            stopScan()
            closeGatt()
            userDisconnect = false
            wrongPasswordCount = 0
            receivedAnyNotify = false
            mutualAuth.reset()
            _telemetry.value = BoardTelemetry()
            _linkState.value = if (fromReconnect) LinkState.RECONNECTING else LinkState.CONNECTING
            _status.value = "Connecting"
            _connectedMac.value = mac
            _connectedName.value = name ?: prefs.lastName
            connectionReady = CompletableDeferred()
            servicesReady = CompletableDeferred()
            gatt = if (Build.VERSION.SDK_INT >= 23) {
                device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(appContext, false, gattCallback)
            }
            val connected = withTimeoutOrNull(15_000) { connectionReady?.await() } == true
            if (!connected) {
                logInfo("Connect timeout")
                handleDrop("Connect timeout")
                return
            }
            val servicesOk = withTimeoutOrNull(10_000) { servicesReady?.await() } == true
            if (!servicesOk) {
                logInfo("Service discovery failed")
                handleDrop("Board service not found")
                return
            }
            gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            handshakeJob = scope.launch { runHandshake(mac) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runHandshake(mac: String) {
        try {
            _linkState.value = LinkState.AUTHENTICATING
            _status.value = "Enabling notifications"
            enableNotifications()
            delay(200)

            drainIncomingText()
            if (!prefs.skipMutualAuth) {
                _status.value = "Mutual authentication"
                runMutualAuth()
            } else {
                _authSummary.value = "Skipped"
                logInfo("Mutual authentication skipped")
            }

            _status.value = "Checking password"
            val accepted = authenticatePassword(mac)
            if (!accepted) return

            delay(200)
            writeText(Commands.getDevId())
            delay(150)
            writeText(Commands.unitQuery())
            delay(150)
            writeText(Commands.lightsQuery())

            prefs.lastMac = mac
            prefs.lastName = _connectedName.value
            prefs.autoReconnect = true
            boards.remember(mac, _connectedName.value ?: prefs.lastName ?: mac)
            _linkState.value = LinkState.CONNECTED
            _status.value = "Connected"
            startWatchdog()
        } catch (t: Throwable) {
            logInfo("Handshake failed: ${t.message}")
            handleDrop(t.message ?: "Handshake failed")
        }
    }

    private suspend fun runMutualAuth() {
        mutualAuth.reset()
        writeText(mutualAuth.startCommand())
        val deadline = System.currentTimeMillis() + 6_000
        while (System.currentTimeMillis() < deadline && !mutualAuth.isComplete) {
            val msg = waitForText(1_500) ?: continue
            val replies = mutualAuth.onNotification(msg)
            replies.forEach { writeText(it) }
        }
        _authSummary.value = when {
            mutualAuth.isComplete -> "Trusted"
            mutualAuth.trusted -> "Board accepted app, board hash unmatched"
            else -> "Incomplete (continuing)"
        }
        logInfo("Mutual auth: ${_authSummary.value}")
    }

    private suspend fun authenticatePassword(mac: String): Boolean {
        val stored = passwords.get(mac)
        var candidate = stored ?: HoverUuids.DEFAULT_PASSWORD
        pendingPassword = candidate
        while (wrongPasswordCount < 3) {
            val ok = sendPasswordAndWait(candidate)
            if (ok) {
                passwords.save(mac, candidate)
                return true
            }
            wrongPasswordCount += 1
            if (wrongPasswordCount >= 3) {
                passwords.remove(mac)
                _status.value = "Password rejected 3 times"
                disconnect(userInitiated = true)
                return false
            }
            _status.value = "Password rejected"
            val entered = promptForPassword(mac, "Board rejected the code. Enter the 6-character password.")
            if (entered == null) {
                disconnect(userInitiated = true)
                return false
            }
            candidate = entered
        }
        return false
    }

    private suspend fun sendPasswordAndWait(password: String): Boolean {
        val waiter = CompletableDeferred<Boolean>()
        passwordWaiter = waiter
        writeText(Commands.code(password))
        val result = withTimeoutOrNull(8_000) { waiter.await() }
        passwordWaiter = null
        return result == true
    }

    private suspend fun promptForPassword(mac: String, reason: String): String? {
        val waiter = CompletableDeferred<Boolean>()
        passwordWaiter = waiter
        pendingPassword = null
        _passwordPrompt.value = PasswordPrompt(mac, reason, HoverUuids.DEFAULT_PASSWORD)
        val submitted = waiter.await()
        passwordWaiter = null
        return if (submitted) pendingPassword else null
    }

    @SuppressLint("MissingPermission")
    private suspend fun enableNotifications() {
        val gatt = gatt ?: error("No GATT")
        val characteristic = notifyChar ?: error("Notify characteristic missing")
        if (!gatt.setCharacteristicNotification(characteristic, true)) {
            error("Could not enable notifications")
        }
        val cccd = characteristic.getDescriptor(HoverUuids.CCCD)
            ?: error("CCCD missing")
        queue.writeDescriptor(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
    }

    private suspend fun writeText(command: String) {
        writeBytes(Commands.utf8(command), command)
    }

    private suspend fun writeBytes(bytes: ByteArray, label: String) {
        val gatt = gatt ?: error("Not connected")
        val characteristic = writeChar ?: error("Write characteristic missing")
        logTx(label, bytes)
        queue.writeCharacteristic(gatt, characteristic, bytes)
    }

    private fun sendText(command: String) {
        scope.launch {
            runCatching { writeText(command) }.onFailure { logInfo("TX failed: ${it.message}") }
        }
    }

    private fun sendBinary(bytes: ByteArray, label: String) {
        scope.launch {
            runCatching { writeBytes(bytes, label) }.onFailure { logInfo("TX failed: ${it.message}") }
        }
    }

    private fun onNotifyBytes(value: ByteArray) {
        lastRxAt = System.currentTimeMillis()
        receivedAnyNotify = true
        val hex = Commands.toHex(value)
        val ascii = value.toString(Charsets.UTF_8)
        logRx(hex, ascii)
        if (selfCheckActive) {
            _selfCheckLog.update { (it + hex).takeLast(80) }
        }
        val messages = TelemetryParser.parseNotification(value)
        for (message in messages) {
            val confirmTuning = message is com.ihvbd.controller.protocol.BoardMessage.TelemetryFrame &&
                message.type == 0xF6
            _telemetry.update { current ->
                holdPendingControls(TelemetryParser.apply(current, message), confirmTuning)
            }
            _telemetry.value.gear?.let { currentGear = it }
            if (message is com.ihvbd.controller.protocol.BoardMessage.Text) {
                handleText(message.value)
            }
        }
        _telemetry.value.unitsMph?.let { prefs.displayMph = it }
    }

    private fun handleText(text: String) {
        val upper = text.trim().uppercase()
        incomingText.trySend(text)
        when {
            upper.contains("CODE_OK") -> passwordWaiter?.complete(true)
            upper.contains("CODE_NG") -> passwordWaiter?.complete(false)
        }
    }

    private fun drainIncomingText() {
        while (incomingText.tryReceive().isSuccess) {
            // Drop stale notifications from a previous session.
        }
    }

    private suspend fun waitForText(timeoutMs: Long): String? {
        return withTimeoutOrNull(timeoutMs) { incomingText.receive() }
    }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (_linkState.value == LinkState.CONNECTED) {
                delay(500)
                if (receivedAnyNotify && System.currentTimeMillis() - lastRxAt > 3_000) {
                    logInfo("No notifications for 3s, dropping link")
                    handleDrop("Link lost")
                    break
                }
            }
        }
    }

    private fun handleDrop(reason: String) {
        handshakeJob?.cancel()
        watchdogJob?.cancel()
        closeGatt()
        _connectedMac.value = null
        if (userDisconnect) {
            _linkState.value = LinkState.DISCONNECTED
            _status.value = "Disconnected"
            return
        }
        _status.value = reason
        if (prefs.autoReconnect && prefs.lastMac != null) {
            _linkState.value = LinkState.RECONNECTING
            maybeReconnect()
        } else {
            _linkState.value = LinkState.DISCONNECTED
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGatt() {
        queue.failAll()
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeChar = null
        notifyChar = null
    }

    private fun logTx(label: String, bytes: ByteArray) {
        val payload = if (label.all { it.code in 32..126 } && bytes.contentEquals(label.toByteArray())) {
            label
        } else {
            "${Commands.toHex(bytes)}  $label"
        }
        appendDiag(DiagLine.Direction.TX, payload)
    }

    private fun logRx(hex: String, ascii: String) {
        val printable = ascii.all { it == '\n' || it == '\r' || it.code in 32..126 }
        val payload = if (printable && ascii.isNotBlank()) "$ascii  [$hex]" else hex
        appendDiag(DiagLine.Direction.RX, payload)
    }

    private fun logInfo(message: String) {
        appendDiag(DiagLine.Direction.INFO, message)
    }

    private fun appendDiag(direction: DiagLine.Direction, payload: String) {
        val line = DiagLine(System.currentTimeMillis(), direction, payload)
        _diag.update { (it + line).takeLast(DIAG_LIMIT) }
    }

    private fun holdPendingControls(telemetry: BoardTelemetry, confirmTuning: Boolean): BoardTelemetry {
        val now = System.currentTimeMillis()
        var next = telemetry
        pendingGear?.let { wanted ->
            if (confirmTuning && next.gear == wanted) {
                pendingGear = null
            } else if (now < pendingGearUntil) {
                next = next.copy(gear = wanted)
            } else {
                pendingGear = null
            }
        }
        pendingMaxSpeed?.let { wanted ->
            if (confirmTuning && next.maxSpeed == wanted) {
                pendingMaxSpeed = null
            } else if (now < pendingMaxSpeedUntil) {
                next = next.copy(maxSpeed = wanted)
            } else {
                pendingMaxSpeed = null
            }
        }
        pendingPower?.let { wanted ->
            if (confirmTuning && next.powerIntensity == wanted) {
                pendingPower = null
            } else if (now < pendingPowerUntil) {
                next = next.copy(powerIntensity = wanted)
            } else {
                pendingPower = null
            }
        }
        pendingSteering?.let { wanted ->
            if (confirmTuning && next.steeringSensitivity == wanted) {
                pendingSteering = null
            } else if (now < pendingSteeringUntil) {
                next = next.copy(steeringSensitivity = wanted)
            } else {
                pendingSteering = null
            }
        }
        return next
    }

    companion object {
        const val DIAG_LIMIT = 1000
        private const val CONTROL_HOLD_MS = 2_500L
        private const val PRESET_HOLD_MS = 5_000L
    }
}
