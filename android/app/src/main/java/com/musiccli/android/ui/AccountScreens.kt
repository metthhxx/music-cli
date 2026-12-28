package com.musiccli.android.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musiccli.android.AccountsState
import com.musiccli.android.AppTheme
import com.musiccli.android.BuildConfig
import com.musiccli.android.MainViewModel
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermInfo
import com.musiccli.android.ui.term.TermMono
import com.musiccli.android.ui.term.TermRow
import com.musiccli.android.ytm.YtmClient
import com.musiccli.android.ytm.YtmSession

@Composable
private fun SectionTitle(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
        BasicText(
            text = text.uppercase(),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = TextStyle(
                color = Term.muted,
                fontFamily = TermMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Term.divider))
    }
}

@Composable
internal fun SettingsScreen(
    model: MainViewModel,
    accounts: AccountsState,
    playback: PlaybackState,
    openSignIn: (AccountProvider) -> Unit,
    openAccounts: () -> Unit,
    openHelp: () -> Unit,
    openImport: () -> Unit,
) {
    val mobile = model.mobile
    val preferences by mobile.preferences.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { SectionTitle("Аккаунты") }
        accounts.error?.let { message ->
            item {
                TermText(message, Term.yellow, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 12, maxLines = 3)
            }
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Все аккаунты",
                right = "›",
                onClick = openAccounts,
            )
        }
        for (provider in AccountProvider.entries) {
            item {
                val connected = provider in accounts.signedIn
                TermRow(
                    prefix = "  ",
                    label = provider.label,
                    right = if (connected) "подключён" else "войти ›",
                    playing = connected,
                    accent = Term.green,
                    onClick = { openSignIn(provider) },
                )
            }
        }
        val playbackIssue = playback.connectionError ?: playback.error
        if (playbackIssue != null) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TermText(playbackIssue, Term.yellow, fontSize = 12, maxLines = 2)
                    TermButton(
                        if (playback.connectionError != null) "Подключиться снова" else "Повторить",
                        { if (playback.connectionError != null) model.player.connect() else model.player.retryTrack() },
                        primary = true,
                    )
                }
            }
        }
        item { SectionTitle("Оформление") }
        item {
            TermRow(
                prefix = "  ",
                label = "Тема · ${preferences.theme.label}",
                right = "›",
                onClick = { mobile.setTheme(preferences.theme.next()) },
            )
        }
        if (preferences.theme == AppTheme.Dynamic && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            item {
                TermInfo(
                    "Динамическая тема требует Android 12+ — используется терминальная.",
                    Term.dim,
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Обложка · ${coverModeLabel(preferences.artCoverMode)}",
                right = "›",
                onClick = { mobile.setArtCoverMode(preferences.artCoverMode.next()) },
            )
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Палитра · ${glyphPaletteLabel(preferences.glyphPalette)}",
                right = "›",
                onClick = { mobile.setGlyphPalette(preferences.glyphPalette.next()) },
            )
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Визуализатор · ${visualizerLabel(preferences.visualizer)}",
                right = "›",
                onClick = { mobile.setVisualizer(preferences.visualizer.next()) },
            )
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Вид плеера · ${preferences.playerView.label}",
                right = "›",
                onClick = { mobile.setPlayerView(preferences.playerView.next()) },
            )
        }
        item { SectionTitle("Плейлисты") }
        item {
            TermRow(
                prefix = "  ",
                label = "Импорт плейлистов",
                right = "›",
                onClick = openImport,
            )
        }
        item { SectionTitle("О программе") }
        item {
            TermInfo(
                "music-cli v${BuildConfig.VERSION_NAME} · Android",
                Term.dim,
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        item {
            TermInfo(
                "Форк noobsera13-hash/music-cli (MIT)",
                Term.dim,
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Справка",
                right = "›",
                onClick = openHelp,
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubeLoginWeb(onCookie: (String) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val cookies = remember { CookieManager.getInstance() }
    var reported by remember { mutableStateOf(false) }
    val view = remember {
        WebView(context).apply {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cookies.setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.isForMainFrame && !allowed(request.url)

                override fun onPageFinished(view: WebView, url: String) {
                    if (Uri.parse(url).host !in setOf("music.youtube.com", "www.youtube.com")) return
                    val header = cookies.getCookie(YtmClient.MUSIC_ORIGIN) ?: return
                    if (!reported && YtmSession.parse(header) != null) {
                        reported = true
                        onCookie(header)
                    }
                }
            }
        }
    }
    DisposableEffect(view) {
        var active = true
        cookies.removeAllCookies {
            if (active) view.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")
        }
        onDispose {
            active = false
            view.stopLoading()
            view.clearHistory()
            view.clearCache(true)
            view.destroy()
            android.webkit.WebStorage.getInstance().deleteAllData()
            cookies.removeAllCookies { cookies.flush() }
        }
    }

    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (view.canGoBack()) view.goBack() else dismiss() }
        Box(Modifier.fillMaxSize().background(Term.bg).padding(8.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton("Закрыть", dismiss)
                    TermText("Вход Google", Term.cyan, fontSize = 14, bold = true)
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Term.surface)
                        .padding(1.dp),
                ) {
                    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(8.dp))
                TermText(
                    "Если Google отклонит встроенный вход, закрой окно и вставь Cookie своей сессии.",
                    Term.muted,
                    Modifier.padding(horizontal = 4.dp),
                    fontSize = 11,
                    maxLines = 3,
                )
            }
        }
    }
}

private fun allowed(uri: Uri): Boolean =
    uri.scheme == "https" && uri.host in setOf(
        "accounts.google.com", "music.youtube.com", "www.youtube.com",
        "consent.youtube.com", "consent.google.com",
    )
