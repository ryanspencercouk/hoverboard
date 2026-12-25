package com.ihvbd.controller.data

data class BoardProfile(
    val mac: String,
    val nickname: String,
    val advertisedName: String,
) {
    val displayName: String
        get() = nickname.ifBlank { advertisedName.ifBlank { mac } }
}

object BoardProfiles {
    fun encode(profiles: List<BoardProfile>): String =
        profiles.joinToString("\n") { profile ->
            listOf(
                profile.mac.uppercase(),
                sanitize(profile.nickname),
                sanitize(profile.advertisedName),
            ).joinToString("\t")
        }

    fun decode(raw: String?): List<BoardProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3 || parts[0].isBlank()) return@mapNotNull null
            BoardProfile(
                mac = parts[0].uppercase(),
                nickname = parts[1],
                advertisedName = parts[2],
            )
        }.toList()
    }

    fun upsert(
        current: List<BoardProfile>,
        mac: String,
        advertisedName: String,
        nickname: String? = null,
    ): List<BoardProfile> {
        val key = mac.uppercase()
        val existing = current.firstOrNull { it.mac == key }
        val next = BoardProfile(
            mac = key,
            nickname = nickname ?: existing?.nickname ?: advertisedName,
            advertisedName = advertisedName.ifBlank { existing?.advertisedName.orEmpty() },
        )
        return current.filterNot { it.mac == key } + next
    }

    fun rename(current: List<BoardProfile>, mac: String, nickname: String): List<BoardProfile> {
        val key = mac.uppercase()
        return current.map { profile ->
            if (profile.mac == key) profile.copy(nickname = nickname.trim()) else profile
        }
    }

    fun forget(current: List<BoardProfile>, mac: String): List<BoardProfile> =
        current.filterNot { it.mac == mac.uppercase() }

    private fun sanitize(value: String): String = value.replace('\t', ' ').replace('\n', ' ').trim()
}
