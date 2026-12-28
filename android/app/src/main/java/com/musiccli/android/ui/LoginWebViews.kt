package com.musiccli.android.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ytm.YtmClient
import com.musiccli.android.ytm.YtmSession
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal const val VK_AUTH_URL =
    "https://oauth.vk.com/authorize?client_id=2685278&display=mobile" +
        "&redirect_uri=https://oauth.vk.com/blank.html&scope=audio,offline&response_type=token&v=5.131"

internal const val YANDEX_AUTH_URL =
    "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"

internal const val SOUNDCLOUD_SIGNIN_URL = "https://soundcloud.com/signin"

internal const val YOUTUBE_START_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private val ACCESS_TOKEN_RE = Regex("""(?:^|[#?&])access_token=([^&#\s]+)""")

private fun urlDecode(raw: String): String =
    if ('%' in raw) {
        runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)
    } else raw

internal fun tokenFromUrl(url: String, pattern: Regex = ACCESS_TOKEN_RE): String? {
    val raw = pattern.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
    return urlDecode(raw).takeIf { it.isNotBlank() }
}

/** Extracts access_token from a pasted VK URL or returns the raw token. */
internal fun extractAccessToken(input: String): String {
    val trimmed = input.trim()
    return tokenFromUrl(trimmed) ?: trimmed
}

internal fun parseCookieValue(header: String, name: String): String? {
    for (part in header.split(';')) {
        val index = part.indexOf('=')
        if (index <= 0) continue
        if (part.substring(0, index).trim() != name) continue
        val raw = part.substring(index + 1).trim()
        return urlDecode(raw).takeIf { it.isNotBlank() }
    }
    return null
}

private fun hostAllowed(uri: Uri, vararg domains: String): Boolean {
    val scheme = uri.scheme?.lowercase()
    if (scheme != "https" && scheme != "http") return false
    val host = uri.host?.lowercase() ?: return false
    return domains.any { host == it || host.endsWith(".$it") }
}

private fun youTubeHost(uri: Uri): Boolean = hostAllowed(
    uri,
    "accounts.google.com", "music.youtube.com", "www.youtube.com",
    "consent.youtube.com", "consent.google.com",
)

private fun soundCloudHost(uri: Uri): Boolean = hostAllowed(uri, "soundcloud.com", "accounts.google.com")

private fun vkHost(uri: Uri): Boolean = hostAllowed(uri, "vk.com", "vk.ru")

