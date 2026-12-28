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
import androidx.compose.runtime.key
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
    var web by remember { mutableStateOf<AccountProvider?>(null) }
    val closeProvider = {
        mobile.cancelAccount()
        provider = null
    }
    val closeAll = {
        mobile.cancelAccount()
        onClose()
    }

    val webProvider = web
    if (webProvider != null) {
        key(webProvider) {
            AccountLoginWeb(
                provider = webProvider,
                onToken = { token ->
                    web = null
                    mobile.signIn(webProvider, token, afterConnect)
                },
                dismiss = { web = null },
            )
        }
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                onWeb = { web = current },
            )
        }
    }
}

@Composable
private fun ProviderList(accounts: AccountsState, onOpen: (AccountProvider) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    onWeb: () -> Unit,
) {
    val accent = providerAccent(provider)
    val busy = accounts.busy != null
    val connected = provider in accounts.signedIn

    if (connected) {
        TermCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TermText("Аккаунт подключён", Term.green, bold = true, fontSize = 14, maxLines = 1)
                TermButton(
                    label = "Выйти",
                    onClick = { mobile.logout(provider) },
                    color = Term.lightRed,
                    enabled = !busy,
                )
            }
        }
        Divider()
        TermText("Сменить аккаунт", Term.muted, bold = true, fontSize = 12, maxLines = 1)
    }

    when (provider) {
        AccountProvider.Vk -> VkLogin(accounts, mobile, accent, afterConnect, onWeb)
        AccountProvider.Soundcloud -> SoundCloudLogin(accounts, mobile, accent, afterConnect, onWeb)
        AccountProvider.YouTube -> YouTubeLogin(accounts, mobile, accent, afterConnect, onWeb)
        AccountProvider.Yandex -> YandexLogin(accounts, mobile, accent, afterConnect, onWeb)
    }
}

@Composable
private fun AccountStatus(accounts: AccountsState) {
    if (accounts.busy != null) {
        TermText("проверяю…", Term.cyan, fontSize = 12, maxLines = 1)
    }
    accounts.error?.let {
        TermText(it, Term.yellow, fontSize = 12, maxLines = 4)
    }
}

@Composable
private fun AccountActionButton(
    label: String,
    accent: Color,
    busy: Boolean,
    onClick: () -> Unit,
) {
    TermButton(
        label = label,
        onClick = onClick,
        color = accent,
        enabled = !busy,
        primary = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ManualLogin(
    accent: Color,
    busy: Boolean,
    toggleLabel: String,
    fieldLabel: String,
    placeholder: String = "",
    password: Boolean = true,
    submitLabel: String = "Войти",
    onSubmit: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var credential by remember { mutableStateOf("") }
    TermButton(
        label = if (open) "− $toggleLabel" else "+ $toggleLabel",
        onClick = { open = !open },
        color = Term.muted,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    if (open) {
        TermField(
            value = credential,
            onValueChange = { credential = it.take(24_000) },
            label = fieldLabel,
            enabled = !busy,
            password = password,
            placeholder = placeholder,
        )
        TermButton(
            label = submitLabel,
            onClick = { onSubmit(credential) },
            color = accent,
            enabled = !busy && credential.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VkLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    onWeb: () -> Unit,
) {
    val busy = accounts.busy != null
    AccountActionButton("Войти через VK", accent, busy, onWeb)
    TermText(
        "Откроется страница VK — после входа аккаунт подключится сам.",
        Term.muted,
        fontSize = 12,
        maxLines = 3,
    )
    AccountStatus(accounts)
    ManualLogin(
        accent = accent,
        busy = busy,
        toggleLabel = "вставить URL вручную",
        fieldLabel = "URL из blank.html или токен",
        placeholder = "https://oauth.vk.com/blank.html#access_token=…",
        password = false,
        onSubmit = { mobile.signIn(AccountProvider.Vk, extractAccessToken(it), afterConnect) },
    )
}

@Composable
private fun SoundCloudLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    onWeb: () -> Unit,
) {
    val busy = accounts.busy != null
    AccountActionButton("Войти через SoundCloud", accent, busy, onWeb)
    TermText(
        "Нажми “Войти через SoundCloud” — откроется страница входа SoundCloud; после входа аккаунт подключится сам.",
        Term.muted,
        fontSize = 12,
        maxLines = 4,
    )
    AccountStatus(accounts)
    ManualLogin(
        accent = accent,
        busy = busy,
        toggleLabel = "вставить токен вручную",
        fieldLabel = "oauth_token",
        password = true,
        onSubmit = { mobile.signIn(AccountProvider.Soundcloud, it, afterConnect) },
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
    AccountActionButton("Войти через Google", accent, busy, onWeb)
    TermText(
        "Откроется страница входа Google — после входа аккаунт подключится сам.",
        Term.muted,
        fontSize = 12,
        maxLines = 3,
    )
    AccountStatus(accounts)
    ManualLogin(
        accent = accent,
        busy = busy,
        toggleLabel = "вставить вручную",
        fieldLabel = "Cookie music.youtube.com",
        placeholder = "заголовок Cookie",
        password = true,
        onSubmit = { mobile.signIn(AccountProvider.YouTube, it, afterConnect) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YandexLogin(
    accounts: AccountsState,
    mobile: com.musiccli.android.MobileFeatures,
    accent: Color,
    afterConnect: () -> Unit,
    onWeb: () -> Unit,
) {
    val busy = accounts.busy != null
    val browser = LocalUriHandler.current
    var open by remember { mutableStateOf(false) }
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    val code = accounts.deviceCode

    AccountActionButton("Войти через Яндекс", accent, busy, onWeb)
    TermText(
        "Откроется страница входа Яндекс — после входа аккаунт подключится сам.",
        Term.muted,
        fontSize = 12,
        maxLines = 3,
    )
    AccountStatus(accounts)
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
    TermButton(
        label = if (open) "− другой способ входа" else "+ другой способ входа",
        onClick = { open = !open },
        color = Term.muted,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    if (open) {
        TermText(
            "Для входа по коду нужны Client ID и секрет своего приложения Яндекс OAuth с доступом к Музыке.",
            Term.muted,
            fontSize = 12,
            maxLines = 4,
        )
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
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
