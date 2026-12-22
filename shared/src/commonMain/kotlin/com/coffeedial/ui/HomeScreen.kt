package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.PreparedAmounts
import com.coffeedial.domain.Shot
import com.coffeedial.ui.components.CoffeeBlock
import com.coffeedial.ui.components.CoffeeBlockTitle
import com.coffeedial.ui.components.CoffeeButton
import com.coffeedial.ui.components.CoffeeChip
import com.coffeedial.ui.components.CoffeeErrorText
import com.coffeedial.ui.components.CoffeeGreeting
import com.coffeedial.ui.components.CoffeeOutlinedButton
import com.coffeedial.ui.components.CoffeeScreenTitle
import com.coffeedial.ui.components.CoffeeSection
import com.coffeedial.ui.components.CoffeeSkeleton
import com.coffeedial.ui.components.CoffeeSupportingText
import com.coffeedial.ui.components.CoffeeTextButton
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun HomeScreen(
    screen: String = "home",
    shots: List<Shot>?,
    filteredShots: List<Shot>,
    selectedStyle: String?,
    styleOptions: List<String>,
    loadError: Boolean,
    userName: String? = null,
    onSelectStyle: (String?) -> Unit,
    tagQuery: String = "",
    onTagQuery: (String) -> Unit = {},
    onNewShot: () -> Unit,
    onRepeatShot: ((Shot) -> Unit)? = null,
    onOpenTimer: () -> Unit = {},
    onOpenDialIn: () -> Unit = {},
    onRecipes: () -> Unit = {},
    onSelectShot: (Shot) -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToBeans: () -> Unit,
    onNavigateToMachines: () -> Unit,
    onNavigateToCups: () -> Unit,
    onNavigateToTips: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onNavigateToAnalysis: () -> Unit,
    onRetry: () -> Unit,
    refreshError: String? = null,
    onPrepare: (PreparedAmounts) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    when {
        loadError -> {
            Column(
                modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(strings.couldNotReadHistory)
                CoffeeButton(onClick = onRetry) { Text(strings.actionRetry) }
            }
        }

        shots == null -> {
            Column(
                modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier.fillMaxWidth().semantics {
                        contentDescription = strings.loadingHistory
                    },
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    repeat(3) { index ->
                        CoffeeSkeleton(height = if (index == 0) 160.dp else 88.dp)
                    }
                }
            }
        }

        else -> {
            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalNavigationSpace.current),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    if (screen == "home" && !userName.isNullOrBlank()) {
                        CoffeeGreeting(strings.greeting(userName), CoffeeCup)
                    }
                    CoffeeScreenTitle(
                        if (screen == "home") {
                            strings.navBrew
                        } else {
                            strings.historyHeader(shots.size)
                        }
                    )
                    if (screen != "home") {
                        CoffeeSupportingText(
                            strings.shotsSavedOnDevice(shots.size),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    if (screen == "home" && !refreshError.isNullOrBlank()) {
                        CoffeeErrorText(
                            strings.userMessage(refreshError),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                    if (screen != "home") {
                        CoffeeButton(onClick = onNewShot, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.logAShot)
                        }
                    }
                }
                if (screen == "home") {
                    item {
                        CoffeeSection(title = strings.nextExtraction) {
                            CoffeeSupportingText(
                                if (shots.isEmpty()) {
                                    strings.homeNoShotsYet
                                } else {
                                    strings.repeatOrNew
                                }
                            )
                            CoffeeButton(
                                onClick = onOpenTimer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.homeBrewCoffee)
                            }
                            CoffeeOutlinedButton(
                                onClick = onNewShot,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.registerWithoutTimer)
                            }
                        }
                    }
                    item {
                        CoffeeBlock(strings.yourWay) {
                            CoffeeOutlinedButton(
                                onClick = onRecipes,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.myRecipesRepeat)
                            }
                            CoffeeTextButton(onClick = onNavigateToTips) {
                                Text(strings.ratiosAndStyles)
                            }
                        }
                    }
                    item {
                        Column(
                            Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CoffeeBlockTitle(strings.homeRecentShots)
                            CoffeeTextButton(onClick = onNavigateToHistory) {
                                Text(strings.viewHistoryCount(shots.size))
                            }
                        }
                    }
                }

                if (screen == "history" && shots.isNotEmpty()) {
                    item {
                        OutlinedTextField(
                            value = tagQuery,
                            onValueChange = onTagQuery,
                            label = { Text(strings.searchTags) },
                            placeholder = { Text(strings.tagsHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text(strings.styleLabel, style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CoffeeChip(
                                label = strings.filterAll,
                                selected = selectedStyle == null,
                                onClick = { onSelectStyle(null) }
                            )
                            styleOptions.forEach { option ->
                                CoffeeChip(
                                    label = if (option.isBlank()) {
                                        strings.filterNoStyle
                                    } else {
                                        strings.knownDrinkName(option)
                                    },
                                    selected = selectedStyle == option.lowercase(),
                                    onClick = { onSelectStyle(option.lowercase()) }
                                )
                            }
                        }
                        Text(strings.shotsFilterCount(filteredShots.size, shots.size))
                    }
                    if (filteredShots.isEmpty()) {
                        item {
                            Text(
                                if (tagQuery.isNotBlank()) {
                                    strings.noShotsForTags
                                } else {
                                    strings.noShotsWithStyle
                                }
                            )
                        }
                    }
                }

                if (shots.isEmpty() && screen != "home") {
                    item {
                        Text(strings.homeNoShotsYet)
                    }
                }

                items(
                    if (screen == "home") shots.take(3) else filteredShots,
                    key = { it.id }
                ) { shot ->
                    ShotCard(shot, onRepeat = onRepeatShot?.let { repeat -> { repeat(shot) } }) {
                        onSelectShot(shot)
                    }
                }
                if (screen == "home") {
                    item { CoffeeSection { PrepareCoffeeSection(onPrepare) } }
                }
            }
        }
    }
}

