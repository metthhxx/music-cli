package com.musiccli.android.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.musiccli.android.AccountsState
import com.musiccli.android.MainViewModel
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.art.ArtRenderer
import com.musiccli.android.art.CoverMode as ArtCoverMode
import com.musiccli.android.art.CoverTexture
import com.musiccli.android.art.GlyphPalette
import com.musiccli.android.art.VisualizerMode
import com.musiccli.android.lyrics.Lyrics
import com.musiccli.android.lyrics.WordState
import com.musiccli.android.lyrics.lineProgress
import com.musiccli.android.lyrics.wordParts
import com.musiccli.android.playback.AudioSpectrum
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.playback.PlayingTrack
import com.musiccli.android.playback.PlayerController
import com.musiccli.android.ui.player.PlayerView
import com.musiccli.android.ui.player.formatPlayerTime
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermBadge
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermCard
import com.musiccli.android.ui.term.TermChipButton
import com.musiccli.android.ui.term.TermRadius
import com.musiccli.android.ui.term.TermSeekBar
import com.musiccli.android.ui.term.rememberCoverTexture
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun MiniPlayer(state: PlaybackState, player: PlayerController, openPlayer: () -> Unit) {
    val track = state.current
    val trackLine = if (track != null) {
        listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" — ")
            .ifBlank { "ничего не играет" }
    } else {
        "ничего не играет"
    }
    Column(Modifier.fillMaxWidth().background(Term.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Term.divider))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .termClickable { openPlayer() }
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TermText("♪ ", if (track == null) Term.dim else Term.cyan, bold = true, fontSize = 14)
                TermText(
                    trackLine,
                    if (track == null) Term.dim else Term.text,
                    fontSize = 13,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            MiniControl(if (state.showPause) "||" else "▶", enabled = track != null, bold = true) { player.togglePlay() }
            MiniControl(">|", enabled = track != null && state.canNext) { player.next() }
        }
    }
}

@Composable
private fun MiniControl(label: String, enabled: Boolean, bold: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .termClickable(enabled = enabled, onClick = onClick)
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        TermText(
            label,
            if (enabled) (if (bold) Term.text else Term.transport) else Term.auxDim,
            bold = bold,
            fontSize = 16,
        )
    }
}

@Composable
internal fun PlayerScreen(
    state: PlaybackState,
    model: MainViewModel,
    accounts: AccountsState,
    openSignIn: () -> Unit,
    openHelp: () -> Unit = {},
) {
    val track = state.current
    if (track == null) {
        Box(Modifier.fillMaxSize().background(Term.bg), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!state.connected && state.connectionError == null) {
                    TermText("подключаю плеер…", Term.muted, fontSize = 14, textAlign = TextAlign.Center)
                } else {
                    TermText("ничего не играет", Term.artist, fontSize = 15, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    TermText("выбери трек", Term.dim, fontSize = 12, textAlign = TextAlign.Center)
                }
            }
        }
        return
    }
    PlayerContent(state, track, model, accounts, openSignIn, openHelp)
}

