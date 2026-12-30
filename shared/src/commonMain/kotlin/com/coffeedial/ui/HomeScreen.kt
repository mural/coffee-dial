package com.coffeedial.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coffeedial.domain.Bean
import com.coffeedial.domain.PreparedAmounts
import com.coffeedial.domain.Shot
import com.coffeedial.domain.showHomeBeanPhoto
import com.coffeedial.photos.BeanPhoto
import com.coffeedial.photos.decodePhoto
import com.coffeedial.telemetry.trackEvent
import com.coffeedial.ui.components.CoffeeBlockTitle
import com.coffeedial.ui.components.CoffeeButton
import com.coffeedial.ui.components.CoffeeCard
import com.coffeedial.ui.components.CoffeeChip
import com.coffeedial.ui.components.CoffeeErrorText
import com.coffeedial.ui.components.CoffeeGreeting
import com.coffeedial.ui.components.CoffeeLook
import com.coffeedial.ui.components.CoffeeOutlinedButton
import com.coffeedial.ui.components.CoffeeScreenTitle
import com.coffeedial.ui.components.CoffeeSection
import com.coffeedial.ui.components.CoffeeSkeleton
import com.coffeedial.ui.components.CoffeeSupportingText
import com.coffeedial.ui.components.coffeeLookDark
import kotlin.io.encoding.Base64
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
    defaultDoseGrams: Int? = null,
    beans: List<Bean> = emptyList(),
    homeBeanPhoto: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    LaunchedEffect(screen) {
        if (screen == "home") trackEvent("home_viewed")
    }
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
                    if (screen == "home") {
                        if (!userName.isNullOrBlank()) {
                            CoffeeGreeting(strings.greeting(userName))
                        } else {
                            CoffeeGreeting(strings.homeGreeting)
                        }
                    } else {
                        CoffeeScreenTitle(strings.historyHeader(shots.size))
                    }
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
                        HomeNextExtraction(
                            shot = shots.firstOrNull(),
                            beans = beans,
                            homeBeanPhoto = homeBeanPhoto,
                            onOpenTimer = onOpenTimer,
                            onNewShot = onNewShot,
                            onSelectShot = onSelectShot
                        )
                    }
                    item {
                        HomeYourWay(
                            onRecipes = onRecipes,
                            onTips = onNavigateToTips
                        )
                    }
                    item {
                        HomeRecentHeader(
                            count = shots.size,
                            onHistory = onNavigateToHistory
                        )
                    }
                    if (shots.isEmpty()) {
                        item { CoffeeSupportingText(strings.homeNoShotsYet) }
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    if (screen == "home") {
                        HomeRecentShot(
                            shot = shot,
                            onRepeat = onRepeatShot?.let { repeat -> { repeat(shot) } },
                            onClick = { onSelectShot(shot) }
                        )
                    } else {
                        ShotCard(
                            shot,
                            onRepeat = onRepeatShot?.let { repeat -> { repeat(shot) } }
                        ) {
                            onSelectShot(shot)
                        }
                    }
                }
                if (screen == "home") {
                    item { PrepareCoffeeSection(onPrepare, defaultDoseGrams) }
                }
            }
        }
    }
}

