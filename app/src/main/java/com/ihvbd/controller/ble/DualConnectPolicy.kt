package com.ihvbd.controller.ble

object DualConnectPolicy {
    const val MAX_SESSIONS = 2
    const val CONNECT_GAP_MS = 400L

    fun isActive(state: LinkState?): Boolean = when (state) {
        LinkState.CONNECTING,
        LinkState.AUTHENTICATING,
        LinkState.RECONNECTING,
        LinkState.CONNECTED,
        -> true
        else -> false
    }

    fun isBusyHandshake(state: LinkState?): Boolean = when (state) {
        LinkState.CONNECTING,
        LinkState.AUTHENTICATING,
        LinkState.RECONNECTING,
        -> true
        else -> false
    }

    fun activeCount(states: Collection<LinkState>): Int = states.count(::isActive)

    fun canStartConnect(existing: LinkState?): Boolean = !isActive(existing)

    fun shouldIgnoreDuplicateConnect(existing: LinkState?): Boolean = isActive(existing)

    fun shouldCancelReconnectJob(fromAutoReconnect: Boolean): Boolean = !fromAutoReconnect

    fun countsTowardLimit(state: LinkState?): Boolean = isActive(state)
}
