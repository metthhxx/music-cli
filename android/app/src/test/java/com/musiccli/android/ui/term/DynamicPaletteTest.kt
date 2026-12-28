package com.musiccli.android.ui.term

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicPaletteTest {
    private fun TermPalette.allColors(): List<Color> = listOf(
        bg, bgSelected, sep, text, muted, dim, far, key, keyDim, cyan, yellow, green,
        lightRed, lightBlue, border, badge, ytmAccent, scAccent, scGuest, vkBlue,
        progressFill, progressKnob, progressRest, timeText, artist, transport, auxDim,
        karaokeSung, karaokeAhead, karaokeNear, karaokeFar, towerPeak, settingsBorder,
        shelfBg, dialogBorder, settingsHover, helpBorder, rowRight, rowRightSelected,
        radioRight, playerMode, sidePrev, vkDim, ytmBadgeBg, ymNoLogin, scDur,
        surface, surfaceHover, primaryBtn, onPrimary, onAccent, chipBg, divider, borderStrong,
    )

    @Test
    fun terminalPaletteMatchesOpenCodeTokens() {
        assertEquals(Color(0xFF0C0C0C), TerminalPalette.bg)
        assertEquals(Color(0xFF161616), TerminalPalette.surface)
        assertEquals(Color(0xFF1A1A1A), TerminalPalette.bgSelected)
        assertEquals(Color(0xFF2E2E2E), TerminalPalette.sep)
        assertEquals(Color(0xFFFAFAFA), TerminalPalette.text)
        assertEquals(Color(0xFFAEAEAE), TerminalPalette.muted)
        assertEquals(Color(0xFF8F8F8F), TerminalPalette.dim)
        assertEquals(Color(0xFF6A6A6A), TerminalPalette.far)
        assertEquals(Color(0xFF6B8FFF), TerminalPalette.cyan)
        assertEquals(Color(0xFFFF9F0A), TerminalPalette.yellow)
        assertEquals(Color(0xFF30D158), TerminalPalette.green)
        assertEquals(Color(0xFFFF453A), TerminalPalette.lightRed)
        assertEquals(Color(0xFF2E2E2E), TerminalPalette.border)
        assertEquals(Color(0xFFFAFAFA), TerminalPalette.progressFill)
        assertEquals(Color(0xFF6B8FFF), TerminalPalette.progressKnob)
        assertEquals(Color(0xFF2E2E2E), TerminalPalette.progressRest)
        assertEquals(Color(0xFF161616), TerminalPalette.shelfBg)
        assertEquals(Color(0xFF007AFF), TerminalPalette.primaryBtn)
        assertEquals(Color(0xFFFFFFFF), TerminalPalette.onPrimary)
        assertEquals(Color(0xFF4B4B4B), TerminalPalette.borderStrong)
        assertEquals(Color(0xFFFF7D8B), TerminalPalette.ytmAccent)
        assertEquals(Color(0xFFFF8232), TerminalPalette.scAccent)
        assertEquals(Color(0xFFFFA05A), TerminalPalette.scGuest)
        assertEquals(Color(0xFF4A9EFF), TerminalPalette.vkBlue)
        assertTrue(TerminalPalette.allColors().all { it.alpha > 0f })
    }

    @Test
    fun dynamicPaletteMapsSchemeAndKeepsBrands() {
        val scheme = darkColorScheme(
            primary = Color(0xFFAABBCC),
            secondary = Color(0xFF11CC88),
            tertiary = Color(0xFFDDAA55),
            error = Color(0xFFEE6655),
            background = Color(0xFF101418),
            onBackground = Color(0xFFE6E8EE),
            onSurfaceVariant = Color(0xFFA0A6B4),
        )
        val palette = dynamicTermPalette(scheme)
        assertEquals(scheme.background, palette.bg)
        assertEquals(scheme.onBackground, palette.text)
        assertEquals(scheme.onSurfaceVariant, palette.muted)
        assertEquals(scheme.primary, palette.cyan)
        assertEquals(scheme.primary, palette.lightBlue)
        assertEquals(scheme.primary, palette.progressKnob)
        assertEquals(scheme.tertiary, palette.yellow)
        assertEquals(scheme.secondary, palette.green)
        assertEquals(scheme.error, palette.lightRed)
        assertEquals(scheme.onBackground, palette.progressFill)
        assertEquals(scheme.onBackground, palette.karaokeSung)
        assertEquals(scheme.onBackground, palette.towerPeak)
        assertEquals(scheme.onSurfaceVariant, palette.karaokeAhead)
        assertEquals(TerminalPalette.ytmAccent, palette.ytmAccent)
        assertEquals(TerminalPalette.scAccent, palette.scAccent)
        assertEquals(TerminalPalette.scGuest, palette.scGuest)
        assertEquals(TerminalPalette.vkBlue, palette.vkBlue)
        assertEquals(scheme.primary, palette.primaryBtn)
        assertEquals(scheme.onPrimary, palette.onPrimary)
        assertEquals(scheme.primary.copy(alpha = 0.18f), palette.chipBg)
        assertEquals(scheme.onBackground.copy(alpha = 0.10f), palette.divider)
        assertTrue(palette.allColors().all { it.alpha > 0f })
    }

    @Test
    fun applyPaletteUpdatesTermAndRestores() {
        val original = Term.cyan
        try {
            val custom = TerminalPalette.copy(cyan = Color(0xFF123456))
            Term.applyPalette(custom)
            assertEquals(Color(0xFF123456), Term.cyan)
        } finally {
            Term.applyPalette(TerminalPalette)
        }
        assertEquals(original, Term.cyan)
    }
}