@Composable
private fun PlayerContent(
    state: PlaybackState,
    track: PlayingTrack,
    model: MainViewModel,
    accounts: AccountsState,
    openSignIn: () -> Unit,
    openHelp: () -> Unit,
) {
    val player = model.player
    val preferences by model.mobile.preferences.collectAsStateWithLifecycle()
    val renderer = remember { ArtRenderer() }
    val trackId = track.uri.hashCode().toLong()
    val artwork = remember(track.uri, preferences.coverRevision, track.artwork) {
        model.mobile.customCover(track) ?: track.artwork
    }
    val texture = rememberCoverTexture(artwork, trackId)
    var accentRgb by remember { mutableIntStateOf(0) }
    var textureRevision by remember { mutableLongStateOf(0L) }
    LaunchedEffect(trackId, artwork) {
        synchronized(renderer) {
            renderer.setTexture(CoverTexture.procedural(trackId), animateParticles = true)
            accentRgb = renderer.accentRgb()
        }
        textureRevision++
    }
    LaunchedEffect(texture) {
        val tex = texture
        if (tex != null) {
            synchronized(renderer) {
                renderer.setTexture(tex, animateParticles = true)
                accentRgb = renderer.accentRgb()
            }
            textureRevision++
        }
    }
    val spectrumOn = spectrumNeeded(state.playing, preferences.visualizer, preferences.artCoverMode)
    LaunchedEffect(spectrumOn) {
        AudioSpectrum.visible = spectrumOn
        if (!spectrumOn) AudioSpectrum.reset()
    }
    DisposableEffect(Unit) {
        onDispose {
            AudioSpectrum.visible = false
            AudioSpectrum.reset()
        }
    }

    var position by remember(track.uri) { mutableLongStateOf(state.positionMs) }
    LaunchedEffect(track.uri) {
        while (true) {
            position = player.positionMs().coerceAtLeast(0L)
            delay(120)
        }
    }

    val details = rememberAudioDetails(track, state)
    val lyrics = rememberLyrics(model, track, state)
    val accent = accentColorFromRgb(accentRgb)
    val displayTitle = state.radioTitle?.takeIf { it.isNotBlank() } ?: track.title
    val artist = track.artist
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Term.bg)) {
        val tall = maxHeight >= 520.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TermButton("⋯ меню", { menuOpen = true })
            }
            if (state.error != null || state.ytmFailure != null) {
                ErrorPanel(state, track, model, accounts, openSignIn)
            }
            if (state.buffering) {
                TermText("загрузка…", Term.muted, Modifier.padding(vertical = 2.dp), fontSize = 12)
            }
            when (preferences.playerView) {
                PlayerView.CoverLyrics -> {
                    CoverStage(
                        renderer = renderer,
                        mode = preferences.artCoverMode,
                        palette = preferences.glyphPalette,
                        visualizer = preferences.visualizer,
                        playing = state.playing,
                        title = displayTitle,
                        artist = artist,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        textureRevision = textureRevision,
                    )
                    Spacer(Modifier.height(8.dp))
                    KaraokeLinesBlock(
                        load = lyrics,
                        position = position,
                        durationMs = state.durationMs,
                        accent = accent,
                        maxLines = if (tall) 5 else 3,
                        fontSize = if (tall) 15 else 14,
                        canSeek = state.canSeek,
                        onSeek = { player.seek(it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetadataBlock(track, state, displayTitle)
                    TransportRow(state, player, position)
                    ProgressRow(state, position, player)
                }
                PlayerView.SideLyrics -> {
                    Row(
                        Modifier.fillMaxWidth().weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverStage(
                            renderer = renderer,
                            mode = preferences.artCoverMode,
                            palette = preferences.glyphPalette,
                            visualizer = preferences.visualizer,
                            playing = state.playing,
                            title = displayTitle,
                            artist = artist,
                            modifier = Modifier.weight(0.46f).fillMaxHeight(),
                            textureRevision = textureRevision,
                        )
                        Box(
                            Modifier
                                .padding(horizontal = 5.dp)
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(Term.sep),
                        )
                        SideLyricsPane(
                            load = lyrics,
                            position = position,
                            durationMs = state.durationMs,
                            accent = accent,
                            fontSize = 13,
                            canSeek = state.canSeek,
                            onSeek = { player.seek(it) },
                            modifier = Modifier.weight(0.54f).fillMaxHeight(),
                        )
                    }
                    MetadataBlock(track, state, displayTitle)
                    TransportRow(state, player, position)
                    ProgressRow(state, position, player)
                }
                PlayerView.CoverOnly -> {
                    CoverStage(
                        renderer = renderer,
                        mode = preferences.artCoverMode,
                        palette = preferences.glyphPalette,
                        visualizer = preferences.visualizer,
                        playing = state.playing,
                        title = displayTitle,
                        artist = artist,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        textureRevision = textureRevision,
                    )
                    MetadataBlock(track, state, displayTitle)
                    TransportRow(state, player, position)
                    ProgressRow(state, position, player)
                }
                PlayerView.Split -> {
                    CoverStage(
                        renderer = renderer,
                        mode = preferences.artCoverMode,
                        palette = preferences.glyphPalette,
                        visualizer = preferences.visualizer,
                        playing = state.playing,
                        title = displayTitle,
                        artist = artist,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        textureRevision = textureRevision,
                    )
                    MetadataBlock(track, state, displayTitle)
                    TransportRow(state, player, position)
                    ProgressRow(state, position, player)
                }
            }
        }
    }
    if (menuOpen) {
        PlayerMenuDialog(
            model = model,
            track = track,
            details = details,
            state = state,
            openHelp = {
                menuOpen = false
                openHelp()
            },
            onInfo = {
                menuOpen = false
                infoOpen = true
            },
            onLyrics = {
                menuOpen = false
                lyricsOpen = true
            },
            onDismiss = { menuOpen = false },
        )
    }
    if (infoOpen) InfoDialog(track, details, onDismiss = { infoOpen = false })
    if (lyricsOpen) ExtrasLyricsDialog(model, track, state, onDismiss = { lyricsOpen = false })
}

