package com.chatursa.app.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MentionsTest {

    @Test
    fun `plain at sign is not a mention`() {
        assertFalse(Mentions.hasMention("почта user@example.com"))
    }

    @Test
    fun `mention is detected`() {
        assertTrue(Mentions.hasMention("привет @amidd4567 как дела"))
    }

    @Test
    fun `username is extracted`() {
        assertEquals(listOf("amidd4567"), Mentions.mentionedUsernames("@amidd4567 привет"))
    }

    @Test
    fun `multiple mentions are extracted`() {
        assertEquals(
            listOf("alice", "bob"),
            Mentions.mentionedUsernames("@alice и @bob")
        )
    }

    @Test
    fun `mention before punctuation works`() {
        assertEquals(listOf("carol"), Mentions.mentionedUsernames("@carol, спасибо"))
    }

    @Test
    fun `double at is not a mention`() {
        assertFalse(Mentions.hasMention("@@alice"))
    }

    @Test
    fun `ranges cover the whole mention`() {
        val ranges = Mentions.findRanges("hi @bob !")
        assertEquals(1, ranges.size)
        assertEquals("@bob", "hi @bob !".substring(ranges[0].first))
    }

    @Test
    fun `text without mentions has no ranges`() {
        assertTrue(Mentions.findRanges("просто текст").isEmpty())
    }
}

class IsoTimestampTest {

    @Test
    fun `utc iso with millis parses`() {
        val ms = parseIsoMillis("2026-10-16T13:12:59.123Z")
        assertTrue(ms > 0)
    }

    @Test
    fun `utc iso without millis parses`() {
        assertTrue(parseIsoMillis("2026-10-16T13:12:59Z") > 0)
    }

    @Test
    fun `garbage does not throw`() {
        assertEquals(0L, parseIsoMillis("не дата"))
    }

    @Test
    fun `empty string does not throw`() {
        assertEquals(0L, parseIsoMillis(""))
    }
}

class SelfDestructOptionsTest {

    @Test
    fun `zero means disabled and is first`() {
        assertEquals(0, SelfDestructOptions.first().seconds)
    }

    @Test
    fun `options are ordered by duration`() {
        val durations = SelfDestructOptions.map { it.seconds }
        assertEquals(durations.sorted(), durations)
    }

    @Test
    fun `parity with web presets`() {
        assertEquals(
            listOf(0, 5, 30, 60, 300, 3600, 86400),
            SelfDestructOptions.map { it.seconds }
        )
    }
}