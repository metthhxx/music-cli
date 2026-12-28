package com.musiccli.android.ui.term

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Corner radii from docs/opencode-style.md: chips 3dp, buttons/inputs 5dp, dialogs 8dp. */
object TermRadius {
    val sm = 3.dp
    val md = 5.dp
    val lg = 8.dp
}

/** Full terminal palette; every UI color comes from here. */
data class TermPalette(
    val bg: Color,
    val bgSelected: Color,
    val sep: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val far: Color,
    val key: Color,
    val keyDim: Color,
    val cyan: Color,
    val yellow: Color,
    val green: Color,
    val lightRed: Color,
    val lightBlue: Color,
    val border: Color,
    val badge: Color,
    val ytmAccent: Color,
    val scAccent: Color,
    val scGuest: Color,
    val vkBlue: Color,
    val progressFill: Color,
    val progressKnob: Color,
    val progressRest: Color,
    val timeText: Color,
    val artist: Color,
    val transport: Color,
    val auxDim: Color,
    val karaokeSung: Color,
    val karaokeAhead: Color,
    val karaokeNear: Color,
    val karaokeFar: Color,
    val towerPeak: Color,
    val settingsBorder: Color,
    val shelfBg: Color,
    val dialogBorder: Color,
    val settingsHover: Color,
    val helpBorder: Color,
    val rowRight: Color,
    val rowRightSelected: Color,
    val radioRight: Color,
    val playerMode: Color,
    val sidePrev: Color,
    val vkDim: Color,
    val ytmBadgeBg: Color,
    val ymNoLogin: Color,
    val scDur: Color,
    val surface: Color,
    val surfaceHover: Color,
    val primaryBtn: Color,
    val onPrimary: Color,
    val onAccent: Color,
    val chipBg: Color,
    val divider: Color,
    val borderStrong: Color,
)

/** Dark palette from docs/opencode-style.md (opencode.ai). */
val TerminalPalette = TermPalette(
    bg = Color(0xFF0C0C0C),
    bgSelected = Color(0xFF1A1A1A),
    sep = Color(0xFF2E2E2E),
    text = Color(0xFFFAFAFA),
    muted = Color(0xFFAEAEAE),
    dim = Color(0xFF8F8F8F),
    far = Color(0xFF6A6A6A),
    key = Color(0xFFFAFAFA),
    keyDim = Color(0xFF6A6A6A),
    cyan = Color(0xFF6B8FFF),
    yellow = Color(0xFFFF9F0A),
    green = Color(0xFF30D158),
    lightRed = Color(0xFFFF453A),
    lightBlue = Color(0xFF6B8FFF),
    border = Color(0xFF2E2E2E),
    badge = Color(0xFF8F8F8F),
    ytmAccent = Color(0xFFFF7D8B),
    scAccent = Color(0xFFFF8232),
    scGuest = Color(0xFFFFA05A),
    vkBlue = Color(0xFF4A9EFF),
    progressFill = Color(0xFFFAFAFA),
    progressKnob = Color(0xFF6B8FFF),
    progressRest = Color(0xFF2E2E2E),
    timeText = Color(0xFF8F8F8F),
    artist = Color(0xFFAEAEAE),
    transport = Color(0xFFFAFAFA),
    auxDim = Color(0xFF6A6A6A),
    karaokeSung = Color(0xFFFAFAFA),
    karaokeAhead = Color(0xFFAEAEAE),
    karaokeNear = Color(0xFF8F8F8F),
    karaokeFar = Color(0xFF6A6A6A),
    towerPeak = Color(0xFFFAFAFA),
    settingsBorder = Color(0xFF2E2E2E),
    shelfBg = Color(0xFF161616),
    dialogBorder = Color(0xFF2E2E2E),
    settingsHover = Color(0xFF1A1A1A),
    helpBorder = Color(0xFF2E2E2E),
    rowRight = Color(0xFF6A6A6A),
    rowRightSelected = Color(0xFF8F8F8F),
    radioRight = Color(0xFF8F8F8F),
    playerMode = Color(0xFFAEAEAE),
    sidePrev = Color(0xFF6A6A6A),
    vkDim = Color(0xFF6A6A6A),
    ytmBadgeBg = Color(0xFF412232),
    ymNoLogin = Color(0xFFFF9F0A),
    scDur = Color(0xFF8F8F8F),
    surface = Color(0xFF161616),
    surfaceHover = Color(0xFF242424),
    primaryBtn = Color(0xFF007AFF),
    onPrimary = Color(0xFFFFFFFF),
    onAccent = Color(0xFF0C0C0C),
    chipBg = Color(0x2E6B8FFF),
    divider = Color(0x1AFFFFFF),
    borderStrong = Color(0xFF4B4B4B),
)

