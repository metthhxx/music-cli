package com.musiccli.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.musiccli.android.AccountsState
import com.musiccli.android.MainViewModel
import com.musiccli.android.accounts.AccountProvider
import com.musiccli.android.accounts.YandexDeviceLogin
import com.musiccli.android.ui.term.Term
import com.musiccli.android.ui.term.TermButton
import com.musiccli.android.ui.term.TermCard
import com.musiccli.android.ui.term.TermField

private const val VK_AUTH_URL =
    "https://oauth.vk.com/authorize?client_id=2685278&display=mobile" +
        "&redirect_uri=https://oauth.vk.com/blank.html&scope=audio,offline&response_type=token&v=5.131"

private fun providerAccent(provider: AccountProvider): Color = when (provider) {
    AccountProvider.YouTube -> Term.ytmAccent
    AccountProvider.Yandex -> Term.yellow
    AccountProvider.Vk -> Term.vkBlue
    AccountProvider.Soundcloud -> Term.scAccent
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Term.divider))
}

@Composable
internal fun AccountsScreen(
    model: MainViewModel,
    accounts: AccountsState,
    initial: AccountProvider?,
    onClose: () -> Unit,
    afterConnect: () -> Unit,
) {
    val mobile = model.mobile
    var provider by remember { mutableStateOf(initial) }
    var web by remember { mutableStateOf(false) }
    val closeProvider = {
        mobile.cancelAccount()
        provider = null
    }
    val closeAll = {
        mobile.cancelAccount()
        onClose()
    }

    if (web) {
        YouTubeLoginWeb(
            onCookie = { cookies ->
                web = false
                mobile.signIn(AccountProvider.YouTube, cookies, afterConnect)
            },
            dismiss = { web = false },
        )
        return
    }

    BackHandler { if (provider != null) closeProvider() else closeAll() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Term.bg)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TermButton(
            label = if (provider == null) "← Аккаунты" else "← Все аккаунты",
            onClick = { if (provider != null) closeProvider() else closeAll() },
            color = Term.muted,
            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
        )
        TermText(
            text = provider?.label ?: "Аккаунты",
            color = provider?.let(::providerAccent) ?: Term.text,
            bold = true,
            fontSize = 20,
            maxLines = 2,
        )
        val current = provider
        if (current == null) {
            ProviderList(accounts = accounts, onOpen = { provider = it })
        } else {
            ServicePage(
                provider = current,
                accounts = accounts,
                mobile = mobile,
                afterConnect = afterConnect,
                onYouTubeWeb = { web = true },
            )
        }
    }
}

@Composable
private fun ProviderList(accounts: AccountsState, onOpen: (AccountProvider) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (item in AccountProvider.entries) {
            val connected = item in accounts.signedIn
            TermCard(
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp),
                onClick = { onOpen(item) },
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TermText(item.label, Term.text, bold = true, fontSize = 15, maxLines = 1)
                        TermText(
                            text = if (connected) "подключён" else "не выполнен вход",
                            color = if (connected) Term.green else Term.muted,
                            fontSize = 12,
                            maxLines = 1,
                        )
                    }
                    TermText("›", Term.dim, fontSize = 20, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServicePage(
    provider: AccountProvider,
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    afterConnect: () -> Unit,
    onYouTubeWeb: () -> Unit,
) {
    val browser = LocalUriHandler.current
    val accent = providerAccent(provider)
    val busy = accounts.busy != null
    val connected = provider in accounts.signedIn

    if (connected) {
        TermCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TermText("Аккаунт подключён", Term.green, bold = true, fontSize = 14, maxLines = 1)
                TermButton(
                    label = "Выйти",
                    onClick = { mobile.logout(provider) },
                    color = Term.lightRed,
                    enabled = !busy,
                )
            }
        }
    }
    if (busy) {
        TermText("проверяю…", Term.cyan, fontSize = 12, maxLines = 1)
    }
    accounts.error?.let {
        TermText(it, Term.yellow, fontSize = 12, maxLines = 4)
    }
    if (connected) {
        Divider()
        TermText("Сменить аккаунт", Term.muted, bold = true, fontSize = 12, maxLines = 1)
    }

    when (provider) {
        AccountProvider.Vk -> VkLogin(accounts, mobile, accent, afterConnect, browser)
        AccountProvider.Soundcloud -> SoundCloudLogin(accounts, mobile, accent, afterConnect, browser)
        AccountProvider.YouTube -> YouTubeLogin(
            accounts = accounts,
            mobile = mobile,
            accent = accent,
            afterConnect = afterConnect,
            onWeb = onYouTubeWeb,
        )
        AccountProvider.Yandex -> YandexLogin(accounts, mobile, accent, afterConnect, browser)
    }
}