@Preview(
    name = "Pantalla Principal (HomeScreen) - Con Usuario",
    showBackground = true,
    widthDp = 400,
    heightDp = 800
)
@Composable
private fun HomeScreenWithUserPreview() {
    MaterialTheme {
        HomeScreen(
            screen = "home",
            shots = listOf(mockShot),
            filteredShots = listOf(mockShot),
            selectedStyle = null,
            styleOptions = listOf("Espresso", "Americano", "Latte"),
            loadError = false,
            userName = "Agustin",
            onSelectStyle = {},
            onNewShot = {},
            onSelectShot = {},
            onNavigateToHistory = {},
            onNavigateToBeans = {},
            onNavigateToMachines = {},
            onNavigateToCups = {},
            onNavigateToTips = {},
            onNavigateToBackup = {},
            onNavigateToAnalysis = {},
            onRetry = {}
        )
    }
}

@Preview(
    name = "Pantalla Historial (HomeScreen) - Lista Completa",
    showBackground = true,
    widthDp = 400,
    heightDp = 800
)
@Composable
private fun HomeScreenHistoryPreview() {
    MaterialTheme {
        HomeScreen(
            screen = "history",
            shots = listOf(mockShot),
            filteredShots = listOf(mockShot),
            selectedStyle = "espresso",
            styleOptions = listOf("Espresso", "Americano", "Latte"),
            loadError = false,
            userName = null,
            onSelectStyle = {},
            onNewShot = {},
            onSelectShot = {},
            onNavigateToHistory = {},
            onNavigateToBeans = {},
            onNavigateToMachines = {},
            onNavigateToCups = {},
            onNavigateToTips = {},
            onNavigateToBackup = {},
            onNavigateToAnalysis = {},
            onRetry = {}
        )
    }
}
