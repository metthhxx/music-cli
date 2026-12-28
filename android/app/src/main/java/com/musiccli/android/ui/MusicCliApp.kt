package com.musiccli.android.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiccli.android.AppTheme
import com.musiccli.android.BuildConfig
import com.musiccli.android.LibraryState
import com.musiccli.android.MainViewModel
import com.musiccli.android.SearchState
import com.musiccli.android.StreamPage
import com.musiccli.android.UiTab
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import com.musiccli.android.ui.term.TermFooter
import com.musiccli.android.ui.term.TermTab
import com.musiccli.android.ui.term.TermTabsRow
import com.musiccli.android.ui.term.TerminalPalette
import com.musiccli.android.ui.term.dynamicTermPalette

@Composable
internal fun MusicCliApp(
    model: MainViewModel,
    tab: UiTab,
    library: LibraryState,
    ytm: SearchState,
    playback: PlaybackState,
    grantAudio: () -> Unit,
    askNotifications: Boolean,
    grantNotifications: () -> Unit,
    dismissNotifications: () -> Unit,
) {
    val accounts by model.mobile.account.collectAsStateWithLifecycle()
    val preferences by model.mobile.preferences.collectAsStateWithLifecycle()
    val message by model.mobile.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = remember(preferences.theme) {
        if (preferences.theme == AppTheme.Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else {
            null
        }
    }
    val palette = remember(preferences.theme, scheme) {
        if (scheme != null) dynamicTermPalette(scheme) else TerminalPalette
    }
    SideEffect { Term.applyPalette(palette) }
    var signIn by remember { mutableStateOf<AccountProvider?>(null) }
    var retryAfterSignIn by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var localSection by rememberSaveable { mutableStateOf(0) }
    val openAccount: (AccountProvider) -> Unit = {
        retryAfterSignIn = false
        signIn = it
    }
    val openImport: () -> Unit = {
        localSection = 1
        model.selectTab(UiTab.Local)
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Term.bg)
            .safeDrawingPadding().imePadding().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val tabs = remember {
            listOf(
                TermTab("1 локальные", "1 Лок"),
                TermTab("2 youtube", "2 YT"),
                TermTab("3 радио", "3 FM"),
                TermTab("4 яндекс", "4 ЯМ"),
                TermTab("5 soundcloud", "5 SC"),
                TermTab("7 vk", "7 VK"),
                TermTab("плеер", "♪"),
                TermTab("настройки", "o"),
            )
        }
        TermTabsRow(
            items = tabs,
            selected = UiTab.entries.indexOf(tab),
            onSelect = { index -> UiTab.entries.getOrNull(index)?.let(model::selectTab) },
        )

        if (askNotifications) {
            TermText("Разреши уведомления плеера.", Term.muted, fontSize = 13, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TermButton("Разрешить", grantNotifications)
                TermButton("Позже", dismissNotifications, color = Term.muted)
            }
        }
        if (playback.connectionError != null) {
            TermText(playback.connectionError, Term.yellow, fontSize = 13, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TermButton("Подключиться снова", model.player::connect)
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                UiTab.Local -> LocalScreen(
                    state = library,
                    model = model,
                    playback = playback,
                    grantAudio = grantAudio,
                    section = localSection,
                    onSectionChange = { localSection = it },
                )
                UiTab.YouTube -> YouTubeScreen(ytm, model, playback)
                UiTab.Radio -> RadioScreen(model)
                UiTab.Yandex -> CatalogScreen(model, StreamPage.Yandex, openSignIn = openAccount)
                UiTab.SoundCloud -> CatalogScreen(model, StreamPage.Soundcloud, openSignIn = openAccount)
                UiTab.Vk -> CatalogScreen(model, StreamPage.Vk, openSignIn = openAccount)
                UiTab.Player -> PlayerScreen(state = playback, model = model, accounts = accounts, openSignIn = {
                    retryAfterSignIn = true
                    signIn = AccountProvider.YouTube
                })
                UiTab.Settings -> SettingsScreen(
                    model = model,
                    accounts = accounts,
                    playback = playback,
                    openSignIn = openAccount,
                    openHelp = { helpOpen = true },
                    openImport = openImport,
                )
            }
        }

        if (tab != UiTab.Player) {
            MiniPlayer(state = playback, player = model.player, openPlayer = { model.selectTab(UiTab.Player) })
        }

        val hints = remember {
            listOf(
                "space" to "пауза",
                "n" to "след",
                "p" to "пред",
                "tab" to "вид",
                "v" to "обложка",
                "g" to "палитра",
                "e" to "визуализатор",
                "z" to "перемешивание",
                "r" to "повтор",
                "?" to "справка",
                "o" to "настройки",
            )
        }
        TermFooter(
            hints = hints,
            onHint = { key ->
                when (key) {
                    "space" -> model.player.togglePlay()
                    "n" -> model.player.next()
                    "p" -> model.player.previous()
                    "tab" -> model.mobile.setPlayerView(preferences.playerView.next())
                    "v" -> model.mobile.setArtCoverMode(preferences.artCoverMode.next())
                    "g" -> model.mobile.setGlyphPalette(preferences.glyphPalette.next())
                    "e" -> model.mobile.setVisualizer(preferences.visualizer.next())
                    "z" -> model.player.toggleShuffle()
                    "r" -> model.player.toggleRepeat()
                    "?" -> helpOpen = true
                    "o" -> model.selectTab(if (tab == UiTab.Settings) UiTab.Local else UiTab.Settings)
                }
            },
            status = message,
            onStatusDismiss = model.mobile::dismissMessage,
            info = "Android · v${BuildConfig.VERSION_NAME}",
        )
    }

    signIn?.let { provider ->
        AccountDialog(
            provider = provider,
            state = accounts,
            mobile = model.mobile,
            afterConnect = {
                signIn = null
                if (retryAfterSignIn) {
                    retryAfterSignIn = false
                    if (provider == AccountProvider.YouTube) model.submitYtmSearch()
                    if (model.player.state.value.current?.source == "YTM") model.player.retryTrack()
                }
            },
            dismiss = {
                retryAfterSignIn = false
                signIn = null
            },
        )
    }

    if (helpOpen) {
        TermDialog(title = "Справка", onDismiss = { helpOpen = false }, border = Term.helpBorder) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TermText("  music-cli — управление", Color.White, bold = true, fontSize = 13)
                val rules = listOf(
                    "1–7 / o" to "вкладки и настройки",
                    "space" to "пауза / продолжить",
                    "-10 +10, ← →" to "перемотка на 10 секунд",
                    "n / p" to "следующий / предыдущий трек",
                    "tab" to "сменить вид плеера",
                    "v / g / e" to "обложка / палитра / визуализатор",
                    "z / r" to "перемешивание / повтор",
                    "/" to "поиск",
                    "o" to "настройки",
                    "?" to "справка",
                    "тап по строке" to "воспроизвести выбранный трек",
                    "тап по кнопкам" to "действия на экране",
                )
                for ((key, text) in rules) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TermText(key, Term.key, Modifier.weight(0.42f), fontSize = 12, bold = true, maxLines = 1)
                        TermText(text, Term.muted, Modifier.weight(0.58f), fontSize = 12, maxLines = 2)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TermButton("Закрыть", { helpOpen = false }, color = Term.muted)
                }
            }
        }
    }
}