@Composable
internal fun ModeGrid(
    preferences: com.musiccli.android.PlayerPreferences,
    model: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val mobile = model.mobile
    val cards = listOf(
        Triple("ВИД", preferences.playerView.label) {
            mobile.setPlayerView(preferences.playerView.next())
        },
        Triple("ОБЛОЖКА", coverModeLabel(preferences.artCoverMode)) {
            mobile.setArtCoverMode(preferences.artCoverMode.next())
        },
        Triple("ПАЛИТРА", glyphPaletteLabel(preferences.glyphPalette)) {
            mobile.setGlyphPalette(preferences.glyphPalette.next())
        },
        Triple("ВИЗУАЛ", visualizerLabel(preferences.visualizer)) {
            mobile.setVisualizer(preferences.visualizer.next())
        },
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, value, action) ->
                    TermCard(
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
                        onClick = action,
                    ) {
                        TermText(label, Term.dim, fontSize = 10, bold = true, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        TermText("$value ›", Term.text, fontSize = 13, bold = true, maxLines = 2)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ErrorPanel(
    state: PlaybackState,
    track: PlayingTrack,
    model: MainViewModel,
    accounts: AccountsState,
    openSignIn: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val message = state.error ?: state.ytmFailure?.message ?: "Ошибка воспроизведения."
        TermText(message, Term.lightRed, maxLines = 3, bold = true, fontSize = 13, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TermButton("Повторить", model.player::retryTrack, primary = true)
            if (track.source == "YTM" || state.ytmFailure != null) {
                val signedIn = AccountProvider.YouTube in accounts.signedIn
                TermButton(
                    if (signedIn) "Сменить" else "Войти",
                    openSignIn,
                    enabled = accounts.busy == null,
                )
                if (signedIn) {
                    TermButton(
                        "Выйти",
                        { model.mobile.logout(AccountProvider.YouTube) },
                        enabled = accounts.busy == null,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataBlock(track: PlayingTrack, state: PlaybackState, displayTitle: String) {
    val badge = state.audioFormat.badge()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (track.artist.isNotBlank()) {
            TermText(
                track.artist,
                Term.muted,
                Modifier.fillMaxWidth(),
                fontSize = 13,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
        TermText(
            displayTitle,
            Term.text,
            Modifier.fillMaxWidth(),
            fontSize = 18,
            bold = true,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
        if (badge.isNotBlank()) {
            TermBadge(badge, Term.cyan)
        }
    }
}

@Composable
private fun TransportRow(
    state: PlaybackState,
    player: PlayerController,
    position: Long,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportKey("−10", modifier = Modifier.weight(1f)) {
            player.seek((position - 10_000L).coerceAtLeast(0L))
        }
        TransportKey("|◀", enabled = state.canPrevious, modifier = Modifier.weight(1f)) {
            player.previous()
        }
        TransportKey(
            label = if (state.showPause) "||" else "▶",
            primary = true,
            height = 60,
            fontSize = 18,
            modifier = Modifier.weight(1.15f),
        ) {
            player.togglePlay()
        }
        TransportKey("▶|", enabled = state.canNext, modifier = Modifier.weight(1f)) {
            player.next()
        }
        TransportKey("+10", modifier = Modifier.weight(1f)) {
            val target = position + 10_000L
            val duration = state.durationMs
            player.seek(if (duration > 0) target.coerceAtMost(duration) else target)
        }
    }
}

@Composable
private fun TransportKey(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    height: Int = 48,
    fontSize: Int = 16,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(TermRadius.md)
    val bg = if (primary) Term.cyan else Color.Transparent
    val border = when {
        !enabled -> Term.far
        primary -> Term.cyan
        else -> Term.border
    }
    val textColor = when {
        !enabled -> Term.auxDim
        primary -> Term.onAccent
        else -> Term.transport
    }
    Box(
        modifier
            .height(height.dp)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .termClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TermText(label, textColor, bold = primary, fontSize = fontSize, maxLines = 1)
    }
}

@Composable
internal fun PlaybackModeChips(state: PlaybackState, player: PlayerController, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermChipButton(
            label = "⇉ перемешивание",
            onClick = { player.toggleShuffle() },
            selected = state.shuffle,
            color = Term.cyan,
            minHeight = 44.dp,
        )
        val repeatOn = state.repeatMode != Player.REPEAT_MODE_OFF
        val repeatLabel = when (state.repeatMode) {
            Player.REPEAT_MODE_ONE -> "① повтор 1"
            else -> "↻ повтор"
        }
        TermChipButton(
            label = repeatLabel,
            onClick = { player.toggleRepeat() },
            selected = repeatOn,
            color = Term.cyan,
            minHeight = 44.dp,
        )
    }
}

@Composable
private fun ProgressRow(
    state: PlaybackState,
    position: Long,
    player: PlayerController,
    modifier: Modifier = Modifier,
) {
    val duration = state.durationMs
    val canSeek = state.canSeek && duration > 0
    val ratio = if (duration > 0) {
        (position.toDouble() / duration.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f
    Row(
        modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermText(formatPlayerTime(position), Term.timeText, fontSize = 12)
        TermSeekBar(
            ratio = ratio,
            onSeek = { r -> if (canSeek) player.seek((r * duration).toLong()) },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            enabled = canSeek,
        )
        TermText(formatPlayerTime(if (duration > 0) duration else 0L), Term.timeText, fontSize = 12)
    }
}

@Composable
private fun KaraokeLinesBlock(
    load: LyricsLoad,
    position: Long,
    durationMs: Long,
    accent: Color,
    maxLines: Int,
    fontSize: Int,
    canSeek: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var plainStart by remember(load) { mutableIntStateOf(0) }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (load) {
            LyricsLoad.Loading -> CenteredLyricRow("поиск текста...", Term.karaokeNear, fontSize)
            LyricsLoad.Instrumental -> CenteredLyricRow("♪ инструментальная композиция", Term.karaokeNear, fontSize)
            LyricsLoad.Unavailable -> CenteredLyricRow("текст не найден", Term.karaokeFar, fontSize)
            is LyricsLoad.Plain -> {
                val lines = load.lines
                val maxStart = (lines.size - maxLines).coerceAtLeast(0)
                val start = plainStart.coerceIn(0, maxStart)
                if (lines.size > maxLines) {
                    PlainScrollControls(
                        start = start,
                        maxStart = maxStart,
                        onUp = { plainStart = (start - 1).coerceAtLeast(0) },
                        onDown = { plainStart = (start + 1).coerceAtMost(maxStart) },
                    )
                }
                val clickModifier = if (lines.size > maxLines) {
                    Modifier.termClickable {
                        plainStart = if (start >= maxStart) 0 else start + 1
                    }
                } else Modifier
                repeat(maxLines) { index ->
                    CenteredLyricRow(
                        lines.getOrNull(start + index).orEmpty(),
                        Term.karaokeNear,
                        fontSize,
                        modifier = clickModifier,
                    )
                }
            }
            is LyricsLoad.Synced -> {
                val lyrics = load.lyrics
                val active = lyrics.activeIndex(position)
                val center = if (active >= 0) active else 0
                val half = maxLines / 2
                repeat(maxLines) { offset ->
                    val index = center - half + offset
                    val line = lyrics.lines.getOrNull(index)
                    if (line == null || line.text.isBlank()) {
                        CenteredLyricRow(" ", Term.karaokeFar, fontSize)
                    } else if (index == active) {
                        val start = line.timestampMs ?: 0L
                        val next = lyrics.lines.getOrNull(index + 1)?.timestampMs
                        val progress = lineProgress(position, start, next, durationMs.takeIf { it > 0 })
                        val click = if (canSeek) {
                            Modifier.termClickable { onSeek(start) }
                        } else Modifier
                        ActiveKaraokeLine(
                            text = line.text,
                            progress = progress,
                            accent = accent,
                            fontSize = fontSize,
                            modifier = Modifier.fillMaxWidth().then(click),
                        )
                    } else {
                        val distance = abs(index - active)
                        val color = if (distance == 1) Term.karaokeNear else Term.karaokeFar
                        CenteredLyricRow(line.text, color, fontSize)
                    }
                }
            }
        }
    }
}

@Composable
private fun SideLyricsPane(
    load: LyricsLoad,
    position: Long,
    durationMs: Long,
    accent: Color,
    fontSize: Int,
    canSeek: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val near = Term.sidePrev
    var plainStart by remember(load) { mutableIntStateOf(0) }
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (load) {
            LyricsLoad.Loading -> {
                SideBlankRow(fontSize); SideBlankRow(fontSize)
                CenteredLyricRow("поиск текста...", Term.karaokeNear, fontSize)
                SideBlankRow(fontSize); SideBlankRow(fontSize)
            }
            LyricsLoad.Instrumental -> {
                SideBlankRow(fontSize); SideBlankRow(fontSize)
                CenteredLyricRow("♪ инструментальная композиция", Term.karaokeNear, fontSize)
                SideBlankRow(fontSize); SideBlankRow(fontSize)
            }
            LyricsLoad.Unavailable -> {
                SideBlankRow(fontSize); SideBlankRow(fontSize)
                CenteredLyricRow("текст не найден", Term.karaokeFar, fontSize)
                SideBlankRow(fontSize); SideBlankRow(fontSize)
            }
            is LyricsLoad.Plain -> {
                val lines = load.lines
                val maxStart = (lines.size - 2).coerceAtLeast(0)
                val start = plainStart.coerceIn(0, maxStart)
                SideBlankRow(fontSize)
                if (lines.size > 2) {
                    PlainScrollControls(
                        start = start,
                        maxStart = maxStart,
                        onUp = { plainStart = (start - 1).coerceAtLeast(0) },
                        onDown = { plainStart = (start + 1).coerceAtMost(maxStart) },
                    )
                } else {
                    SideBlankRow(fontSize)
                }
                val clickModifier = if (lines.size > 2) {
                    Modifier.termClickable {
                        plainStart = if (start >= maxStart) 0 else start + 1
                    }
                } else Modifier
                CenteredLyricRow(
                    lines.getOrNull(start).orEmpty(),
                    Term.text,
                    fontSize,
                    bold = true,
                    modifier = clickModifier,
                )
                SideBlankRow(fontSize)
                CenteredLyricRow(
                    lines.getOrNull(start + 1).orEmpty(),
                    near,
                    fontSize,
                    modifier = clickModifier,
                )
            }
            is LyricsLoad.Synced -> {
                val lyrics = load.lyrics
                val active = lyrics.activeIndex(position)
                if (active >= 0) {
                    val prev = lyrics.lines.getOrNull(active - 1)
                    val line = lyrics.lines[active]
                    val next = lyrics.lines.getOrNull(active + 1)
                    CenteredLyricRow(prev?.text.orEmpty(), near, fontSize)
                    SideBlankRow(fontSize)
                    val start = line.timestampMs ?: 0L
                    val nextTs = next?.timestampMs
                    val progress = lineProgress(position, start, nextTs, durationMs.takeIf { it > 0 })
                    val click = if (canSeek) {
                        Modifier.termClickable { onSeek(start) }
                    } else Modifier
                    ActiveKaraokeLine(
                        text = line.text,
                        progress = progress,
                        accent = accent,
                        fontSize = fontSize,
                        modifier = Modifier.fillMaxWidth().then(click),
                    )
                    SideBlankRow(fontSize)
                    CenteredLyricRow(next?.text.orEmpty(), near, fontSize)
                } else {
                    val first = lyrics.lines.getOrNull(0)
                    val second = lyrics.lines.getOrNull(1)
                    SideBlankRow(fontSize)
                    SideBlankRow(fontSize)
                    CenteredLyricRow(first?.text.orEmpty(), near, fontSize)
                    SideBlankRow(fontSize)
                    CenteredLyricRow(second?.text.orEmpty(), near, fontSize)
                }
            }
        }
    }
}

@Composable
private fun SideBlankRow(fontSize: Int) {
    // Keep full row height between the focused side-lyrics lines.
    TermText(" ", Term.karaokeFar, Modifier.fillMaxWidth(), fontSize = fontSize, textAlign = TextAlign.Center)
}

@Composable
private fun PlainScrollControls(start: Int, maxStart: Int, onUp: () -> Unit, onDown: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermText(
            "↑",
            if (start > 0) Term.cyan else Term.auxDim,
            Modifier.termClickable(enabled = start > 0, onClick = onUp),
            fontSize = 12,
            maxLines = 1,
        )
        TermText(
            "↓",
            if (start < maxStart) Term.cyan else Term.auxDim,
            Modifier.termClickable(enabled = start < maxStart, onClick = onDown),
            fontSize = 12,
            maxLines = 1,
        )
    }
}

@Composable
private fun CenteredLyricRow(
    text: String,
    color: Color,
    fontSize: Int,
    bold: Boolean = false,
    modifier: Modifier = Modifier,
) {
    TermText(
        text.ifEmpty { " " },
        color,
        modifier.fillMaxWidth().padding(vertical = 1.dp),
        fontSize = fontSize,
        bold = bold,
        maxLines = 2,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ActiveKaraokeLine(
    text: String,
    progress: Float,
    accent: Color,
    fontSize: Int,
    modifier: Modifier = Modifier,
) {
    val annotated = remember(text, progress) {
        val parts = wordParts(text, progress)
        buildAnnotatedString {
            parts.forEachIndexed { index, part ->
                if (index > 0) append(" ")
                val style = when (part.state) {
                    WordState.Sung -> SpanStyle(color = Term.karaokeSung, fontWeight = FontWeight.Bold)
                    WordState.Active -> SpanStyle(
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline,
                    )
                    WordState.Ahead -> SpanStyle(color = Term.karaokeAhead)
                }
                withStyle(style) { append(part.text) }
            }
        }
    }
    TermAnnotatedText(annotated, modifier.padding(vertical = 1.dp), fontSize = fontSize)
}

internal sealed class LyricsLoad {
    object Loading : LyricsLoad()
    data class Synced(val lyrics: Lyrics) : LyricsLoad()
    data class Plain(val lines: List<String>) : LyricsLoad()
    object Instrumental : LyricsLoad()
    object Unavailable : LyricsLoad()
}

internal fun classifyLyrics(lyrics: Lyrics?): LyricsLoad {
    if (lyrics == null || lyrics.lines.isEmpty()) return LyricsLoad.Unavailable
    if (lyrics.synced) return LyricsLoad.Synced(lyrics)
    val plain = lyrics.lines.map { it.text.trim() }.filter { it.isNotEmpty() }
    if (plain.isEmpty()) return LyricsLoad.Unavailable
    if (plain.size == 1 && Regex("^(\\[?instrumental\\]?|♪.*)$", RegexOption.IGNORE_CASE).matches(plain[0])) {
        return LyricsLoad.Instrumental
    }
    return LyricsLoad.Plain(plain)
}

@Composable
internal fun rememberLyrics(
    model: MainViewModel,
    track: PlayingTrack,
    state: PlaybackState,
    file: Uri? = null,
): LyricsLoad {
    val durationMs = state.durationMs
    val result by produceState<LyricsLoad>(LyricsLoad.Loading, track.uri, file, durationMs) {
        value = LyricsLoad.Loading
        value = try {
            val lyrics = withContext(Dispatchers.IO) {
                if (file != null) model.mobile.lyrics.readFile(file)
                else model.mobile.lyrics.load(track.uri, track.title, track.artist, track.album, durationMs)
            }
            classifyLyrics(lyrics)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            LyricsLoad.Unavailable
        }
    }
    return result
}

