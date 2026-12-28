package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.coffeedial.auth.AuthProvider
import com.coffeedial.auth.AuthRepository
import com.coffeedial.domain.AssistantLinks
import com.coffeedial.auth.AuthState
import com.coffeedial.auth.InMemoryAuthRepository
import com.coffeedial.auth.User
import com.coffeedial.domain.AppLanguage
import com.coffeedial.domain.ThemeMode
import com.coffeedial.sync.SyncEngine
import com.coffeedial.sync.SyncState
import com.coffeedial.ui.CoffeeButton as Button
import com.coffeedial.ui.CoffeeCard as Card
import com.coffeedial.ui.CoffeeOutlinedButton as OutlinedButton
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun AccountScreen(
    authRepository: AuthRepository,
    syncEngine: SyncEngine? = null,
    onAdmin: () -> Unit = {},
    onBackup: (() -> Unit)? = null,
    onConflicts: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeMode: (ThemeMode) -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    onAppLanguage: (AppLanguage) -> Unit = {}
) {
    val strings = LocalStrings.current
    val state by authRepository.state.collectAsState()
    val scope = rememberCoroutineScope()
    val adminAllowed = remember(state) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(state) {
        if (state is AuthState.LoggedIn) {
            try {
                adminAllowed.value = com.coffeedial.admin.AdminClient(authRepository).allowed()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                adminAllowed.value = false
            }
        }
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            bottom = LocalNavigationSpace.current
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (onBackup != null) {
            item {
                CoffeeTextButton(onClick = onBackup) {
                    Text(strings.backupExportImportText)
                }
            }
        }
        item {
            Text(strings.myAccount, style = MaterialTheme.typography.headlineSmall)
        }

        when (val current = state) {
            is AuthState.LoggedOut, is AuthState.Error -> {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                strings.optionalAccessTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                strings.optionalAccessDesc,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            if (current is AuthState.Error) {
                                Text(
                                    strings.userMessage(current.message),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (authRepository.isWebPlatform) {
                                Button(
                                    onClick = {
                                        scope.launch { authRepository.signInWithGoogle() }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.signInGoogle)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        scope.launch { authRepository.signInWithGoogle() }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.signInGoogle)
                                }

                                if (authRepository.supportsBrowserSignIn) {
                                    OutlinedButton(onClick = {
                                        scope.launch { authRepository.signInWithBrowser() }
                                    }, modifier = Modifier.fillMaxWidth()) {
                                        Text(strings.continueWithGoogleBrowser)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch { authRepository.signInWithApple() }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.signInApple)
                                }
                            }
                        }
                    }
                }
            }

            is AuthState.Authenticating -> {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                strings.signingInTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (authRepository.supportsBrowserSignIn) {
                                OutlinedButton(onClick = {
                                    scope.launch { authRepository.signOut() }
                                }) {
                                    Text(strings.actionCancel)
                                }
                            }
                        }
                    }
                }
            }

            is AuthState.LoggedIn -> {
                val user = current.user
                if (adminAllowed.value) {
                    item {
                        OutlinedButton(onClick = onAdmin, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.adminPanelButton)
                        }
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                strings.sessionStartedTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (!user.displayName.isNullOrBlank()) {
                                Text(
                                    strings.userNameText(user.displayName),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            if (!user.email.isNullOrBlank()) {
                                Text(
                                    strings.userEmailText(user.email),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                strings.userProviderText(
                                    if (user.provider ==
                                        AuthProvider.GOOGLE
                                    ) {
                                        "Google"
                                    } else {
                                        "Apple"
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )

                            OutlinedButton(
                                onClick = {
                                    scope.launch { authRepository.signOut() }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            ) {
                                Text(strings.signOut)
                            }
                        }
                    }
                }

                item {
                    val syncState by (
                        syncEngine?.state?.collectAsState()
                            ?: remember { mutableStateOf(SyncState.Idle) }
                        )
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                strings.cloudSyncTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                strings.cloudSyncDesc,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (AssistantLinks.connects(user.email)) {
                                AssistantConnectSection()
                            }

                            when (val sync = syncState) {
                                is SyncState.Idle -> {
                                    Text(
                                        strings.syncReadyState,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                is SyncState.Syncing -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator()
                                        Text(
                                            strings.syncingState,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }

                                is SyncState.Success -> {
                                    Text(
                                        strings.syncSuccessState(sync.shotsCount),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                is SyncState.Error -> {
                                    Text(
                                        strings.syncErrorState(sync.message),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                is SyncState.Conflict -> {
                                    Text(
                                        strings.syncConflictState(sync.conflicts.size),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    OutlinedButton(
                                        onClick = onConflicts,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(strings.reviewConflictsButton)
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch { syncEngine?.performSync() }
                                    },
                                    enabled = syncEngine != null && syncState !is SyncState.Syncing,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (syncState is SyncState.Syncing) {
                                            strings.syncingState
                                        } else {
                                            strings.syncNow
                                        }
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch { syncEngine?.restoreFromCloud() }
                                    },
                                    enabled = syncEngine != null && syncState !is SyncState.Syncing,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(strings.restoreAndMerge)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch { syncEngine?.replaceWithCloud() }
                                },
                                enabled = syncEngine != null && syncState !is SyncState.Syncing,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.importAndOverwriteCloudButton)
                            }

                            if (syncState is SyncState.Error) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch { syncEngine?.forceUploadToCloud() }
                                    },
                                    enabled = syncEngine != null && syncState !is SyncState.Syncing,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.overwriteCloudButton)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { AppearanceChoices(themeMode, onThemeMode) }
        item { LanguageChoices(appLanguage, onAppLanguage) }
    }
}

@Composable
private fun AssistantConnectSection() {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    var notice by remember { mutableStateOf<String?>(null) }
    Text(strings.connectAssistantTitle, style = MaterialTheme.typography.titleMedium)
    Text(strings.connectAssistantDesc, style = MaterialTheme.typography.bodyMedium)
    Button(
        onClick = {
            clipboard.setText(AnnotatedString(AssistantLinks.SERVER_URL))
            notice = strings.connectServerCopied
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectServer)
    }
    OutlinedButton(
        onClick = { uriHandler.openUri(AssistantLinks.claude()) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectClaude)
    }
    OutlinedButton(
        onClick = { uriHandler.openUri(AssistantLinks.cursor()) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectCursor)
    }
    OutlinedButton(
        onClick = {
            clipboard.setText(AnnotatedString(AssistantLinks.SERVER_URL))
            notice = strings.connectChatGptCopied
            uriHandler.openUri(AssistantLinks.chatGpt())
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectChatGpt)
    }
    OutlinedButton(
        onClick = { uriHandler.openUri(AssistantLinks.CONNECT_PAGE) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectAssistantHelp)
    }
    OutlinedButton(
        onClick = { uriHandler.openUri(AssistantLinks.PRIVACY_PAGE) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(strings.connectAssistantPrivacy)
    }
    notice?.let { message ->
        Text(
            message,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun AppearanceChoices(themeMode: ThemeMode, onThemeMode: (ThemeMode) -> Unit) {
    val strings = LocalStrings.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.appearance, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeMode(mode) },
                        label = { Text(mode.appearanceLabel(strings)) }
                    )
                }
            }
            Text(
                strings.savedOnDeviceOnly,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun LanguageChoices(appLanguage: AppLanguage, onAppLanguage: (AppLanguage) -> Unit) {
    val strings = LocalStrings.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.language, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = appLanguage == lang,
                        onClick = { onAppLanguage(lang) },
                        label = { Text(lang.label(strings)) }
                    )
                }
            }
            Text(
                strings.savedOnDeviceOnly,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun ThemeMode.appearanceLabel(strings: AppStrings): String = when (this) {
    ThemeMode.LIGHT -> strings.themeLight
    ThemeMode.DARK -> strings.themeDark
    ThemeMode.SYSTEM -> strings.themeSystem
}

private fun AppLanguage.label(strings: AppStrings): String = when (this) {
    AppLanguage.SYSTEM -> strings.languageSystem
    AppLanguage.SPANISH -> strings.languageSpanish
    AppLanguage.ENGLISH -> strings.languageEnglish
}

@Preview(name = "Cuenta - Sin Sesión", showBackground = true)
@Composable
private fun AccountScreenLoggedOutPreview() {
    MaterialTheme {
        AccountScreen(authRepository = InMemoryAuthRepository(AuthState.LoggedOut))
    }
}

@Preview(name = "Cuenta - Con Sesión", showBackground = true)
@Composable
private fun AccountScreenLoggedInPreview() {
    MaterialTheme {
        AccountScreen(
            authRepository = InMemoryAuthRepository(
                AuthState.LoggedIn(
                    User(
                        id = "1",
                        email = "coffee@example.com",
                        displayName = "Coffee Lover",
                        provider = AuthProvider.GOOGLE
                    )
                )
            )
        )
    }
}
