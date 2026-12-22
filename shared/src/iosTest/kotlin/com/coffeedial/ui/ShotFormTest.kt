package com.coffeedial.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import com.coffeedial.domain.ShotDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ShotFormTest {
    @Test
    fun simpleModeHidesProSectionsAndPreservesValuesWhenSwitching() = runComposeUiTest {
        var latestDraft = ShotDraft()
        var currentSimpleMode = true

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var draft by remember {
                        mutableStateOf(
                            ShotDraft(
                                beanName = "Huila",
                                dose = "18.5",
                                output = "37",
                                seconds = "28",
                                notes = "Sweet finish"
                            )
                        )
                    }
                    var simpleMode by remember { mutableStateOf(true) }
                    latestDraft = draft
                    currentSimpleMode = simpleMode

                    ShotForm(
                        draft = draft,
                        machines = emptyList(),
                        beans = emptyList(),
                        cups = emptyList(),
                        grinders = emptyList(),
                        onChange = {
                            draft = it
                            latestDraft = it
                        },
                        saving = false,
                        saveError = null,
                        simpleMode = simpleMode,
                        onSimpleModeChange = {
                            simpleMode = it
                            currentSimpleMode = it
                        },
                        onNavigateToMachines = {},
                        onNavigateToBeans = {},
                        onNavigateToCups = {},
                        onNavigateToGrinders = {},
                        onSave = {}
                    )
                }
            }
        }

        onNodeWithText(EnglishStrings.shotModeSimpleHint).assertIsDisplayed()
        onNodeWithText("18.5 g").performScrollTo().assertIsDisplayed()
        onAllNodesWithText("37 g").onFirst().performScrollTo().assertIsDisplayed()
        onNodeWithText("28 s").performScrollTo().assertIsDisplayed()
        onNodeWithText("Ratio 1:2 · Espresso").performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.addedWater).performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.milk).performScrollTo().assertIsDisplayed()
        onNodeWithText("Medium   ›").performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.tags).performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.equipmentAndGrind).assertDoesNotExist()
        onNodeWithText("17 g").assertDoesNotExist()

        onNodeWithText("18.5 g").performScrollTo().performClick()
        onNodeWithText("17 g").performScrollTo().assertIsDisplayed()
        onNodeWithText("19 g").performScrollTo().assertIsDisplayed()
        onNodeWithText("35 g").performScrollTo().assertIsDisplayed()
        onNodeWithText("45 g").performScrollTo().assertIsDisplayed()
        onNodeWithText("25 s").performScrollTo().assertIsDisplayed()
        onNodeWithText("30 s").performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.shotPanelDone).performClick()

        onNodeWithText(EnglishStrings.tags).performScrollTo().performClick()
        onAllNodesWithText(EnglishStrings.howItTasted).onFirst().assertIsDisplayed()
        onNodeWithText(EnglishStrings.more).performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.notesOptional).assertDoesNotExist()
        onNodeWithText(EnglishStrings.saveShotLabel).assertDoesNotExist()
        onNodeWithText(EnglishStrings.shotPanelDone).performClick()
        onNodeWithText(EnglishStrings.saveShotLabel).assertIsDisplayed()

        onNodeWithText(EnglishStrings.shotModePro).performScrollTo().performClick()

        assertFalse(currentSimpleMode)
        onNodeWithText(EnglishStrings.shotModeSimpleHint).assertDoesNotExist()
        onNodeWithText(EnglishStrings.machine).performScrollTo().assertIsDisplayed()
        onNodeWithText(EnglishStrings.machine).performClick()
        onAllNodesWithText(EnglishStrings.equipmentAndGrind).onFirst().assertIsDisplayed()
        onNodeWithText(EnglishStrings.shotPanelDone).performClick()
        onNodeWithText(EnglishStrings.tags).performScrollTo().performClick()
        onAllNodesWithText(EnglishStrings.howItTasted).onFirst().assertIsDisplayed()
        assertEquals("18.5", latestDraft.dose)
        assertEquals("37", latestDraft.output)
        assertEquals("28", latestDraft.seconds)
        assertEquals("Sweet finish", latestDraft.notes)
    }

    @Test
    fun savingWithHiddenProErrorSwitchesToProMode() = runComposeUiTest {
        var currentSimpleMode = true
        var saved = false

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var draft by remember {
                        mutableStateOf(
                            ShotDraft(
                                beanName = "Huila",
                                grind = "Medio",
                                temperature = "0"
                            )
                        )
                    }
                    var simpleMode by remember { mutableStateOf(true) }
                    currentSimpleMode = simpleMode

                    ShotForm(
                        draft = draft,
                        machines = emptyList(),
                        beans = emptyList(),
                        cups = emptyList(),
                        grinders = emptyList(),
                        onChange = { draft = it },
                        saving = false,
                        saveError = null,
                        simpleMode = simpleMode,
                        onSimpleModeChange = {
                            simpleMode = it
                            currentSimpleMode = it
                        },
                        onNavigateToMachines = {},
                        onNavigateToBeans = {},
                        onNavigateToCups = {},
                        onNavigateToGrinders = {},
                        onSave = { saved = true }
                    )
                }
            }
        }

        assertTrue(currentSimpleMode)
        onNodeWithText(EnglishStrings.saveShotLabel).performClick()

        assertFalse(saved)
        assertFalse(currentSimpleMode)
        onNodeWithText(EnglishStrings.errTemperature).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun blankGrindStaysVisibleInSimpleMode() = runComposeUiTest {
        var currentSimpleMode = true

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var draft by remember {
                        mutableStateOf(ShotDraft(beanName = "Huila", grind = ""))
                    }
                    var simpleMode by remember { mutableStateOf(true) }
                    currentSimpleMode = simpleMode

                    ShotForm(
                        draft = draft,
                        machines = emptyList(),
                        beans = emptyList(),
                        cups = emptyList(),
                        grinders = emptyList(),
                        onChange = { draft = it },
                        saving = false,
                        saveError = null,
                        simpleMode = simpleMode,
                        onSimpleModeChange = {
                            simpleMode = it
                            currentSimpleMode = it
                        },
                        onNavigateToMachines = {},
                        onNavigateToBeans = {},
                        onNavigateToCups = {},
                        onNavigateToGrinders = {},
                        onSave = {}
                    )
                }
            }
        }

        onNodeWithText(EnglishStrings.saveShotLabel).performClick()

        assertTrue(currentSimpleMode)
        onNodeWithText(EnglishStrings.errGrind).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun quickAmountsReplaceDoseYieldAndTime() = runComposeUiTest {
        var latestDraft = ShotDraft()

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var draft by remember { mutableStateOf(ShotDraft(beanName = "Huila")) }
                    latestDraft = draft

                    ShotForm(
                        draft = draft,
                        machines = emptyList(),
                        beans = emptyList(),
                        cups = emptyList(),
                        grinders = emptyList(),
                        onChange = {
                            draft = it
                            latestDraft = it
                        },
                        saving = false,
                        saveError = null,
                        simpleMode = true,
                        onNavigateToMachines = {},
                        onNavigateToBeans = {},
                        onNavigateToCups = {},
                        onNavigateToGrinders = {},
                        onSave = {}
                    )
                }
            }
        }

        onNodeWithText("18 g").performScrollTo().performClick()
        onNodeWithText("17 g").performScrollTo().performClick()
        onAllNodesWithText("40 g").onLast().performScrollTo().performClick()
        onNodeWithText("30 s").performScrollTo().performClick()

        assertEquals("17", latestDraft.dose)
        assertEquals("40", latestDraft.output)
        assertEquals("30", latestDraft.seconds)
    }

    @Test
    fun quickEditPencilUpdatesDecimalDoseInSimpleMode() = runComposeUiTest {
        var latestDraft = ShotDraft()

        setContent {
            MaterialTheme(colorScheme = coffeeLightColorScheme()) {
                CompositionLocalProvider(LocalStrings provides EnglishStrings) {
                    var draft by remember { mutableStateOf(ShotDraft(beanName = "Huila")) }
                    latestDraft = draft

                    ShotForm(
                        draft = draft,
                        machines = emptyList(),
                        beans = emptyList(),
                        cups = emptyList(),
                        grinders = emptyList(),
                        onChange = {
                            draft = it
                            latestDraft = it
                        },
                        saving = false,
                        saveError = null,
                        simpleMode = true,
                        onNavigateToMachines = {},
                        onNavigateToBeans = {},
                        onNavigateToCups = {},
                        onNavigateToGrinders = {},
                        onSave = {}
                    )
                }
            }
        }

        onNodeWithText("18 g").performScrollTo().performClick()
        onAllNodesWithContentDescription(EnglishStrings.editAmount).onFirst().performScrollTo()
            .performClick()
        onNodeWithText("18").performTextReplacement("18.5")
        onNodeWithText(EnglishStrings.acceptAmount).performClick()

        assertEquals("18.5", latestDraft.dose)
        onNodeWithText("18.5 g").performScrollTo().assertIsDisplayed()
    }
}
