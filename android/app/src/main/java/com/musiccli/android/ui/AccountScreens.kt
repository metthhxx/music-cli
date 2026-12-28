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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.musiccli.android.MobileFeatures
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.playback.PlaybackState
import com.musiccli.android.accounts.YandexDeviceLogin
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermDialog
import com.musiccli.android.ui.term.TermInfo
import com.musiccli.android.ui.term.TermMono
import com.musiccli.android.ui.term.TermRow
import com.musiccli.android.ytm.YtmClient
import com.musiccli.android.ytm.YtmSession

@Composable
internal fun TermField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    password: Boolean = false,
    placeholder: String = "",
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (label.isNotEmpty()) {
            BasicText(
                text = label,
                style = TextStyle(color = Term.muted, fontFamily = TermMono, fontSize = 11.sp),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .background(Term.bg)
                .border(1.dp, if (enabled) Term.border else Term.far)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = if (enabled) Term.text else Term.dim,
                fontFamily = TermMono,
                fontSize = 13.sp,
            ),
            cursorBrush = SolidColor(Term.cyan),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        BasicText(
                            text = placeholder,
                            style = TextStyle(color = Term.auxDim, fontFamily = TermMono, fontSize = 13.sp),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
        style = TextStyle(color = Color.White, fontFamily = TermMono, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
}

@Composable
internal fun SettingsScreen(
    model: MainViewModel,
    accounts: AccountsState,
    playback: PlaybackState,
    openSignIn: (AccountProvider) -> Unit,
    openHelp: () -> Unit,
    openImport: () -> Unit,
) {
    val mobile = model.mobile
    val preferences by mobile.preferences.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { SectionTitle("Аккаунты") }
        accounts.error?.let { message ->
            item {
                TermText(message, Term.yellow, Modifier.padding(horizontal = 6.dp, vertical = 4.dp), fontSize = 12, maxLines = 3)
            }
        }
        for (provider in AccountProvider.entries) {
            item {
                val connected = provider in accounts.signedIn
                TermRow(
                    prefix = "  ",
                    label = "${provider.label} · ${if (connected) "подключён" else "не выполнен вход"}",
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
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TermText(playbackIssue, Term.yellow, fontSize = 12, maxLines = 2)
                    TermButton(
                        if (playback.connectionError != null) "Подключиться снова" else "Повторить",
                        { if (playback.connectionError != null) model.player.connect() else model.player.retryTrack() },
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
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
                right = "F7",
                onClick = openImport,
            )
        }
        item { SectionTitle("О программе") }
        item {
            TermInfo(
                "music-cli v${BuildConfig.VERSION_NAME} · Android",
                Term.dim,
                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        item {
            TermInfo(
                "Форк noobsera13-hash/music-cli (MIT)",
                Term.dim,
                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        item {
            TermRow(
                prefix = "  ",
                label = "Справка (?)",
                right = "?",
                onClick = openHelp,
            )
        }
    }
}

@Composable
internal fun AccountDialog(
    provider: AccountProvider,
    state: AccountsState,
    mobile: MobileFeatures,
    afterConnect: () -> Unit,
    dismiss: () -> Unit,
) {
    var credential by remember(provider) { mutableStateOf("") }
    var web by remember(provider) { mutableStateOf(false) }
    var device by remember(provider) { mutableStateOf(false) }
    var id by remember(provider) { mutableStateOf("") }
    var secret by remember(provider) { mutableStateOf("") }
    val browser = LocalUriHandler.current
    val isYouTube = provider == AccountProvider.YouTube
    val busy = state.busy != null
    val progress = state.busy == provider
    val code = state.deviceCode
    val connected = provider in state.signedIn
    val border = when (provider) {
        AccountProvider.YouTube -> Term.ytmAccent
        AccountProvider.Yandex -> Term.yellow
        AccountProvider.Vk -> Term.vkBlue
        AccountProvider.Soundcloud -> Term.scAccent
    }
    if (web) {
        YouTubeLoginWeb(onCookie = { cookies ->
            credential = cookies
            web = false
            mobile.signIn(provider, cookies, afterConnect)
        }, dismiss = { web = false })
        return
    }

    TermDialog(
        title = "Вход · ${provider.label}",
        onDismiss = {
            mobile.cancelAccount()
            dismiss()
        },
        border = border,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (connected) {
                TermText("Аккаунт подключён", Term.green, fontSize = 12)
            }
            if (device && code != null) {
                TermText("Введи этот код на странице Яндекс ID.", Term.muted, fontSize = 12, maxLines = 2)
                SelectionContainer {
                    TermText(code, Term.green, bold = true, fontSize = 24, maxLines = 1)
                }
                TermText(YandexDeviceLogin.VERIFY_URL, Term.cyan, fontSize = 12, maxLines = 1)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton("Открыть Яндекс ID", { browser.openUri(YandexDeviceLogin.VERIFY_URL) })
                    if (progress) TermButton("Отмена", { mobile.cancelAccount() }, color = Term.muted)
                }
            } else if (device) {
                TermText(
                    "Нужны Client ID и секрет твоего приложения Яндекс OAuth с доступом к Музыке.",
                    Term.muted,
                    fontSize = 12,
                    maxLines = 3,
                )
                TermField(id, { id = it }, "Client ID", enabled = !busy)
                TermField(secret, { secret = it }, "Секрет клиента", enabled = !busy, password = true)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton(
                        "Получить код",
                        { mobile.yandexDeviceLogin(id, secret, afterConnect) },
                        enabled = !busy && id.isNotBlank() && secret.isNotBlank(),
                    )
                    TermButton("Вставить токен", { device = false }, enabled = !busy, color = Term.muted)
                }
            } else {
                val hint = when (provider) {
                    AccountProvider.Vk -> "Вставь URL из blank.html#access_token=… или сам токен"
                    AccountProvider.Soundcloud -> "Вставь oauth_token из cookie soundcloud.com"
                    AccountProvider.YouTube -> "Можно вставить заголовок Cookie своей сессии music.youtube.com."
                    AccountProvider.Yandex -> "Вставь токен Яндекс OAuth с доступом к Музыке."
                }
                if (isYouTube) {
                    TermButton("Открыть вход Google", { web = true }, enabled = !busy)
                }
                TermText(hint, Term.muted, fontSize = 12, maxLines = 3)
                TermField(
                    value = credential,
                    onValueChange = { credential = it.take(24_000) },
                    label = if (isYouTube) "Cookie" else "Токен",
                    enabled = !busy,
                    password = true,
                    placeholder = if (isYouTube) "заголовок Cookie" else "токен",
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton(
                        "Войти",
                        { mobile.signIn(provider, credential, afterConnect) },
                        enabled = !busy && credential.isNotBlank(),
                    )
                    if (provider == AccountProvider.Yandex) {
                        TermButton(
                            "Войти по коду устройства",
                            { device = true },
                            enabled = !busy,
                            color = Term.muted,
                        )
                    }
                }
            }
            if (progress) {
                TermText(
                    if (code == null) "проверяю…" else "жду подтверждения…",
                    Term.cyan,
                    fontSize = 12,
                )
            }
            state.error?.let { TermText(it, Term.yellow, fontSize = 12, maxLines = 3) }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (connected) {
                    TermButton(
                        "Выйти",
                        { mobile.logout(provider) },
                        enabled = state.busy == null,
                        color = Term.lightRed,
                    )
                }
                TermButton(
                    if (isYouTube && !connected) "Гостевой режим" else "Закрыть",
                    {
                        mobile.cancelAccount()
                        dismiss()
                    },
                    color = Term.muted,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeLoginWeb(onCookie: (String) -> Unit, dismiss: () -> Unit) {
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
                    TermButton("Закрыть", dismiss, color = Term.muted)
                    TermText("Вход Google", Term.cyan, fontSize = 13, bold = true)
                }
                AndroidView(factory = { view }, modifier = Modifier.weight(1f).fillMaxWidth())
                TermText(
                    "Если Google отклонит встроенный вход, закрой окно и вставь Cookie своей сессии.",
                    Term.muted,
                    Modifier.padding(8.dp),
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
