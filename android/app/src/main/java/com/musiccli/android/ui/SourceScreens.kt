package com.musiccli.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiccli.android.CatalogAction
import com.musiccli.android.MainViewModel
import com.musiccli.android.StreamPage
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import com.musiccli.android.ui.term.TermRow
import com.musiccli.android.ui.term.TermSearchLine
import com.musiccli.android.ui.term.TermSubTabs
import com.musiccli.android.playback.toQueueTrack

@Composable
internal fun CatalogScreen(
    model: MainViewModel,
    page: StreamPage,
    openSignIn: (AccountProvider) -> Unit,
) {
    val mobile = model.mobile
    val state by mobile.catalog.collectAsStateWithLifecycle()
    val account by mobile.account.collectAsStateWithLifecycle()
    val playback by model.player.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val source = remember(page) { mobile.source(page) }
    val provider = when (page) {
        StreamPage.Yandex -> AccountProvider.Yandex
        StreamPage.Vk -> AccountProvider.Vk
        else -> AccountProvider.Soundcloud
    }
    val accent = when (page) {
        StreamPage.Yandex -> Term.yellow
        StreamPage.Vk -> Term.vkBlue
        else -> Term.scAccent
    }
    val tabs = remember(page) {
        when (page) {
            StreamPage.Yandex -> listOf("F1 Моя волна", "F2 Лайки", "F3 Плейлисты", "F4 Поиск")
            StreamPage.Vk -> listOf("F1 Моя музыка", "F2 Плейлисты", "F3 Рекомендации", "/ Поиск")
            else -> listOf("F1 Поиск", "F2 Лайки", "F3 Коллекции", "F4 Лента")
        }
    }
    val actions = remember(page) {
        when (page) {
            StreamPage.Yandex -> listOf(
                CatalogAction.Recommendations, CatalogAction.Collection,
                CatalogAction.Playlists, null,
            )
            StreamPage.Vk -> listOf(
                CatalogAction.Collection, CatalogAction.Playlists,
                CatalogAction.Recommendations, null,
            )
            else -> listOf(
                null, CatalogAction.Collection, CatalogAction.Playlists,
                CatalogAction.Recommendations,
            )
        }
    }
    var section by rememberSaveable(page) { mutableStateOf(0) }
    var openTitle by remember(page) { mutableStateOf<String?>(null) }
    val signedIn = provider in account.signedIn

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TermSubTabs(
            items = tabs,
            selected = section,
            activeColor = accent,
            onSelect = { index ->
                section = index
                val action = actions.getOrNull(index)
                if (action != null) {
                    openTitle = null
                    mobile.loadCatalog(action)
                }
            },
        )
        TermSearchLine(
            value = state.query,
            onValueChange = mobile::setQuery,
            placeholder = "поиск треков",
            onSubmit = {
                focus.clearFocus()
                openTitle = null
                mobile.loadCatalog(CatalogAction.Search)
            },
        )
        if (signedIn) {
            TermText("Аккаунт: подключён", Term.green, fontSize = 12)
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText("Не выполнен вход", Term.muted, Modifier.weight(1f), fontSize = 12)
                TermButton(
                    "Л войти",
                    { openSignIn(provider) },
                    color = accent,
                    enabled = account.busy == null,
                )
            }
        }
        openTitle?.let { title ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .termClickable {
                        openTitle = null
                        mobile.loadCatalog(CatalogAction.Playlists)
                    }
                    .padding(vertical = 6.dp),
            ) {
                TermText("← $title", Term.cyan, fontSize = 12)
            }
        }
        when {
            state.loading -> TermText("загрузка…", Term.muted, Modifier.padding(8.dp), fontSize = 12)
            state.error != null -> TermText(
                state.error.orEmpty(),
                Term.yellow,
                Modifier.padding(8.dp),
                fontSize = 13,
                maxLines = 3,
            )
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (state.playlists.isNotEmpty()) {
                    itemsIndexed(state.playlists, key = { _, playlist -> "p:${playlist.id}" }) { _, playlist ->
                        TermRow(
                            prefix = "▸ ",
                            label = playlist.title,
                            accent = accent,
                            onClick = {
                                openTitle = playlist.title
                                mobile.loadCatalog(CatalogAction.OpenPlaylist, playlist)
                            },
                        )
                    }
                }
                itemsIndexed(state.tracks, key = { _, track -> "t:${track.id}" }) { index, track ->
                    val playing = source != null && playback.current?.let {
                        it.source == source.provider.label && it.uri.lastPathSegment == track.id
                    } == true
                    val duration = durationLabel(track.durationMs)
                    TermRow(
                        prefix = if (playing) "▶ " else "  ",
                        label = trackLine(track.artist, track.title),
                        right = if (track.available) duration else "недоступен · $duration",
                        playing = playing,
                        disabled = !track.available,
                        accent = accent,
                        onClick = if (track.available && source != null) {
                            {
                                val available = state.tracks.filter { it.available }
                                val start = state.tracks.take(index).count { it.available }
                                model.player.playQueue(available.map { it.toQueueTrack(source) }, start)
                            }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
internal fun RadioScreen(model: MainViewModel) {
    val stations by model.mobile.stations.collectAsStateWithLifecycle()
    val playback by model.player.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TermButton("+ станция", { adding = true })
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(stations, key = { _, station -> station.url }) { index, station ->
                val playing = playback.current?.let {
                    it.source == "Радио" && it.uri.toString() == station.url
                } == true
                TermRow(
                    prefix = if (playing) "▶ " else "  ",
                    label = station.name,
                    playing = playing,
                    onClick = { model.player.playQueue(stations.map { it.toQueueTrack() }, index) },
                )
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var link by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        TermDialog(title = "Своя радиостанция", onDismiss = { adding = false }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TermField(value = name, onValueChange = { name = it }, label = "Название")
                TermField(value = link, onValueChange = { link = it }, label = "HTTPS-поток")
                error?.let { TermText(it, Term.yellow, fontSize = 12, maxLines = 2) }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton(
                        "Сохранить",
                        {
                            error = model.mobile.addStation(name, link)
                            if (error == null) adding = false
                        },
                        enabled = name.isNotBlank() && link.isNotBlank(),
                    )
                    TermButton("Отмена", { adding = false }, color = Term.muted)
                }
            }
        }
    }
}
