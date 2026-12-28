package com.musiccli.android.ui

import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiccli.android.MainViewModel
import com.musiccli.android.library.LocalAudioDetails
import com.musiccli.android.playback.AudioFormatInfo
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.playback.PlayingTrack
import com.musiccli.android.playback.QueueTrack
import com.musiccli.android.playback.SleepTimer
import com.musiccli.android.playback.SleepTimerState
import com.musiccli.android.ui.player.formatPlayerTime
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val SAVE_TO_MUSIC_SCHEMES = setOf(QueueTrack.YTM_SCHEME, "ym", "vk", "sc")

@Composable
internal fun rememberAudioDetails(track: PlayingTrack, state: PlaybackState): AudioFormatInfo {
    val context = LocalContext.current
    val local by produceState(AudioFormatInfo(), track.uri) {
        value = AudioFormatInfo()
        if (track.source == "LOCAL") value = withContext(Dispatchers.IO) { LocalAudioDetails.read(context, track.uri) }
    }
    return state.audioFormat.withFile(local).let { details ->
        if (details.container == null) details.copy(container = track.format) else details
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerMenuDialog(
    model: MainViewModel,
    track: PlayingTrack,
    details: AudioFormatInfo,
    state: PlaybackState,
    openHelp: () -> Unit,
    onInfo: () -> Unit,
    onLyrics: () -> Unit,
    onDismiss: () -> Unit,
) {
    val mobile = model.mobile
    val preferences by mobile.preferences.collectAsStateWithLifecycle()
    val sleep by SleepTimer.status.collectAsStateWithLifecycle()
    var coverTrack by remember { mutableStateOf<PlayingTrack?>(null) }
    var folderTrack by remember { mutableStateOf<PlayingTrack?>(null) }
    val cover = remember(track.uri, preferences.coverRevision) { mobile.customCover(track) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val pending = coverTrack
        coverTrack = null
        if (uri != null && pending != null) mobile.setCustomCover(pending, uri)
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val pending = folderTrack
        folderTrack = null
        if (uri != null && pending != null) mobile.saveTrack(pending, uri, model::reloadLibrary)
    }
    TermDialog(
        title = "Плеер",
        onDismiss = onDismiss,
        buttons = {
            TermButton("Готово", onDismiss, primary = true, modifier = Modifier.fillMaxWidth())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ModeGrid(preferences, model, Modifier.fillMaxWidth())
            PlaybackModeChips(state, model.player, Modifier.fillMaxWidth())
            MenuSection("ТРЕК") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermButton("О файле", onInfo, modifier = Modifier.weight(1f))
                    TermButton(
                        "Текст",
                        onLyrics,
                        modifier = Modifier.weight(1f),
                        enabled = track.source != "Радио",
                    )
                }
            }
            MenuSection("ТАЙМЕР СНА") {
                SleepTimerSection(model, sleep)
            }
            MenuSection("ОБЛОЖКА") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermButton(
                        "Выбрать обложку",
                        {
                            coverTrack = track
                            pickCover.launch(arrayOf("image/*"))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (cover != null) {
                        TermButton(
                            "Сбросить",
                            { mobile.setCustomCover(track, null) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (track.uri.scheme in SAVE_TO_MUSIC_SCHEMES) {
                TermButton(
                    "Сохранить в Music",
                    {
                        if (Build.VERSION.SDK_INT >= 29) {
                            mobile.saveTrack(track, onSaved = model::reloadLibrary)
                        } else {
                            folderTrack = track
                            folder.launch(null)
                        }
                    },
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TermButton("Справка", openHelp, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MenuSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TermText(title, Term.dim, fontSize = 10, bold = true)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerSection(model: MainViewModel, sleep: SleepTimerState) {
    val clock = sleep.untilElapsedMs
    var remaining by remember(clock) { mutableLongStateOf(0L) }
    LaunchedEffect(clock) {
        if (clock == null) return@LaunchedEffect
        do {
            remaining = (clock - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            delay(1000)
        } while (remaining > 0)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TermText(
            when {
                sleep.endOfTrack -> "Таймер · до конца трека"
                clock != null -> "Таймер · ${formatPlayerTime(remaining)}"
                else -> "Таймер сна"
            },
            Term.cyan,
            fontSize = 13,
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SleepTimer.ALLOWED_MINUTES.sorted().forEach { mins ->
                TermButton("$mins мин", { model.player.setSleepTimer(mins) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TermButton(
                "До конца",
                { model.player.setSleepTimer(SleepTimer.END_OF_TRACK) },
                modifier = Modifier.weight(1f),
            )
            TermButton("Выкл.", { model.player.setSleepTimer(0) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun InfoDialog(track: PlayingTrack, details: AudioFormatInfo, onDismiss: () -> Unit) {
    TermDialog(
        title = "О файле",
        onDismiss = onDismiss,
        buttons = {
            TermButton("Закрыть", onDismiss, primary = true, modifier = Modifier.fillMaxWidth())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TermText(track.title, Term.cyan, bold = true, fontSize = 13, maxLines = 2)
            val entries = listOf(
                "Источник" to track.source,
                "Кодек" to details.codec,
                "Битрейт" to details.bitrateText,
                "Частота" to details.sampleRateText,
                "Разрядность" to details.depthText,
                "Каналы" to details.channelsText,
                "Контейнер" to details.container,
                "Файл" to details.filename,
                "Размер" to details.fileBytes?.let { "$it байт" },
            )
            for ((label, value) in entries) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermText(label, Term.muted, Modifier.weight(0.42f), fontSize = 12)
                    TermText(value ?: "—", Term.text, Modifier.weight(0.58f), fontSize = 12, maxLines = 2)
                }
            }
        }
    }
}

@Composable
internal fun ExtrasLyricsDialog(
    model: MainViewModel,
    track: PlayingTrack,
    state: PlaybackState,
    onDismiss: () -> Unit,
) {
    var file by remember(track.uri) { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) file = uri
    }
    val load = rememberLyrics(model, track, state, file)
    var position by remember(track.uri) { mutableLongStateOf(state.positionMs) }
    LaunchedEffect(track.uri) {
        while (true) {
            position = model.player.positionMs().coerceAtLeast(0L)
            delay(120)
        }
    }
    TermDialog(
        title = "Текст · ${track.title}",
        onDismiss = onDismiss,
        buttons = {
            TermButton("Открыть LRC", { pick.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f))
            TermButton("Закрыть", onDismiss, primary = true, modifier = Modifier.weight(1f))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (load) {
                LyricsLoad.Loading -> TermText("поиск текста...", Term.karaokeNear, fontSize = 12)
                LyricsLoad.Instrumental -> TermText("♪ инструментальная композиция", Term.karaokeNear, fontSize = 12)
                LyricsLoad.Unavailable -> TermText("текст не найден", Term.karaokeFar, fontSize = 12)
                is LyricsLoad.Plain -> {
                    for (line in load.lines) {
                        TermText("  $line", Term.text, Modifier.fillMaxWidth().padding(vertical = 4.dp), fontSize = 13, maxLines = 2)
                    }
                }
                is LyricsLoad.Synced -> {
                    val active = load.lyrics.activeIndex(position)
                    load.lyrics.lines.forEachIndexed { index, line ->
                        val time = line.timestampMs
                        val enabled = time != null && state.canSeek
                        val modifier = Modifier.fillMaxWidth().then(
                            if (enabled) {
                                Modifier.termClickable { model.player.seek(time!!) }
                            } else {
                                Modifier
                            },
                        )
                        TermText(
                            line.text.ifBlank { " " },
                            if (index == active) Term.cyan else Term.text,
                            modifier.padding(vertical = 4.dp),
                            fontSize = 13,
                            bold = index == active,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}
