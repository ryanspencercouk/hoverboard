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
import android.content.Context
import android.os.Build
import com.ihvbd.controller.data.AppPreferences
import com.ihvbd.controller.data.BoardStore
import com.ihvbd.controller.data.PasswordStore
import com.ihvbd.controller.debug.AppEventLog
import com.ihvbd.controller.debug.DebugRedaction
import com.ihvbd.controller.protocol.BoardTelemetry
import com.ihvbd.controller.protocol.Commands
import com.ihvbd.controller.protocol.Gear
import com.ihvbd.controller.protocol.HoverUuids
import com.ihvbd.controller.protocol.LightMode
import com.ihvbd.controller.protocol.MutualAuthentication
import com.ihvbd.controller.protocol.RidingPreset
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class BleBoardSession(
    context: Context,
    val mac: String,
    initialName: String?,
    private val passwords: PasswordStore,
    private val prefs: AppPreferences,
    private val boards: BoardStore,
    private val listener: Listener,
) {
    interface Listener {
        fun onSessionChanged(session: BleBoardSession)
        fun onPasswordPrompt(session: BleBoardSession, prompt: PasswordPrompt?)
        fun onSessionDropped(session: BleBoardSession, reason: String)
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val queue = GattQueue { message -> logInfo(message) }
    private val connectMutex = Mutex()
    private val writeSerializer = WriteSerializer()
    private val controlWrites = BleControlWrites(
        writeBytes = { bytes, label -> writeBytes(bytes, label) },
        writeText = { command -> writeText(command) },
        pause = { delay(it) },
    )

    private val _linkState = MutableStateFlow(LinkState.DISCONNECTED)
    val linkState: StateFlow<LinkState> = _linkState.asStateFlow()

    private val _telemetry = MutableStateFlow(BoardTelemetry())
    val telemetry: StateFlow<BoardTelemetry> = _telemetry.asStateFlow()

    private val _connectedName = MutableStateFlow(initialName)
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

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private var handshakeJob: Job? = null
    private var watchdogJob: Job? = null
    private var userDisconnect = false
    private var lastRxAt = 0L
    private var lastGattStatus: Int? = null
    private var lastGattState: Int? = null
    private var negotiatedMtu: Int? = null
    private var reconnectAttempts = 0
    private var discoveredUuids: List<String> = emptyList()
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

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            lastGattStatus = status
            lastGattState = newState
            logInfo("onConnectionStateChange status=$status newState=$newState")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                logInfo("GATT connected")
                connectionReady?.complete(true)
                runCatching { gatt.requestMtu(185) }
                    .onFailure { logInfo("requestMtu failed: ${it.message}") }
                runCatching { gatt.discoverServices() }
                    .onFailure { logInfo("discoverServices failed: ${it.message}") }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                logInfo("GATT disconnected status=$status")
                connectionReady?.complete(false)
                servicesReady?.complete(false)
                queue.failAll()
                handleDrop("Disconnected")
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            negotiatedMtu = mtu
            logInfo("onMtuChanged mtu=$mtu status=$status")
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(HoverUuids.SERVICE)
            writeChar = service?.getCharacteristic(HoverUuids.WRITE)
            notifyChar = service?.getCharacteristic(HoverUuids.NOTIFY)
            writeChar?.let { queue.configureWriteCharacteristic(it) }
            discoveredUuids = gatt.services.orEmpty().flatMap { svc ->
                listOf("service=${svc.uuid}") + svc.characteristics.orEmpty().map { "char=${it.uuid}" }
            }
            val ok = status == BluetoothGatt.GATT_SUCCESS && writeChar != null && notifyChar != null
            logInfo(
                "onServicesDiscovered status=$status ok=$ok writeProps=${writeChar?.properties} " +
                    "notifyProps=${notifyChar?.properties} uuids=${discoveredUuids.joinToString()}",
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
            logInfo("CCCD onDescriptorWrite uuid=${descriptor.uuid} status=$status")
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

    fun connect(name: String? = null, fromReconnect: Boolean = false) {
        if (DualConnectPolicy.shouldIgnoreDuplicateConnect(_linkState.value)) {
            if (name != null) _connectedName.value = name
            return
        }
        userDisconnect = false
        if (name != null) _connectedName.value = name
        scope.launch { connectInternal(fromReconnect) }
    }

    suspend fun connectAndWait(name: String? = null, fromReconnect: Boolean = false) {
        if (DualConnectPolicy.shouldIgnoreDuplicateConnect(_linkState.value) &&
            _linkState.value != LinkState.CONNECTED
        ) {
            waitUntilSettled()
            return
        }
        if (_linkState.value == LinkState.CONNECTED) return
        userDisconnect = false
        if (name != null) _connectedName.value = name
        connectInternal(fromReconnect)
        waitUntilSettled()
    }

    private suspend fun waitUntilSettled() {
        val deadline = System.currentTimeMillis() + 35_000
        while (System.currentTimeMillis() < deadline) {
            val state = _linkState.value
            if (state == LinkState.CONNECTED || state == LinkState.DISCONNECTED) return
            delay(150)
        }
    }

    fun disconnect(userInitiated: Boolean = true) {
        userDisconnect = userInitiated
        handshakeJob?.cancel()
        watchdogJob?.cancel()
        closeGatt()
        _linkState.value = LinkState.DISCONNECTED
        _status.value = "Disconnected"
        _authSummary.value = "Idle"
        listener.onPasswordPrompt(this, null)
        listener.onSessionChanged(this@BleBoardSession)
    }

    fun close() {
        disconnect(userInitiated = true)
        scope.cancel()
    }

    fun submitPassword(password: String) {
        val prompt = _passwordPrompt.value ?: return
        pendingPassword = password
        _passwordPrompt.value = null
        listener.onPasswordPrompt(this, null)
        passwordWaiter?.complete(true)
        if (_linkState.value != LinkState.AUTHENTICATING) {
            scope.launch {
                BleWriteGuard.run { sendPasswordAndWait(password) }
                    .onFailure { reportWriteFailure("password", it) }
            }
        }
    }

    fun cancelPasswordPrompt() {
        _passwordPrompt.value = null
        listener.onPasswordPrompt(this, null)
        passwordWaiter?.complete(false)
        disconnect(userInitiated = true)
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
            listener.onSessionChanged(this@BleBoardSession)
            writeSerializer.serialized {
                BleWriteGuard.run { controlWrites.setGear(target, current) }
                    .onFailure { reportWriteFailure("gear", it) }
            }
        }
    }

    fun setPowerIntensity(level: Int) {
        pendingPower = level
        pendingPowerUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(powerIntensity = level) }
        listener.onSessionChanged(this@BleBoardSession)
        sendBinary(Commands.powerIntensity(level), "power $level")
    }

    fun setMaxSpeed(level: Int) {
        pendingMaxSpeed = level
        pendingMaxSpeedUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(maxSpeed = level) }
        listener.onSessionChanged(this@BleBoardSession)
        sendBinary(Commands.maxSpeed(level), "max speed $level")
    }

    fun setSteering(level: Int) {
        pendingSteering = level
        pendingSteeringUntil = System.currentTimeMillis() + CONTROL_HOLD_MS
        _telemetry.update { it.copy(steeringSensitivity = level) }
        listener.onSessionChanged(this@BleBoardSession)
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

    suspend fun slowDownAndWait(): Boolean {
        val current = _telemetry.value.gear ?: currentGear
        val until = System.currentTimeMillis() + PRESET_HOLD_MS
        pendingGear = SlowDown.gear
        pendingGearUntil = until
        pendingMaxSpeed = SlowDown.MAX_SPEED
        pendingMaxSpeedUntil = until
        pendingPower = SlowDown.POWER
        pendingPowerUntil = until
        pendingSteering = SlowDown.STEERING
        pendingSteeringUntil = until
        currentGear = SlowDown.gear
        _telemetry.update {
            it.copy(
                gear = SlowDown.gear,
                maxSpeed = SlowDown.MAX_SPEED,
                powerIntensity = SlowDown.POWER,
                steeringSensitivity = SlowDown.STEERING,
            )
        }
        listener.onSessionChanged(this@BleBoardSession)
        return writeSerializer.serialized {
            BleWriteGuard.run { controlWrites.applyHeldTargets("slow down", SlowDown.frames(current)) }
                .onFailure { reportWriteFailure("slow down", it) }
                .isSuccess
        }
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
            listener.onSessionChanged(this@BleBoardSession)
            writeSerializer.serialized {
                BleWriteGuard.run { controlWrites.applyHeldTargets(label, frames(current)) }
                    .onFailure { reportWriteFailure(label, it) }
            }
        }
    }

    fun setUnits(mph: Boolean) {
        scope.launch {
            writeSerializer.serialized {
                BleWriteGuard.run { controlWrites.setUnits(mph) }
                    .onSuccess {
                        prefs.displayMph = mph
                        _telemetry.update { it.copy(unitsMph = mph) }
                    }
                    .onFailure { reportWriteFailure("units", it) }
            }
        }
    }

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

    fun clearDiag() {
        _diag.value = emptyList()
    }

    fun exportLogText(nickname: String? = null): String = DiagExport.format(
        lines = _diag.value,
        deviceName = nickname ?: _connectedName.value ?: prefs.lastName,
        mac = mac,
        model = _telemetry.value.model,
        writeInfo = queue.writeInfo(),
        authSummary = _authSummary.value,
        linkState = _linkState.value.name,
    )

    @SuppressLint("MissingPermission")
    private suspend fun connectInternal(fromReconnect: Boolean) {
        connectMutex.withLock {
            if (adapter?.isEnabled != true) {
                _status.value = "Bluetooth is off"
                listener.onSessionChanged(this@BleBoardSession)
                return
            }
            val device = adapter?.getRemoteDevice(mac) ?: run {
                _status.value = "Bluetooth unavailable"
                listener.onSessionChanged(this@BleBoardSession)
                return
            }
            closeGatt()
            userDisconnect = false
            wrongPasswordCount = 0
            receivedAnyNotify = false
            mutualAuth.reset()
            _telemetry.value = BoardTelemetry()
            if (fromReconnect) reconnectAttempts += 1
            _linkState.value = if (fromReconnect) LinkState.RECONNECTING else LinkState.CONNECTING
            _status.value = "Connecting"
            listener.onSessionChanged(this@BleBoardSession)
            connectionReady = CompletableDeferred()
            servicesReady = CompletableDeferred()
            logInfo("connectGatt mac=$mac fromReconnect=$fromReconnect attempt=$reconnectAttempts")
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
            listener.onSessionChanged(this@BleBoardSession)
            enableNotifications()
            delay(200)

            drainIncomingText()
            if (!prefs.skipMutualAuth) {
                _status.value = "Mutual authentication"
                logInfo("Auth step: mutual authentication")
                runMutualAuth()
            } else {
                _authSummary.value = "Skipped"
                logInfo("Mutual authentication skipped")
            }

            _status.value = "Checking password"
            logInfo("Auth step: board password")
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
            listener.onSessionChanged(this@BleBoardSession)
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
        val prompt = PasswordPrompt(mac, reason, HoverUuids.DEFAULT_PASSWORD)
        _passwordPrompt.value = prompt
        listener.onPasswordPrompt(this, prompt)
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
            writeSerializer.serialized {
                BleWriteGuard.run { writeText(command) }
                    .onFailure { reportWriteFailure(command, it) }
            }
        }
    }

    private fun sendBinary(bytes: ByteArray, label: String) {
        scope.launch {
            writeSerializer.serialized {
                BleWriteGuard.run { writeBytes(bytes, label) }
                    .onFailure { reportWriteFailure(label, it) }
            }
        }
    }

    private fun reportWriteFailure(label: String, error: Throwable) {
        val message = error.message ?: "Write failed"
        logInfo("TX failed ($label): $message")
        if (_linkState.value == LinkState.CONNECTED) {
            _status.value = "Write failed"
            listener.onSessionChanged(this@BleBoardSession)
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
        val messages = runCatching { TelemetryParser.parseNotification(value) }.getOrElse { error ->
            logInfo("Telemetry decode error: ${error.message}")
            emptyList()
        }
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
        listener.onSessionChanged(this@BleBoardSession)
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
                delay(LinkWatchdog.POLL_INTERVAL_MS)
                if (LinkWatchdog.shouldDrop(receivedAnyNotify, lastRxAt, System.currentTimeMillis())) {
                    logInfo(LinkWatchdog.dropReason())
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
        if (userDisconnect) {
            _linkState.value = LinkState.DISCONNECTED
            _status.value = "Disconnected"
            listener.onSessionChanged(this@BleBoardSession)
            return
        }
        _status.value = reason
        _linkState.value = LinkState.DISCONNECTED
        listener.onSessionChanged(this@BleBoardSession)
        listener.onSessionDropped(this, reason)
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
        val redacted = DebugRedaction.redact(payload)
        val line = DiagLine(System.currentTimeMillis(), direction, redacted)
        _diag.update { (it + line).takeLast(DIAG_LIMIT) }
        AppEventLog.add("ble:$mac", "$direction $redacted", line.timestampMs)
        listener.onSessionChanged(this@BleBoardSession)
    }

    fun debugSnapshotLines(nowMs: Long = System.currentTimeMillis()): List<String> {
        val telemetry = _telemetry.value
        val age = if (lastRxAt == 0L) "-" else "${nowMs - lastRxAt}ms"
        return listOf(
            "session mac=$mac name=${_connectedName.value ?: "-"} link=${_linkState.value} status=${_status.value}",
            "  reconnectAttempts=$reconnectAttempts reconnectJobActive=${_linkState.value == LinkState.RECONNECTING}",
            "  gattStatus=${lastGattStatus ?: "-"} gattState=${lastGattState ?: "-"} mtu=${negotiatedMtu ?: "-"}",
            "  write=${writeChar?.uuid ?: "-"} notify=${notifyChar?.uuid ?: "-"} writeInfo=${queue.writeInfo()} queueDepth=${queue.queueDepth()}",
            "  discovered=${if (discoveredUuids.isEmpty()) "-" else discoveredUuids.joinToString()}",
            "  auth=${_authSummary.value} lastTelemetryAge=$age battery=${telemetry.batteryPercent ?: "-"} " +
                "speed=${telemetry.speedRaw ?: "-"} gear=${telemetry.gear ?: "-"} model=${telemetry.model ?: "-"}",
        )
    }

    fun diagLines(): List<DiagLine> = _diag.value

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
        const val DIAG_LIMIT = 2_000
        private const val CONTROL_HOLD_MS = 2_500L
        private const val PRESET_HOLD_MS = 5_000L
    }
}
