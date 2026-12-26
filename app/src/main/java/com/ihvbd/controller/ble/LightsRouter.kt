package com.ihvbd.controller.ble

object LightsRouter {
    const val BOTH = "BOTH"

    fun targets(connectedMacs: List<String>, selection: String?): List<String> {
        val live = connectedMacs.map { it.uppercase() }.distinct()
        if (live.isEmpty()) return emptyList()
        if (live.size == 1) return live
        val selected = selection?.uppercase()
        if (selected.isNullOrBlank() || selected == BOTH) return live
        return live.filter { it == selected }.ifEmpty { live }
    }
}
