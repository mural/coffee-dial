package com.coffeedial.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.coffeedial.auth.AuthProvider
import com.coffeedial.auth.AuthRepository
import com.coffeedial.auth.AuthState
import com.coffeedial.auth.User
import com.coffeedial.backup.BackupFiles
import com.coffeedial.data.SnapshotRepository
import com.coffeedial.data.SnapshotStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalTestApi::class)
class AppFlowTest {
    @Test
    fun logFullShotFromHomePersistsInRepository() = runComposeUiTest {
        val strings = AppStrings.forLanguage(readAppLanguage().resolve())
        val store = InMemorySnapshotStore()
        val repository = SnapshotRepository.open(store)
        val authRepository = FakeAuthRepository()

        setContent {
            App(
                repository = repository,
                backupFiles = BackupFiles(),
                authRepository = authRepository
            )
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(strings.registerWithoutTimer).fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithText(strings.registerWithoutTimer).performClick()

        onNodeWithText(strings.shotModeSimpleHint).assertIsDisplayed()
        onNodeWithText(strings.actionBack).assertIsDisplayed()
        onNodeWithText(strings.shotModePro).performScrollTo().performClick()
        onNodeWithText(strings.tags).performScrollTo().performClick()
        onAllNodesWithText(strings.actionBack).fetchSemanticsNodes().also {
            assertEquals(0, it.size)
        }
        onNodeWithText(strings.notesOptional).performScrollTo().performTextInput("Caramel body")
        onNodeWithText(strings.shotPanelDone).performClick()
        onNodeWithText(strings.actionBack).assertIsDisplayed()
        onNodeWithText(strings.saveShotLabel).performClick()

        waitUntil(timeoutMillis = 5_000) {
            repository.history.value.isNotEmpty()
        }

        val saved = repository.history.value.single()
        assertEquals("Caramel body", saved.notes)
        assertEquals(18.0, saved.dose)
        assertEquals(36.0, saved.output)
        assertEquals(20.0, saved.seconds)

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(saved.bean.name).fetchSemanticsNodes().isNotEmpty()
        }
        onAllNodesWithText(saved.bean.name).onFirst().assertIsDisplayed()
    }

    @Test
    fun savedShotDetailShowsHeaderFavoriteAndEdit() = runComposeUiTest {
        val strings = AppStrings.forLanguage(readAppLanguage().resolve())
        val store = InMemorySnapshotStore()
        val repository = SnapshotRepository.open(store)
        val authRepository = FakeAuthRepository()

        setContent {
            App(
                repository = repository,
                backupFiles = BackupFiles(),
                authRepository = authRepository
            )
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(strings.registerWithoutTimer).fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithText(strings.registerWithoutTimer).performClick()
        onNodeWithText(strings.saveShotLabel).performClick()

        waitUntil(timeoutMillis = 5_000) {
            repository.history.value.isNotEmpty()
        }

        val saved = repository.history.value.single()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(saved.bean.name).fetchSemanticsNodes().isNotEmpty()
        }
        onAllNodesWithText(saved.bean.name).onFirst().performClick()

        onNodeWithContentDescription(strings.markFavorite).assertIsDisplayed()
        onNodeWithContentDescription(strings.editShot).assertIsDisplayed()
        onNodeWithContentDescription(strings.markFavorite).performClick()

        waitUntil(timeoutMillis = 5_000) {
            repository.history.value.single().dialIn?.favorite == true
        }
        onNodeWithContentDescription(strings.removeFavorite).assertIsDisplayed()

        onNodeWithText("‹ ${strings.historyBack}").performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(saved.bean.name).fetchSemanticsNodes().isNotEmpty()
        }
        onAllNodesWithText(saved.bean.name).onFirst().performClick()
        onNodeWithText(saved.bean.name).assertIsDisplayed()
        onNodeWithContentDescription(strings.removeFavorite).assertIsDisplayed()

        onNodeWithContentDescription(strings.editShot).performClick()
        onNodeWithText(strings.editShotTitle).assertIsDisplayed()
        onNodeWithText(strings.actionBack).performClick()
        onNodeWithText(saved.bean.name).assertIsDisplayed()
        onNodeWithContentDescription(strings.editShot).assertIsDisplayed()

        onNodeWithText(strings.actionRepeat).performScrollTo().performClick()
        onNodeWithText(strings.newShotTitle).assertIsDisplayed()
    }

    @Test
    fun signInFromAccountUpdatesUserSession() = runComposeUiTest {
        val strings = AppStrings.forLanguage(readAppLanguage().resolve())
        val repository = SnapshotRepository.open(InMemorySnapshotStore())
        val authRepository = FakeAuthRepository()

        setContent {
            App(
                repository = repository,
                backupFiles = BackupFiles(),
                authRepository = authRepository
            )
        }

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(strings.navAccount).fetchSemanticsNodes().isNotEmpty()
        }

        onNodeWithText(strings.navAccount).performClick()

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(strings.signInGoogle).fetchSemanticsNodes().isNotEmpty()
        }
        onAllNodesWithText(strings.signInGoogle).onFirst().performScrollTo().performClick()

        waitUntil(timeoutMillis = 5_000) {
            authRepository.state.value is AuthState.LoggedIn
        }
        val signedIn = assertIs<AuthState.LoggedIn>(authRepository.state.value)
        assertEquals("barista@example.com", signedIn.user.email)

        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(strings.userNameText("Test Barista")).fetchSemanticsNodes()
                .isNotEmpty()
        }
        onNodeWithText(strings.userNameText("Test Barista")).performScrollTo().assertIsDisplayed()
        onNodeWithText(strings.userEmailText("barista@example.com")).performScrollTo()
            .assertIsDisplayed()
    }
}

private class InMemorySnapshotStore : SnapshotStore {
    private var snapshot: String? = null

    override suspend fun read(): String? = snapshot

    override suspend fun compareAndSet(expected: String?, next: String): Boolean {
        if (snapshot != expected) return false
        snapshot = next
        return true
    }
}

private class FakeAuthRepository : AuthRepository {
    override val state = MutableStateFlow<AuthState>(AuthState.LoggedOut)

    override suspend fun signInWithGoogle() {
        state.value = AuthState.LoggedIn(
            User(
                id = "test-user-1",
                email = "barista@example.com",
                displayName = "Test Barista",
                provider = AuthProvider.GOOGLE,
                linkedAt = 1_700_000_000_000L
            )
        )
    }

    override suspend fun signInWithApple() = Unit

    override suspend fun signOut() {
        state.value = AuthState.LoggedOut
    }
}
