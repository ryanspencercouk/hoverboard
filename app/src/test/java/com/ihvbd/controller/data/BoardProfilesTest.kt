package com.ihvbd.controller.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardProfilesTest {
    @Test
    fun upsertRenameForgetAndRoundTrip() {
        var boards = emptyList<BoardProfile>()
        boards = BoardProfiles.upsert(boards, "aa:bb:cc:dd:ee:01", "ihvbd01")
        boards = BoardProfiles.upsert(boards, "AA:BB:CC:DD:EE:02", "ihvbd01")
        assertEquals(2, boards.size)
        assertEquals("AA:BB:CC:DD:EE:01", boards[0].mac)

        boards = BoardProfiles.rename(boards, "aa:bb:cc:dd:ee:01", "Jack's Board")
        boards = BoardProfiles.rename(boards, "AA:BB:CC:DD:EE:02", "Charlie's Board")
        assertEquals("Jack's Board", boards.first { it.mac.endsWith("01") }.displayName)
        assertEquals("Charlie's Board", boards.first { it.mac.endsWith("02") }.displayName)

        val encoded = BoardProfiles.encode(boards)
        val decoded = BoardProfiles.decode(encoded)
        assertEquals(boards, decoded)

        boards = BoardProfiles.forget(boards, "aa:bb:cc:dd:ee:01")
        assertEquals(1, boards.size)
        assertEquals("Charlie's Board", boards.single().nickname)
        assertTrue(BoardProfiles.decode(null).isEmpty())
    }

    @Test
    fun upsertKeepsExistingNickname() {
        var boards = BoardProfiles.upsert(emptyList(), "11:22:33:44:55:66", "ihvbd01", "Jack's Board")
        boards = BoardProfiles.upsert(boards, "11:22:33:44:55:66", "ihvbd01-renamed")
        assertEquals("Jack's Board", boards.single().nickname)
        assertEquals("ihvbd01-renamed", boards.single().advertisedName)
    }
}
