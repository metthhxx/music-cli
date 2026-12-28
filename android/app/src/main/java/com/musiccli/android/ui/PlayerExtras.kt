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

@Composable
internal fun PlayerExtras(model: MainViewModel, track: PlayingTrack, details: AudioFormatInfo, state: PlaybackState) {
    val mobile = model.mobile
    val preferences by mobile.preferences.collectAsStateWithLifecycle()
    val sleep by SleepTimer.status.collectAsStateWithLifecycle()
    var dialog by remember(track.uri) { mutableStateOf<String?>(null) }
    var folderTrack by remember { mutableStateOf<PlayingTrack?>(null) }
    var coverTrack by remember { mutableStateOf<PlayingTrack?>(null) }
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

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TermButton("О файле", { dialog = "info" }, modifier = Modifier.weight(1f))
        TermButton("Текст", { dialog = "lyrics" }, modifier = Modifier.weight(1f), enabled = track.source != "Радио")
        TermButton("Ещё", { dialog = "more" }, modifier = Modifier.weight(1f))
    }

    when (dialog) {
        "info" -> InfoDialog(track, details, onDismiss = { dialog = null })
        "lyrics" -> ExtrasLyricsDialog(model, track, state, onDismiss = { dialog = null })
        "more" -> MoreDialog(
            model = model,
            track = track,
            sleep = sleep,
            cover = cover,
            onPickCover = {
                coverTrack = track
                pickCover.launch(arrayOf("image/*"))
            },
            onSave = {
                if (track.uri.scheme in setOf(QueueTrack.YTM_SCHEME, "ym", "vk", "sc")) {
                    if (Build.VERSION.SDK_INT >= 29) {
                        mobile.saveTrack(track, onSaved = model::reloadLibrary)
                    } else {
                        folderTrack = track
                        folder.launch(null)
                    }
                    dialog = null
                }
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun InfoDialog(track: PlayingTrack, details: AudioFormatInfo, onDismiss: () -> Unit) {
    TermDialog(
        title = "О файле",
        onDismiss = onDismiss,
        buttons = {
            TermButton("Закрыть", onDismiss, primary = true, modifier = Modifier.fillMaxWidth())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TermText(label, Term.muted, Modifier.weight(0.42f), fontSize = 12)
                    TermText(value ?: "—", Term.text, Modifier.weight(0.58f), fontSize = 12, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ExtrasLyricsDialog(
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
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when (load) {
                LyricsLoad.Loading -> TermText("поиск текста...", Term.karaokeNear, fontSize = 12)
                LyricsLoad.Instrumental -> TermText("♪ инструментальная композиция", Term.karaokeNear, fontSize = 12)
                LyricsLoad.Unavailable -> TermText("текст не найден", Term.karaokeFar, fontSize = 12)
                is LyricsLoad.Plain -> {
                    for (line in load.lines) {
                        TermText("  $line", Term.text, Modifier.fillMaxWidth().padding(vertical = 2.dp), fontSize = 13, maxLines = 2)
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
                            modifier.padding(vertical = 2.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreDialog(
    model: MainViewModel,
    track: PlayingTrack,
    sleep: SleepTimerState,
    cover: Uri?,
    onPickCover: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clock = sleep.untilElapsedMs
    var remaining by remember(clock) { mutableLongStateOf(0L) }
    LaunchedEffect(clock) {
        if (clock == null) return@LaunchedEffect
        do {
            remaining = (clock - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            delay(1000)
        } while (remaining > 0)
    }
    TermDialog(
        title = "Настройки трека",
        onDismiss = onDismiss,
        buttons = {
            TermButton("Готово", onDismiss, primary = true, modifier = Modifier.fillMaxWidth())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TermButton("Выбрать обложку", onPickCover, modifier = Modifier.weight(1f))
                if (cover != null) {
                    TermButton(
                        "Сбросить",
                        { model.mobile.setCustomCover(track, null) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (track.uri.scheme in setOf(QueueTrack.YTM_SCHEME, "ym", "vk", "sc")) {
                TermButton("Сохранить в Music", onSave, primary = true, modifier = Modifier.fillMaxWidth())
            }
            TermText(
                "Режимы также меняются карточками и чипами в плеере.",
                Term.dim,
                fontSize = 11,
                maxLines = 2,
            )
        }
    }
}