@Composable
private fun VkLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    browser: androidx.compose.ui.platform.UriHandler,
) {
    val busy = accounts.busy != null
    var credential by remember { mutableStateOf("") }
    TermText(
        "1. Открой страницу входа VK.\n" +
            "2. Разреши доступ.\n" +
            "3. Скопируй адрес из строки браузера (начинается с https://oauth.vk.com/blank.html#access_token=…) или сам токен и вставь сюда.",
        Term.muted,
        fontSize = 13,
        maxLines = 8,
    )
    TermButton(
        label = "Открыть страницу входа VK",
        onClick = { browser.openUri(VK_AUTH_URL) },
        color = accent,
        enabled = !busy,
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
    TermField(
        value = credential,
        onValueChange = { credential = it.take(24_000) },
        label = "URL из blank.html или токен",
        enabled = !busy,
        placeholder = "https://oauth.vk.com/blank.html#access_token=…",
    )
    TermButton(
        label = "Войти",
        onClick = { mobile.signIn(AccountProvider.Vk, credential, afterConnect) },
        color = accent,
        enabled = !busy && credential.isNotBlank(),
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SoundCloudLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    browser: androidx.compose.ui.platform.UriHandler,
) {
    val busy = accounts.busy != null
    var credential by remember { mutableStateOf("") }
    TermText(
        "1. Открой soundcloud.com и войди.\n" +
            "2. DevTools (F12) → Application → Cookies → soundcloud.com → oauth_token.\n" +
            "3. Скопируй значение и вставь сюда.",
        Term.muted,
        fontSize = 13,
        maxLines = 8,
    )
    TermButton(
        label = "Открыть SoundCloud",
        onClick = { browser.openUri("https://soundcloud.com/") },
        color = accent,
        enabled = !busy,
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
    TermField(
        value = credential,
        onValueChange = { credential = it.take(24_000) },
        label = "oauth_token",
        enabled = !busy,
        password = true,
    )
    TermButton(
        label = "Войти",
        onClick = { mobile.signIn(AccountProvider.Soundcloud, credential, afterConnect) },
        color = accent,
        enabled = !busy && credential.isNotBlank(),
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun YouTubeLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    onWeb: () -> Unit,
) {
    val busy = accounts.busy != null
    var credential by remember { mutableStateOf("") }
    TermButton(
        label = "Войти через Google",
        onClick = onWeb,
        color = accent,
        enabled = !busy,
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Divider()
    TermText("или вставь Cookie вручную", Term.muted, fontSize = 12, maxLines = 1)
    TermField(
        value = credential,
        onValueChange = { credential = it.take(24_000) },
        label = "Cookie music.youtube.com",
        enabled = !busy,
        password = true,
        placeholder = "заголовок Cookie",
    )
    TermButton(
        label = "Войти",
        onClick = { mobile.signIn(AccountProvider.YouTube, credential, afterConnect) },
        color = accent,
        enabled = !busy && credential.isNotBlank(),
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YandexLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    browser: androidx.compose.ui.platform.UriHandler,
) {
    val busy = accounts.busy != null
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    val code = accounts.deviceCode
    TermText(
        "Для входа по коду нужны Client ID и секрет своего приложения Яндекс OAuth с доступом к Музыке.",
        Term.muted,
        fontSize = 12,
        maxLines = 4,
    )
    if (code != null) {
        TermCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TermText("Код для входа", Term.muted, fontSize = 12, maxLines = 1)
                SelectionContainer {
                    TermText(code, Term.green, bold = true, fontSize = 24, maxLines = 1)
                }
                TermText(
                    "Введи код на oauth.yandex.ru/device",
                    Term.muted,
                    fontSize = 12,
                    maxLines = 2,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TermButton(
                        label = "Открыть Яндекс ID",
                        onClick = { browser.openUri(YandexDeviceLogin.VERIFY_URL) },
                        color = accent,
                        primary = true,
                    )
                    TermButton("Отмена", { mobile.cancelAccount() })
                }
            }
        }
    }
    TermField(
        value = id,
        onValueChange = { id = it },
        label = "Client ID",
        enabled = !busy,
    )
    TermField(
        value = secret,
        onValueChange = { secret = it },
        label = "Client secret",
        enabled = !busy,
        password = true,
    )
    if (code == null) {
        TermButton(
            label = "Получить код",
            onClick = { mobile.yandexDeviceLogin(id, secret, afterConnect) },
            color = accent,
            enabled = !busy && id.isNotBlank() && secret.isNotBlank(),
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Divider()
    TermText("или войти по токену", Term.muted, fontSize = 12, maxLines = 1)
    TermField(
        value = token,
        onValueChange = { token = it.take(24_000) },
        label = "Токен Яндекс OAuth",
        enabled = !busy,
        password = true,
    )
    TermButton(
        label = "Войти по токену",
        onClick = { mobile.signIn(AccountProvider.Yandex, token, afterConnect) },
        color = accent,
        enabled = !busy && token.isNotBlank(),
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
