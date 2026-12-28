package com.musiccli.android.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerViewTest {
    @Test
    fun cyclesInDesktopOrder() {
        assertEquals(PlayerView.SideLyrics, PlayerView.CoverLyrics.next())
        assertEquals(PlayerView.CoverOnly, PlayerView.SideLyrics.next())
        assertEquals(PlayerView.Split, PlayerView.CoverOnly.next())
        assertEquals(PlayerView.CoverLyrics, PlayerView.Split.next())
    }

    @Test
    fun labelsMatchDesktop() {
        assertEquals("обложка+караоке", PlayerView.CoverLyrics.label)
        assertEquals("обложка|текст", PlayerView.SideLyrics.label)
        assertEquals("обложка", PlayerView.CoverOnly.label)
        assertEquals("split", PlayerView.Split.label)
    }

    @Test
    fun timeFormatting() {
        assertEquals("0:00", formatPlayerTime(-5))
        assertEquals("0:00", formatPlayerTime(0))
        assertEquals("0:12", formatPlayerTime(12_000))
        assertEquals("3:20", formatPlayerTime(200_000))
        assertEquals("62:05", formatPlayerTime(3_725_000))
    }
}
