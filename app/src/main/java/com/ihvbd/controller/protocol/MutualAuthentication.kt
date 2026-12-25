package com.ihvbd.controller.protocol

import kotlin.random.Random

/**
 * Port of `BleMutualAuthentication`. The stock app does not gate later steps on
 * the result, but the handshake still has to speak the same challenge-response
 * if a board requires it.
 */
class MutualAuthentication(
    private val randomByte: () -> Int = { Random.nextInt() and 0xFF },
) {
    var needAuth: Boolean = true
        private set
    var trusted: Boolean = false
        private set
    var credible: Boolean = false
        private set
    var needRequest: Boolean = true
        private set
    var sendHash: String? = null
        private set
    var sendCode: String? = null
        private set
    var expectedBoardHash: String? = null
        private set

    val isComplete: Boolean
        get() = trusted && credible

    fun reset() {
        trusted = false
        credible = false
        sendHash = null
        sendCode = null
        expectedBoardHash = null
        needAuth = true
        needRequest = true
    }

    fun startCommand(): String = "+VER?"

    /**
     * Feed one ASCII notification. Returns commands that should be written, in order.
     */
    fun onNotification(raw: String): List<String> {
        if (!needAuth || isComplete) return emptyList()
        val text = raw.trim().uppercase()
        val outgoing = mutableListOf<String>()

        if (!trusted && text.length >= 6 && text.startsWith("+PM")) {
            when {
                text.length == 16 && text[3] == '>' -> {
                    needRequest = false
                    val hash = BleEncryption.encryptionStringOfValue(text.substring(4))
                    sendHash = hash
                    outgoing += "+PM<$hash"
                }
                text == "+PM=OK" || text == "+PM>OK" -> {
                    trusted = true
                    val code = buildString {
                        repeat(6) { append(randomByte() and 0xFF) }
                    }
                    sendCode = code
                    outgoing += "+PA<$code"
                    expectedBoardHash = BleEncryption.hashChallengePayload(code).uppercase()
                }
                text == "+PM=NK" -> {
                    trusted = false
                }
            }
        } else if (!credible && text.length == 12 && text.startsWith("+PA>")) {
            credible = expectedBoardHash == text.substring(4)
        } else if (text.length > 8 && text.startsWith("+VER=")) {
            if (needRequest) outgoing += "+PM?"
        }
        return outgoing
    }
}
