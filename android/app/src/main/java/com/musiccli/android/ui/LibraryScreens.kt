package com.musiccli.android.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiccli.android.LibraryState
import com.musiccli.android.MainViewModel
import com.musiccli.android.SearchState
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.playback.toQueueTrack
import com.musiccli.android.ui.player.formatPlayerTime
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import com.musiccli.android.ui.term.TermMono
import com.musiccli.android.ui.term.TermProgressText
import com.musiccli.android.ui.term.TermRadius
import com.musiccli.android.ui.term.TermRow
import com.musiccli.android.ui.term.TermSearchLine
import com.musiccli.android.ui.term.TermSubTabs

internal fun durationLabel(durationMs: Long?): String =
    durationMs?.let(::formatPlayerTime) ?: "--:--"

internal fun trackLine(artist: String, title: String): String =
    listOf(artist.trim(), title.trim()).filter { it.isNotEmpty() }.joinToString(" — ").ifEmpty { "Без названия" }

@Composable
internal fun LocalScreen(
    state: LibraryState,
    model: MainViewModel,
    playback: PlaybackState,
    grantAudio: () -> Unit,
    section: Int,
    onSectionChange: (Int) -> Unit,
) {
    val selected = section.coerceIn(0, 1)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TermSubTabs(
            items = listOf("F1 треки", "F7 импорт"),
            selected = selected,
            activeColor = Term.cyan,
            onSelect = onSectionChange,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                selected == 1 -> ImportScreen(model, playback)
                !state.permissionGranted -> Column(
                    Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TermText(
                        "Дай доступ к аудиофайлам, чтобы открыть локальную медиатеку.",
                        Term.yellow,
                        fontSize = 13,
                        maxLines = 3,
                    )
                    TermButton("Дать доступ", grantAudio, primary = true)
                }
                else -> LocalTracksPane(state, model, playback)
            }
        }
    }
}

