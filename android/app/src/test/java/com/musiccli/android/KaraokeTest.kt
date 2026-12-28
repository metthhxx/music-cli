package com.musiccli.android

import com.musiccli.android.lyrics.WordState
import com.musiccli.android.lyrics.activeWordIndex
import com.musiccli.android.lyrics.lineProgress
import com.musiccli.android.lyrics.textCells
import com.musiccli.android.lyrics.wordParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeTest {
    @Test fun textCellsCountsAsciiCyrillicAndCjk() {
        assertEquals(0, textCells(""))
        assertEquals(5, textCells("hello"))
        assertEquals(6, textCells("привет"))
        assertEquals(4, textCells("東京"))
        assertEquals(4, textCells("a東b"))
    }

    @Test fun lineProgressClampsAndUsesFallbacks() {
        assertEquals(0f, lineProgress(1_000, 10_000, 14_000, 200_000), 0.0001f)
        assertEquals(0.5f, lineProgress(3_000, 1_000, 5_000, 200_000), 0.0001f)
        assertEquals(0.9999f, lineProgress(5_000, 1_000, 5_000, 200_000), 0.0001f)
        // next start closer than 400ms is clamped to minimum effective duration.
        assertEquals(0.5f, lineProgress(1_200, 1_000, 1_100, null), 0.0001f)
        // long gap is clamped to 7500ms.
        assertEquals(0.5f, lineProgress(4_750, 1_000, 20_000, null), 0.0001f)
        // missing next start falls back to track duration.
        assertEquals(0.5f, lineProgress(3_000, 1_000, null, 5_000), 0.0001f)
        // missing both falls back to start + 3500.
        assertEquals(0.5f, lineProgress(2_750, 1_000, null, null), 0.0001f)
        // duration shorter than 400ms is raised to 400ms.
        assertEquals(0.5f, lineProgress(1_200, 1_000, null, 1_100), 0.0001f)
    }

    @Test fun activeWordIndexUsesCellWeights() {
        // weights: "ab"=3.2, "c"=2.2, total=5.4
        val words = listOf("ab", "c")
        assertEquals(0, activeWordIndex(words, 0f))
        assertEquals(0, activeWordIndex(words, 0.5f))
        assertEquals(1, activeWordIndex(words, 0.6f))
        assertEquals(1, activeWordIndex(words, 0.99f))
        // progress above 1 is clamped.
        assertEquals(1, activeWordIndex(words, 2f))
    }

    @Test fun activeWordIndexWeightsCjkByTwoCells() {
        val words = listOf("東", "abcdef")
        // "東" -> 2 + 1.2 = 3.2 ; "abcdef" -> 6 + 1.2 = 7.2 ; total = 10.4
        assertEquals(0, activeWordIndex(words, 0.30f))
        assertEquals(1, activeWordIndex(words, 0.32f))
    }

    @Test fun wordPartsMarksSungActiveAhead() {
        val parts = wordParts("  one   two three ", 0.4f)
        assertEquals(listOf("one", "two", "three"), parts.map { it.text })
        val states = parts.map { it.state }
        assertTrue(states.contains(WordState.Active))
        assertEquals(WordState.Sung, states.first())
        assertEquals(1, states.count { it == WordState.Active })
        assertEquals(WordState.Ahead, states.last())
        assertEquals(WordState.Sung, states[0])
    }

    @Test fun wordPartsHandlesEmptyAndWholeLine() {
        assertTrue(wordParts("", 0.5f).isEmpty())
        assertTrue(wordParts("   ", 0.5f).isEmpty())
        val single = wordParts("word", 0.99f)
        assertEquals(listOf(WordState.Active), single.map { it.state })
        val start = wordParts("a b", 0f)
        assertEquals(listOf(WordState.Active, WordState.Ahead), start.map { it.state })
    }
}