private fun yandexHost(uri: Uri): Boolean = hostAllowed(uri, "yandex.ru", "yandex.com", "ya.ru")

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebLoginDialog(
    title: String,
    startUrl: String,
    hostFilter: (Uri) -> Boolean,
    onToken: (String) -> Unit,
    onClose: () -> Unit,
    cookieOrigin: String? = null,
    cookieName: String? = null,
    cookieReader: ((CookieManager) -> String?)? = null,
    urlTokenPattern: Regex? = null,
    hint: String = "",
) {
    val context = LocalContext.current
    val cookies = remember { CookieManager.getInstance() }
    val done = remember { AtomicBoolean(false) }
    val onTokenState = rememberUpdatedState(onToken)
    val onCloseState = rememberUpdatedState(onClose)

    fun readCookieToken(): String? {
        cookieReader?.let { return it(cookies) }
        if (cookieOrigin == null || cookieName == null) return null
        val header = cookies.getCookie(cookieOrigin) ?: return null
        return parseCookieValue(header, cookieName)
    }

    fun report(target: WebView, token: String) {
        if (done.compareAndSet(false, true)) {
            target.stopLoading()
            onTokenState.value(token)
        }
    }

    fun handleUrl(target: WebView, url: String): Boolean {
        val token = urlTokenPattern?.let { tokenFromUrl(url, it) } ?: return false
        report(target, token)
        return true
    }

    val view = remember {
        WebView(context).apply {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (handleUrl(view, request.url.toString())) return true
                    if (!request.isForMainFrame) return false
                    return !hostFilter(request.url)
                }

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (handleUrl(view, url)) return true
                    return !hostFilter(Uri.parse(url))
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    if (done.get()) return
                    if (url != null) handleUrl(view, url)
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    if (done.get()) return
                    if (url != null) handleUrl(view, url)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (done.get()) return
                    if (handleUrl(view, url)) return
                    val token = readCookieToken() ?: return
                    report(view, token)
                }
            }
        }
    }

    val watchCookies = cookieOrigin != null || cookieReader != null
    LaunchedEffect(view, watchCookies) {
        if (!watchCookies) return@LaunchedEffect
        while (isActive && !done.get()) {
            readCookieToken()?.let { report(view, it) }
            delay(600)
        }
    }

    DisposableEffect(view) {
        var active = true
        cookies.setAcceptCookie(true)
        cookies.removeAllCookies {
            if (active) view.loadUrl(startUrl)
        }
        onDispose {
            active = false
            view.stopLoading()
            view.webViewClient = WebViewClient()
            view.clearHistory()
            view.clearCache(true)
            view.destroy()
            WebStorage.getInstance().deleteAllData()
            cookies.removeAllCookies { cookies.flush() }
        }
    }

    Dialog(onDismissRequest = { onCloseState.value() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (view.canGoBack()) view.goBack() else onCloseState.value() }
        Box(Modifier.fillMaxSize().background(Term.bg).padding(8.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TermButton("Закрыть", { onCloseState.value() })
                    TermText(title, Term.cyan, fontSize = 14, bold = true)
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
                if (hint.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    TermText(
                        hint,
                        Term.muted,
                        Modifier.padding(horizontal = 4.dp),
                        fontSize = 11,
                        maxLines = 3,
                    )
                }
            }
        }
    }
}

@Composable
internal fun YouTubeLoginWeb(onCookie: (String) -> Unit, dismiss: () -> Unit) {
    WebLoginDialog(
        title = "Вход Google",
        startUrl = YOUTUBE_START_URL,
        hostFilter = ::youTubeHost,
        onToken = onCookie,
        onClose = dismiss,
        cookieReader = { cookies ->
            cookies.getCookie(YtmClient.MUSIC_ORIGIN)?.let(YtmSession::parse)?.cookieHeader()
        },
        hint = "Если Google отклонит встроенный вход, закрой окно и вставь Cookie своей сессии.",
    )
}

@Composable
internal fun AccountLoginWeb(
    provider: AccountProvider,
    onToken: (String) -> Unit,
    dismiss: () -> Unit,
) {
    when (provider) {
        AccountProvider.YouTube -> YouTubeLoginWeb(onCookie = onToken, dismiss = dismiss)
        AccountProvider.Soundcloud -> WebLoginDialog(
            title = "Вход SoundCloud",
            startUrl = SOUNDCLOUD_SIGNIN_URL,
            hostFilter = ::soundCloudHost,
            onToken = onToken,
            onClose = dismiss,
            cookieOrigin = "https://soundcloud.com",
            cookieName = "oauth_token",
            hint = "После входа окно закроется автоматически.",
        )
        AccountProvider.Vk -> WebLoginDialog(
            title = "Вход VK",
            startUrl = VK_AUTH_URL,
            hostFilter = ::vkHost,
            onToken = onToken,
            onClose = dismiss,
            urlTokenPattern = ACCESS_TOKEN_RE,
            hint = "Если VK покажет капчу или 2FA, пройди её на странице.",
        )
        AccountProvider.Yandex -> WebLoginDialog(
            title = "Вход Яндекс",
            startUrl = YANDEX_AUTH_URL,
            hostFilter = ::yandexHost,
            onToken = onToken,
            onClose = dismiss,
            urlTokenPattern = ACCESS_TOKEN_RE,
            hint = "Если Яндекс покажет ошибку, она останется на странице.",
        )
    }
}