@Composable
private fun HomeNextExtraction(
    shot: Shot?,
    beans: List<Bean>,
    homeBeanPhoto: Boolean,
    onOpenTimer: () -> Unit,
    onNewShot: () -> Unit,
    onSelectShot: (Shot) -> Unit
) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CoffeeSection(
            title = strings.nextExtraction,
            accent = true,
            onClick = shot?.let { selected -> { onSelectShot(selected) } }
        ) {
            if (shot == null) {
                CoffeeSupportingText(strings.homeNoShotsYet)
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            shot.bean.name,
                            color = if (dark) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                CoffeeLook.ink
                            },
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-1.02).sp,
                            lineHeight = 41.sp
                        )
                        val subtitle = listOfNotNull(
                            shot.bean.origin?.takeIf { it.isNotBlank() }
                                ?: shot.bean.roaster.takeIf { it.isNotBlank() },
                            shot.style?.takeIf { it.isNotBlank() }?.let(strings::knownDrinkName)
                        ).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(
                                subtitle,
                                color = if (dark) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    CoffeeLook.ink
                                },
                                fontSize = 15.sp
                            )
                        }
                    }
                    HomeCupDrawing(
                        output = shot.output,
                        water = shot.extraWater ?: 0.0,
                        milk = shot.milk ?: 0.0,
                        milkFoam = shot.milkFoam
                    )
                }
                val extras = buildList {
                    shot.extraWater?.takeIf { it > 0.0 }?.let {
                        add(WaterIcon to strings.waterMlLine(it.pretty()))
                    }
                    shot.milk?.takeIf { it > 0.0 }?.let {
                        add(MilkIcon to strings.milkMlLine(it.pretty()))
                    }
                    shot.milkFoam?.let {
                        add(MilkIcon to strings.foamLevelLine(it.label(strings)))
                    }
                }
                val gear = listOfNotNull(
                    shot.grinder?.takeIf { it.isNotBlank() }
                        ?: shot.dialIn?.grinder?.takeIf { it.isNotBlank() },
                    shot.grind.takeIf { it.isNotBlank() }
                ).joinToString("  ·  ")
                val photo = beans.find { it.id == shot.bean.id }?.photo ?: shot.bean.photo
                val showPhoto = showHomeBeanPhoto(homeBeanPhoto, photo)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val photoWidth = minOf(112.dp, maxWidth * 0.28f).coerceAtMost(maxWidth)
                    val photoHeight = photoWidth * (96f / 112f)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                "${shot.dose.pretty()} g   /   ${shot.output.pretty()} g   /   1:${
                                    shot.ratio.pretty()
                                }",
                                color = if (dark) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    CoffeeLook.ink
                                },
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            HomeHeroFact(
                                icon = CoffeeCup,
                                text = extractionStyle(shot.ratio, strings),
                                dark = dark
                            )
                            if (extras.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    extras.forEach { (icon, label) ->
                                        HomeHeroFact(icon = icon, text = label, dark = dark)
                                    }
                                }
                            }
                            if (gear.isNotBlank()) {
                                Text(
                                    gear,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        if (showPhoto) {
                            HomeBeanPhoto(
                                photo!!,
                                Modifier.size(width = photoWidth, height = photoHeight)
                            )
                        }
                    }
                }
            }
        }
        Text(
            strings.repeatOrNew,
            color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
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

@Composable
private fun HomeBeanPhoto(photo: BeanPhoto, modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    val bitmap = remember(photo) {
        runCatching {
            photo.validate()
            photo.jpeg?.let { decodePhoto(Base64.decode(it)) }
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap,
            strings.beanPhoto,
            modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun HomeHeroFact(icon: ImageVector, text: String, dark: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (dark) CoffeeLook.latte else CoffeeLook.cacao
        )
        Text(
            text,
            color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HomeYourWay(onRecipes: () -> Unit, onTips: () -> Unit) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CoffeeBlockTitle(strings.yourWay)
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onRecipes).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                strings.myRecipes,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp
            )
            Text(
                strings.viewAll,
                color = if (dark) MaterialTheme.colorScheme.onSurface else CoffeeLook.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            strings.ratiosAndStyles,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onTips).padding(vertical = 4.dp),
            color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Box(
            Modifier.fillMaxWidth().height(1.dp).background(
                if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand
            )
        )
    }
}

@Composable
private fun HomeRecentHeader(count: Int, onHistory: () -> Unit) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoffeeBlockTitle(strings.homeRecentShots)
        Text(
            strings.historyHeader(count),
            modifier = Modifier.clickable(onClick = onHistory).padding(vertical = 8.dp),
            color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun HomeRecentShot(shot: Shot, onRepeat: (() -> Unit)?, onClick: () -> Unit) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    CoffeeCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    shot.bean.name,
                    color = if (dark) MaterialTheme.colorScheme.onSurface else CoffeeLook.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (onRepeat != null) {
                    Text(
                        strings.repeatAction,
                        modifier = Modifier.clickable(onClick = onRepeat).padding(4.dp),
                        color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                "${compactShotStamp(shot.createdAt, strings = strings)} · ${
                    shot.dose.pretty()
                } g / ${shot.output.pretty()} g · ${shot.seconds.pretty()} s",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
            val footer = listOfNotNull(
                shot.style?.takeIf { it.isNotBlank() }?.let(strings::knownDrinkName),
                "1:${shot.ratio.pretty()}",
                strings.ratingOutOfFive(shot.rating)
            ).joinToString(" · ")
            Text(
                footer,
                color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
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