@Composable
private fun LocalTracksPane(state: LibraryState, model: MainViewModel, playback: PlaybackState) {
    val focus = LocalFocusManager.current
    var choosingFolder by remember { mutableStateOf(false) }
    val tracks = remember(state.tracks, state.query, state.folder) {
        val query = state.query.trim()
        state.tracks.filter { track ->
            (state.folder == null || track.folder == state.folder) &&
                (track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album?.contains(query, ignoreCase = true) == true)
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TermSearchLine(
            value = state.query,
            onValueChange = model::setLocalQuery,
            placeholder = "фильтр треков",
            onSubmit = { focus.clearFocus() },
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TermButton(
                "папка: ${state.folder ?: "все"}",
                { choosingFolder = true },
                color = Term.cyan,
                modifier = Modifier.weight(1f),
            )
            TermButton("Обновить", model::reloadLibrary, enabled = !state.loading)
        }
        when {
            state.loading -> TermText("сканируем папку с музыкой...", Term.muted, Modifier.padding(12.dp), fontSize = 12)
            state.error != null -> Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText(state.error.orEmpty(), Term.yellow, fontSize = 13, maxLines = 3)
                TermButton("Повторить", model::reloadLibrary, primary = true)
            }
            state.tracks.isEmpty() -> TermText(
                "треков не найдено · нажми «папка» чтобы выбрать папку",
                Term.dim,
                Modifier.padding(12.dp),
                fontSize = 12,
                maxLines = 2,
            )
            tracks.isEmpty() -> TermText("ничего не найдено", Term.dim, Modifier.padding(12.dp), fontSize = 12)
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(tracks, key = { _, track -> track.uri.toString() }) { index, track ->
                    val playing = playback.current?.let { it.source == "LOCAL" && it.uri == track.uri } == true
                    TermRow(
                        prefix = if (playing) "▶ " else "  ",
                        label = trackLine(track.artist, track.title),
                        right = durationLabel(track.durationMs),
                        playing = playing,
                        onClick = {
                            focus.clearFocus()
                            model.player.playQueue(tracks.map { it.toQueueTrack() }, index)
                        },
                    )
                }
            }
        }
    }

    if (choosingFolder) {
        val folders = remember(state.tracks) {
            state.tracks.groupingBy { it.folder }.eachCount().toList()
                .sortedBy { it.first.lowercase() }
        }
        TermDialog(title = "Папки", onDismiss = { choosingFolder = false }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TermRow(
                    prefix = if (state.folder == null) "▸ " else "  ",
                    label = "все папки",
                    right = "${state.tracks.size} тр.",
                    selected = state.folder == null,
                    onClick = {
                        model.selectFolder(null)
                        choosingFolder = false
                    },
                )
                for ((folder, count) in folders) {
                    TermRow(
                        prefix = if (state.folder == folder) "▸ " else "  ",
                        label = folder,
                        right = "$count тр.",
                        selected = state.folder == folder,
                        onClick = {
                            model.selectFolder(folder)
                            choosingFolder = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun YouTubeScreen(state: SearchState, model: MainViewModel, playback: PlaybackState) {
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TermSearchLine(
            value = state.query,
            onValueChange = model::setYtmQuery,
            placeholder = "поиск YouTube Music",
            onSubmit = {
                focus.clearFocus()
                model.submitYtmSearch()
            },
        )
        when {
            state.loading -> TermText("загрузка…", Term.muted, Modifier.padding(12.dp), fontSize = 12)
            state.error != null -> Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText(state.error.orEmpty(), Term.yellow, fontSize = 13, maxLines = 3)
                state.submittedQuery?.let { query ->
                    TermButton("Повторить", { model.submitYtmSearch(query) }, primary = true)
                }
            }
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(state.tracks, key = { _, track -> track.videoId }) { index, track ->
                    val playing = playback.current?.let {
                        it.source == "YTM" && it.uri.lastPathSegment == track.videoId
                    } == true
                    TermRow(
                        prefix = if (playing) "▶ " else "  ",
                        label = trackLine(track.artist, track.title),
                        right = "YTM  ${durationLabel(track.durationMs)}",
                        playing = playing,
                        accent = Term.ytmAccent,
                        onClick = {
                            focus.clearFocus()
                            model.player.playQueue(state.tracks.map { it.toQueueTrack() }, index)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImportScreen(model: MainViewModel, playback: PlaybackState) {
    val state by model.mobile.importState.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var input by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.mobile.import("", file = uri)
    }
    val shape = RoundedCornerShape(TermRadius.md)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Term.surface, shape)
                .border(1.dp, if (state.loading) Term.far else if (focused) Term.cyan else Term.border, shape)
                .padding(12.dp),
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it.take(96_000) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp, max = 160.dp)
                    .onFocusChanged { focused = it.isFocused },
                enabled = !state.loading,
                textStyle = TextStyle(color = if (state.loading) Term.far else Term.text, fontFamily = TermMono, fontSize = 14.sp),
                cursorBrush = SolidColor(Term.cyan),
                maxLines = 5,
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (input.isEmpty()) {
                            BasicText(
                                text = "Ссылка, CSV или список треков",
                                style = TextStyle(color = Term.dim, fontFamily = TermMono, fontSize = 14.sp),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TermButton(
                "Импортировать",
                {
                    focus.clearFocus()
                    model.mobile.import(input)
                },
                enabled = input.isNotBlank() && !state.loading,
                primary = true,
                modifier = Modifier.weight(1f),
            )
            TermButton(
                "Открыть файл",
                { pickFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel")) },
                enabled = !state.loading,
                modifier = Modifier.weight(1f),
            )
        }
        if (state.loading) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TermText(
                    if (state.total > 0) "Сопоставляю ${state.processed} из ${state.total}…" else "Читаю список…",
                    Term.cyan,
                    fontSize = 12,
                )
                if (state.total > 0) {
                    TermProgressText(
                        ratio = state.processed.toFloat() / state.total.toFloat(),
                        barWidth = 20,
                    )
                }
                TermButton("Отменить", model.mobile::cancelImport)
            }
        }
        state.error?.let { TermText(it, Term.yellow, fontSize = 13, maxLines = 3) }
        if (state.tracks.isNotEmpty() || state.missing > 0) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText(
                    "Найдено ${state.tracks.size} · пропущено ${state.missing}",
                    Term.text,
                    Modifier.fillMaxWidth(),
                    fontSize = 12,
                )
                TermButton(
                    "Слушать очередь",
                    { model.player.playQueue(state.tracks, 0) },
                    enabled = playback.connected && state.tracks.isNotEmpty(),
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.padding(top = 2.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(state.tracks) { index, track ->
                    val playing = playback.current?.let { it.uri == track.uri } == true
                    val right = listOfNotNull(
                        track.source.ifBlank { null },
                        track.durationMs?.let(::formatPlayerTime),
                    ).joinToString("  ")
                    TermRow(
                        prefix = if (playing) "▶ " else "  ",
                        label = trackLine(track.artist, track.title),
                        right = right.ifEmpty { null },
                        playing = playing,
                        onClick = {
                            focus.clearFocus()
                            model.player.playQueue(state.tracks, index)
                        },
                    )
                }
            }
        }
    }
}
