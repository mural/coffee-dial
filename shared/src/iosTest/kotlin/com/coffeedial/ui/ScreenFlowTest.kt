package com.coffeedial.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.coffeedial.backup.BackupBeanV1
import com.coffeedial.backup.BackupV1
import com.coffeedial.domain.Bean
import com.coffeedial.domain.BeanDraft
import com.coffeedial.domain.Shot
import com.coffeedial.domain.ShotTimer
import com.coffeedial.sync.BeanConflict
import com.coffeedial.sync.RecordConflict
import com.coffeedial.sync.SyncDocument
import com.coffeedial.sync.SyncState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ScreenFlowTest {
    @Test
    fun shotDetailKeepsSavedShotVisible() = runComposeUiTest {
        val bean = Bean(id = "bean-1", name = "Huila", roaster = "Local")
        val shot = Shot(
            id = "shot-1",
            bean = bean,
            createdAt = 1_700_000_000_000L,
            dose = 18.0,
            output = 36.0,
            seconds = 28.0,
            grind = "12",
            temperature = 93.0,
            milk = null,
            machine = null,
            notes = "Bright citrus",
            rating = 5
        )

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    ShotDetail(
                        shot = shot,
                        onDelete = {},
                        saving = false
                    )
                }
            }
        }

        onNodeWithText("Huila").assertIsDisplayed()
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Bright citrus"))
        onNodeWithText("Bright citrus").assertIsDisplayed()
    }

    @Test
    fun shotDetailHeaderTogglesFavoriteAndOpensEdit() = runComposeUiTest {
        var edited = false
        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var favorited by remember { mutableStateOf(false) }
                    AppHeader(
                        screen = "detail",
                        roots = setOf("home", "track", "improve", "account"),
                        saving = false,
                        busy = false,
                        headerOffset = 0f,
                        onHeightMeasured = {},
                        onGoBack = {},
                        detailFavorite = favorited,
                        onToggleFavorite = { favorited = !favorited },
                        onEditShot = { edited = true },
                        detailBackLabel = EnglishStrings.historyBack
                    )
                }
            }
        }

        onNodeWithText("‹ ${EnglishStrings.historyBack}").assertIsDisplayed()
        onNodeWithContentDescription(EnglishStrings.markFavorite).assertIsDisplayed()
        onNodeWithContentDescription(EnglishStrings.editShot).assertIsDisplayed()
        onNodeWithContentDescription(EnglishStrings.markFavorite).performClick()
        onNodeWithContentDescription(EnglishStrings.removeFavorite).assertIsDisplayed()
        onNodeWithContentDescription(EnglishStrings.editShot).performClick()
        assertTrue(edited)
    }

    @Test
    fun conflictScreenResolvesLocalAndRemoteChoices() = runComposeUiTest {
        var resolved: Pair<RecordConflict, Boolean>? = null
        val conflict = BeanConflict(
            id = "bean-1",
            local = BackupBeanV1(id = "bean-1", name = "Huila Local", roaster = "R1"),
            remote = BackupBeanV1(id = "bean-1", name = "Huila Cloud", roaster = "R1")
        )
        val state = SyncState.Conflict(
            conflicts = listOf(conflict),
            remote = SyncDocument(
                backup = BackupV1(
                    format = "coffee-dial-backup",
                    schemaVersion = 20,
                    exportedAt = "2026-01-01T00:00:00Z",
                    beans = emptyList(),
                    shots = emptyList()
                )
            )
        )

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    ConflictScreen(
                        state = state,
                        busy = false,
                        onResolve = { c, keepLocal -> resolved = c to keepLocal }
                    )
                }
            }
        }

        onNodeWithText(EnglishStrings.thisDeviceValue("Huila Local")).assertIsDisplayed()
        onNodeWithText(EnglishStrings.otherDeviceValue("Huila Cloud")).assertIsDisplayed()

        onNodeWithText(EnglishStrings.keepThisCopy).performClick()
        assertEquals(conflict to true, resolved)

        onNodeWithText(EnglishStrings.keepOtherCopy).performClick()
        assertEquals(conflict to false, resolved)
    }

    @Test
    fun shotTimerScreenUsesStopwatchTimeWithFirstDrop() = runComposeUiTest {
        var used: List<String?>? = null
        val timer = ShotTimer(initialMillis = 27_400L, initialFirstDrop = 7_200L)

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    ShotTimerScreen(
                        timer = timer,
                        fromForm = true,
                        onUse = { seconds, firstDrop, dose, output ->
                            used = listOf(seconds, firstDrop, dose, output)
                        }
                    )
                }
            }
        }

        onNodeWithText(EnglishStrings.firstDropLabel).performScrollTo().assertIsDisplayed()
        onNodeWithText("7.2 s").performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.useTheseTimes).performScrollTo().performClick()

        assertEquals(listOf("27.4", "7.2", null, null), used)
    }

    @Test
    fun beanDetailScreenDisplaysRemainingAndSavesExternalDose() = runComposeUiTest {
        var savedDraft: BeanDraft? = null
        val bean = Bean(
            id = "bean-1",
            name = "Huila",
            roaster = "Local",
            bagWeightGrams = 250.0
        )
        val shot = Shot(
            id = "shot-1",
            bean = bean,
            createdAt = 1_700_000_000_000L,
            dose = 18.0,
            output = 36.0,
            seconds = 28.0,
            grind = "12",
            temperature = null,
            milk = null,
            machine = null,
            notes = "",
            rating = 4
        )

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    BeanDetailScreen(
                        bean = bean,
                        shots = listOf(shot),
                        recipes = emptyList(),
                        saving = false,
                        saveError = null,
                        onPrepareBean = {},
                        onRepeatShot = {},
                        onOpenShot = {},
                        onPrepareRecipe = { _, _ -> },
                        onSave = { savedDraft = it },
                        onEdit = {},
                        onDelete = {}
                    )
                }
            }
        }

        onNodeWithText("${EnglishStrings.remainingEstimate}: 232 g")
            .performScrollTo()
            .assertIsDisplayed()
        onNodeWithText(EnglishStrings.outsideDoseLabel).performScrollTo().performTextInput("32")
        onNodeWithText(EnglishStrings.saveAdjustment).performScrollTo().performClick()

        assertEquals("32", savedDraft?.externalDoseGrams)
    }

    @Test
    fun analysisScreenShowsChartsSweetSpotAndStyles() = runComposeUiTest {
        val bean = Bean(id = "b1", name = "Huila", roaster = "Local")
        val shots = listOf(
            Shot(
                id = "s1",
                bean = bean,
                createdAt = 1_700_000_000_000L,
                dose = 18.0,
                output = 36.0,
                seconds = 30.0,
                grind = "12",
                temperature = null,
                milk = null,
                machine = null,
                notes = "",
                rating = 5,
                style = "Espresso"
            ),
            Shot(
                id = "s2",
                bean = bean,
                createdAt = 1_700_003_600_000L,
                dose = 18.0,
                output = 36.0,
                seconds = 30.0,
                grind = "12",
                temperature = null,
                milk = 120.0,
                machine = null,
                notes = "",
                rating = 4,
                style = "Latte"
            )
        )

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    AnalysisScreen(shots = shots)
                }
            }
        }

        onNodeWithText(EnglishStrings.coffeeInNumbers).assertIsDisplayed()
        onNodeWithText("1.2 g/s").assertIsDisplayed()
        onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText(EnglishStrings.ratingTrendTitle))
        onNodeWithText(EnglishStrings.ratingTrendTitle).assertIsDisplayed()
        onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText(EnglishStrings.sweetSpotTitle))
        onNodeWithText(EnglishStrings.sweetSpotTitle).assertIsDisplayed()
        onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText(EnglishStrings.stylesBreakdownTitle))
        onNodeWithText(EnglishStrings.stylesBreakdownTitle).assertIsDisplayed()
    }
}