/** Maps a Material 3 dynamic color scheme into the terminal palette. */
fun dynamicTermPalette(scheme: ColorScheme): TermPalette {
    val bg = scheme.background
    val text = scheme.onBackground
    val muted = scheme.onSurfaceVariant
    val primary = scheme.primary
    val border = lerp(muted, bg, 0.28f)
    val dim = lerp(muted, bg, 0.32f)
    val far = lerp(muted, bg, 0.62f)
    return TermPalette(
        bg = bg,
        bgSelected = scheme.surfaceContainerHigh,
        sep = lerp(muted, bg, 0.55f),
        text = text,
        muted = muted,
        dim = dim,
        far = far,
        key = lerp(text, bg, 0.06f),
        keyDim = lerp(muted, bg, 0.45f),
        cyan = primary,
        yellow = scheme.tertiary,
        green = scheme.secondary,
        lightRed = scheme.error,
        lightBlue = primary,
        border = border,
        badge = lerp(muted, bg, 0.38f),
        ytmAccent = TerminalPalette.ytmAccent,
        scAccent = TerminalPalette.scAccent,
        scGuest = TerminalPalette.scGuest,
        vkBlue = TerminalPalette.vkBlue,
        progressFill = scheme.onBackground,
        progressKnob = primary,
        progressRest = lerp(bg, muted, 0.25f),
        timeText = lerp(muted, bg, 0.22f),
        artist = lerp(muted, bg, 0.16f),
        transport = lerp(text, bg, 0.10f),
        auxDim = lerp(muted, bg, 0.60f),
        karaokeSung = scheme.onBackground,
        karaokeAhead = muted,
        karaokeNear = dim,
        karaokeFar = far,
        towerPeak = scheme.onBackground,
        settingsBorder = border,
        shelfBg = lerp(bg, primary, 0.08f),
        dialogBorder = lerp(muted, bg, 0.42f),
        settingsHover = lerp(bg, primary, 0.14f),
        helpBorder = lerp(muted, bg, 0.38f),
        rowRight = lerp(muted, bg, 0.42f),
        rowRightSelected = lerp(muted, bg, 0.10f),
        radioRight = lerp(muted, bg, 0.12f),
        playerMode = lerp(muted, bg, 0.10f),
        sidePrev = lerp(muted, bg, 0.45f),
        vkDim = lerp(muted, bg, 0.55f),
        ytmBadgeBg = lerp(bg, TerminalPalette.ytmAccent, 0.25f),
        ymNoLogin = lerp(scheme.tertiary, bg, 0.25f),
        scDur = lerp(muted, bg, 0.30f),
        surface = lerp(bg, text, 0.08f),
        surfaceHover = lerp(bg, text, 0.16f),
        primaryBtn = primary,
        onPrimary = scheme.onPrimary,
        onAccent = if (primary.luminance() > 0.45f) Color(0xFF0C0C0C) else scheme.onPrimary,
        chipBg = primary.copy(alpha = 0.18f),
        divider = text.copy(alpha = 0.10f),
        borderStrong = lerp(muted, bg, 0.08f),
    )
}

/** Snapshot-backed palette accessors; existing call sites keep working. */
object Term {
    private var current by mutableStateOf(TerminalPalette)

    fun applyPalette(p: TermPalette) { current = p }

    val bg: Color get() = current.bg
    val bgSelected: Color get() = current.bgSelected
    val sep: Color get() = current.sep
    val text: Color get() = current.text
    val muted: Color get() = current.muted
    val dim: Color get() = current.dim
    val far: Color get() = current.far
    val key: Color get() = current.key
    val keyDim: Color get() = current.keyDim
    val cyan: Color get() = current.cyan
    val yellow: Color get() = current.yellow
    val green: Color get() = current.green
    val lightRed: Color get() = current.lightRed
    val lightBlue: Color get() = current.lightBlue
    val border: Color get() = current.border
    val badge: Color get() = current.badge
    val ytmAccent: Color get() = current.ytmAccent
    val scAccent: Color get() = current.scAccent
    val scGuest: Color get() = current.scGuest
    val vkBlue: Color get() = current.vkBlue
    val progressFill: Color get() = current.progressFill
    val progressKnob: Color get() = current.progressKnob
    val progressRest: Color get() = current.progressRest
    val timeText: Color get() = current.timeText
    val artist: Color get() = current.artist
    val transport: Color get() = current.transport
    val auxDim: Color get() = current.auxDim
    val karaokeSung: Color get() = current.karaokeSung
    val karaokeAhead: Color get() = current.karaokeAhead
    val karaokeNear: Color get() = current.karaokeNear
    val karaokeFar: Color get() = current.karaokeFar
    val towerPeak: Color get() = current.towerPeak
    val settingsBorder: Color get() = current.settingsBorder
    val shelfBg: Color get() = current.shelfBg
    val dialogBorder: Color get() = current.dialogBorder
    val settingsHover: Color get() = current.settingsHover
    val helpBorder: Color get() = current.helpBorder
    val rowRight: Color get() = current.rowRight
    val rowRightSelected: Color get() = current.rowRightSelected
    val radioRight: Color get() = current.radioRight
    val playerMode: Color get() = current.playerMode
    val sidePrev: Color get() = current.sidePrev
    val vkDim: Color get() = current.vkDim
    val ytmBadgeBg: Color get() = current.ytmBadgeBg
    val ymNoLogin: Color get() = current.ymNoLogin
    val scDur: Color get() = current.scDur
    val surface: Color get() = current.surface
    val surfaceHover: Color get() = current.surfaceHover
    val primaryBtn: Color get() = current.primaryBtn
    val onPrimary: Color get() = current.onPrimary
    val onAccent: Color get() = current.onAccent
    val chipBg: Color get() = current.chipBg
    val divider: Color get() = current.divider
    val borderStrong: Color get() = current.borderStrong
}
