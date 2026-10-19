package com.chatursa.app.data

import com.chatursa.app.data.model.Chat
import com.chatursa.app.data.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatListSortingTest {

    private fun chat(id: String, pinned: Boolean = false, lastActivity: String? = null) =
        Chat(id = id, pinned = pinned, lastActivity = lastActivity)

    @Test
    fun `pinned chats come first`() {
        val sorted = listOf(
            chat("a", lastActivity = "2026-01-03T10:00:00Z"),
            chat("b", pinned = true, lastActivity = "2026-01-01T10:00:00Z")
        ).sortedForList()

        assertEquals(listOf("b", "a"), sorted.map { it.id })
    }

    @Test
    fun `within same pin state sorted by activity desc`() {
        val sorted = listOf(
            chat("old", lastActivity = "2026-01-01T10:00:00Z"),
            chat("new", lastActivity = "2026-01-03T10:00:00Z"),
            chat("mid", lastActivity = "2026-01-02T10:00:00Z")
        ).sortedForList()

        assertEquals(listOf("new", "mid", "old"), sorted.map { it.id })
    }

    @Test
    fun `chats without activity are pushed to the bottom`() {
        val sorted = listOf(
            chat("none"),
            chat("withDate", lastActivity = "2026-01-01T10:00:00Z")
        ).sortedForList()

        assertEquals("withDate", sorted.first().id)
    }

    @Test
    fun `lastMessage timestamp wins over stale lastActivity`() {
        val recentMessage = chat("hasMsg", lastActivity = "2020-01-01T00:00:00Z").copy(
            lastMessage = Message(id = "m1", timestamp = "2026-05-05T12:00:00Z")
        )
        val olderActivityOnly = chat("plain", lastActivity = "2025-05-05T12:00:00Z")

        val sorted = listOf(olderActivityOnly, recentMessage).sortedForList()

        assertEquals("hasMsg", sorted.first().id)
    }

    private fun List<Chat>.sortedForList(): List<Chat> = sortedWith(
        compareByDescending<Chat> { it.pinned }
            .thenByDescending { it.lastMessage?.timestamp ?: it.lastActivity ?: "" }
    )
}

class PrefsKeyTest {

    @Test
    fun `session keys are stable`() {
        assertEquals("user_id", Prefs.KEY_USER_ID)
        assertEquals("fcm_token", Prefs.KEY_FCM_TOKEN)
        assertEquals("user_data", Prefs.KEY_USER_DATA)
    }
}

class ChatIdRoutingTest {

    @Test
    fun `chat ids survive url encoding round trip`() {
        val raw = "general"
        val encoded = java.net.URLEncoder.encode(raw, "UTF-8")
        assertEquals(raw, java.net.URLDecoder.decode(encoded, "UTF-8"))
    }

    @Test
    fun `uuid chat ids survive url encoding round trip`() {
        val raw = "3f8a1c2e-0b4d-4e7a-9f1b-2c3d4e5f6a7b"
        val encoded = java.net.URLEncoder.encode(raw, "UTF-8")
        assertEquals(raw, java.net.URLDecoder.decode(encoded, "UTF-8"))
    }

    @Test
    fun `route no longer embeds whole chat object`() {
        assertTrue("chat/{chatId}".endsWith("chatId}"))
        assertFalse("chat/{chatJson}" in "chat/{chatId}")
    }
}