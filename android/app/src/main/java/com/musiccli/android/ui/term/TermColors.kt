package com.musiccli.android.ui.term

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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
)

/** Terminal palette from docs/ui-redesign-plan.md and docs/cli-render-spec.md. */
val TerminalPalette = TermPalette(
    bg = Color(0xFF0B0F14),
    bgSelected = Color(0xFF1C222E),
    sep = Color(0xFF2A2E38),
    text = Color(0xFFBEC6D4),
    muted = Color(0xFF96A1B5),
    dim = Color(0xFF6E7686),
    far = Color(0xFF444A58),
    key = Color(0xFFBEC6D4),
    keyDim = Color(0xFF646C7A),
    cyan = Color(0xFF5CE1E6),
    yellow = Color(0xFFFFD75F),
    green = Color(0xFF58F5A6),
    lightRed = Color(0xFFFF7D7D),
    lightBlue = Color(0xFF7AA8FF),
    border = Color(0xFF7387A0),
    badge = Color(0xFF6E829B),
    ytmAccent = Color(0xFFFF7D8B),
    scAccent = Color(0xFFFF8232),
    scGuest = Color(0xFFFFA05A),
    vkBlue = Color(0xFF4A9EFF),
    progressFill = Color.White,
    progressKnob = Color(0xFF5CE1E6),
    progressRest = Color(0xFF373E4C),
    timeText = Color(0xFF7D8798),
    artist = Color(0xFF8791A5),
    transport = Color(0xFFB9C3D2),
    auxDim = Color(0xFF555C6C),
    karaokeSung = Color(0xFFD7DEEC),
    karaokeAhead = Color(0xFF919BAF),
    karaokeNear = Color(0xFF6E7686),
    karaokeFar = Color(0xFF444A58),
    towerPeak = Color(0xFFEBF2FF),
    settingsBorder = Color(0xFF7387A0),
    shelfBg = Color(0xFF1F2533),
    dialogBorder = Color(0xFF536A7F),
    settingsHover = Color(0xFF273141),
    helpBorder = Color(0xFF6E7684),
    rowRight = Color(0xFF5A6272),
    rowRightSelected = Color(0xFF7D8CA5),
    radioRight = Color(0xFF8291AA),
    playerMode = Color(0xFF8791A3),
    sidePrev = Color(0xFF697282),
    vkDim = Color(0xFF5A606E),
    ytmBadgeBg = Color(0xFF412232),
    ymNoLogin = Color(0xFFB48C5A),
    scDur = Color(0xFF788294),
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
}
