package com.musiccli.android.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.musiccli.android.ui.term.TermAction
import com.musiccli.android.ui.term.TermActions
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import com.musiccli.android.ui.term.TermRadius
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
    var accountsOpen by remember { mutableStateOf(false) }
    var accountsInitial by remember { mutableStateOf<AccountProvider?>(null) }
    var retryAfterSignIn by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var localSection by rememberSaveable { mutableStateOf(0) }
    val openAccount: (AccountProvider?) -> Unit = {
        retryAfterSignIn = false
        accountsInitial = it
        accountsOpen = true
    }
    val openImport: () -> Unit = {
        localSection = 1
        model.selectTab(UiTab.Local)
    }

    if (accountsOpen) {
        AccountsScreen(
            model = model,
            accounts = accounts,
            initial = accountsInitial,
            onClose = {
                retryAfterSignIn = false
                accountsOpen = false
                accountsInitial = null
            },
            afterConnect = {
                val provider = accountsInitial
                accountsOpen = false
                accountsInitial = null
                if (retryAfterSignIn) {
                    retryAfterSignIn = false
                    if (provider == AccountProvider.YouTube) model.submitYtmSearch()
                    if (model.player.state.value.current?.source == "YTM") model.player.retryTrack()
                }
            },
        )
    } else Column(
        modifier = Modifier.fillMaxSize().background(Term.bg)
            .safeDrawingPadding().imePadding().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Term.surface, RoundedCornerShape(TermRadius.md))
                    .border(1.dp, Term.border, RoundedCornerShape(TermRadius.md))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText("Разреши уведомления плеера.", Term.muted, fontSize = 13, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TermButton("Разрешить", grantNotifications, primary = true)
                    TermButton("Позже", dismissNotifications)
                }
            }
        }
        if (playback.connectionError != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Term.surface, RoundedCornerShape(TermRadius.md))
                    .border(1.dp, Term.yellow, RoundedCornerShape(TermRadius.md))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TermText(playback.connectionError, Term.yellow, fontSize = 13, maxLines = 2)
                TermButton("Подключиться снова", model.player::connect, primary = true)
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
                UiTab.Yandex -> CatalogScreen(model, StreamPage.Yandex, openSignIn = { openAccount(it) })
                UiTab.SoundCloud -> CatalogScreen(model, StreamPage.Soundcloud, openSignIn = { openAccount(it) })
                UiTab.Vk -> CatalogScreen(model, StreamPage.Vk, openSignIn = { openAccount(it) })
                UiTab.Player -> PlayerScreen(state = playback, model = model, accounts = accounts, openSignIn = {
                    retryAfterSignIn = true
                    accountsInitial = AccountProvider.YouTube
                    accountsOpen = true
                })
                UiTab.Settings -> SettingsScreen(
                    model = model,
                    accounts = accounts,
                    playback = playback,
                    openSignIn = { openAccount(it) },
                    openAccounts = { openAccount(null) },
                    openHelp = { helpOpen = true },
                    openImport = openImport,
                )
            }
        }

        if (tab != UiTab.Player) {
            MiniPlayer(state = playback, player = model.player, openPlayer = { model.selectTab(UiTab.Player) })
        }

        val actions = if (tab == UiTab.Player) {
            listOf(
                TermAction("вид", { model.mobile.setPlayerView(preferences.playerView.next()) }),
                TermAction("обложка", { model.mobile.setArtCoverMode(preferences.artCoverMode.next()) }),
                TermAction("палитра", { model.mobile.setGlyphPalette(preferences.glyphPalette.next()) }),
                TermAction("визуализатор", { model.mobile.setVisualizer(preferences.visualizer.next()) }),
                TermAction("справка", { helpOpen = true }),
            )
        } else {
            buildList {
                add(TermAction(if (playback.showPause) "пауза" else "плей", { model.player.togglePlay() }))
                add(TermAction("пред", { model.player.previous() }))
                add(TermAction("след", { model.player.next() }))
                add(TermAction("справка", { helpOpen = true }))
                if (tab == UiTab.Settings) {
                    add(TermAction("локальные", { model.selectTab(UiTab.Local) }))
                } else {
                    add(TermAction("настройки", { model.selectTab(UiTab.Settings) }))
                }
            }
        }
        TermActions(
            actions = actions,
            status = message,
            onStatusDismiss = model.mobile::dismissMessage,
            info = "Android · v${BuildConfig.VERSION_NAME}",
        )
    }

    if (helpOpen) {
        TermDialog(
            title = "Справка",
            onDismiss = { helpOpen = false },
            border = Term.border,
            buttons = {
                TermButton("Закрыть", { helpOpen = false }, primary = true, modifier = Modifier.fillMaxWidth())
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TermText("music-cli — управление", Term.text, bold = true, fontSize = 13)
                val rules = listOf(
                    "вкладки" to "верхняя строка табов",
                    "пауза" to "кнопка в нижней панели / центр плеера",
                    "−10 / +10" to "перемотка на 10 секунд (кнопки или таймлайн)",
                    "пред / след" to "переключение треков",
                    "вид / обложка" to "карточки режимов в плеере",
                    "палитра / визуализатор" to "карточки режимов в плеере",
                    "перемешивание / повтор" to "чипы под транспортом",
                    "поиск" to "поле поиска на вкладке",
                    "настройки" to "кнопка в нижней панели",
                    "справка" to "эта страница",
                )
                for ((key, text) in rules) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TermText(key, Term.key, Modifier.weight(0.42f), fontSize = 12, bold = true, maxLines = 1)
                        TermText(text, Term.muted, Modifier.weight(0.58f), fontSize = 12, maxLines = 2)
                    }
                }
            }
        }
    }
}
