package com.coffeedial.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coffeedial.domain.BookooWeight
import com.coffeedial.domain.ManualTime
import com.coffeedial.domain.ShotTimer
import com.coffeedial.domain.decimal
import com.coffeedial.domain.doseFromScale
import com.coffeedial.domain.flowText
import com.coffeedial.domain.formatScaleGrams
import com.coffeedial.domain.manualShotTime
import com.coffeedial.domain.scaleDrivesClock
import com.coffeedial.domain.yieldFromScale
import com.coffeedial.scale.BookooLink
import com.coffeedial.scale.BookooLinkSnapshot
import com.coffeedial.scale.BookooLinkStatus
import com.coffeedial.scale.bookooLink
import com.coffeedial.ui.CoffeeButton as Button
import com.coffeedial.ui.CoffeeOutlinedButton as OutlinedButton
import com.coffeedial.ui.CoffeeTextButton as TextButton
import com.coffeedial.ui.components.CoffeeLook
import com.coffeedial.ui.components.coffeeLookDark
import kotlinx.coroutines.delay
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun ShotTimerScreen(
    timer: ShotTimer,
    fromForm: Boolean,
    beanName: String = "",
    style: String = "",
    dose: String = "",
    output: String = "",
    previewScale: BookooLinkSnapshot? = null,
    previewClockRunning: Boolean = false,
    previewCapturedDose: String? = null,
    previewCapturedOutput: String? = null,
    previewManualTime: String = "",
    onUse: (String, String, String?, String?) -> Unit
) {
    var frame by remember { mutableLongStateOf(0L) }
    val elapsed = remember(frame) { timer.elapsedMillis }
    val previewing = previewScale != null
    val link = remember(previewing) { if (previewing) PreviewBookooLink else bookooLink() }
    var scale by remember { mutableStateOf(previewScale ?: BookooLinkSnapshot()) }
    val clock = remember {
        ScaleClock().also { next ->
            if (previewClockRunning) {
                next.running = true
                next.previous = previewScale?.weight?.elapsedMillis
            }
        }
    }
    var capturedDose by remember { mutableStateOf(previewCapturedDose) }
    var capturedOutput by remember { mutableStateOf(previewCapturedOutput) }
    var clearedYield by remember { mutableStateOf<String?>(null) }
    var lastScaleYield by remember { mutableStateOf(previewCapturedOutput) }
    var manualTime by remember { mutableStateOf(previewManualTime) }
    DisposableEffect(link) { onDispose { if (!previewing) link.close() } }
    LaunchedEffect(timer.running) {
        while (timer.running) {
            delay(50)
            if (timer.elapsedMillis >= ShotTimer.MAX_MILLIS) timer.pause()
            frame++
        }
    }
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    val live = scale.status == BookooLinkStatus.Live
    val manual = manualShotTime(manualTime)
    val scaleClockRunning = live && !clock.phoneOwns && clock.running
    val ink = if (dark) MaterialTheme.colorScheme.onBackground else CoffeeLook.ink
    val muted = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else CoffeeLook.muted
    val targetOutput = output.decimal()
    val doseValue = dose.decimal()
    val ratio = if (doseValue != null && doseValue > 0 && targetOutput != null) {
        (targetOutput / doseValue).pretty()
    } else {
        "2"
    }
    val liveGrams = scale.weight?.grams
    val liveYield = if (live) liveGrams?.let { yieldFromScale(it) } else null
    val autoYield = liveYield?.takeIf { it != capturedDose && it != clearedYield }
    val resolvedOutput = capturedOutput ?: autoYield ?: lastScaleYield
    LaunchedEffect(autoYield) {
        if (autoYield != null) lastScaleYield = autoYield
    }
    LaunchedEffect(liveYield) {
        if (liveYield != null && liveYield != clearedYield) clearedYield = null
    }
    val cupGrams = liveGrams?.let { formatScaleGrams(it) }
        ?: resolvedOutput
        ?: output.takeIf { it.isNotBlank() }
        ?: "—"
    val progress = when {
        liveGrams != null && targetOutput != null && targetOutput > 0 ->
            (liveGrams / targetOutput).toFloat().coerceIn(0f, 1f)

        elapsed > 0L -> (elapsed / 30_000f).coerceIn(0f, 1f)

        else -> 0f
    }
    val firstDrop = timer.firstDropMillis
    val flowMillis = firstDrop?.let { (elapsed - it).coerceAtLeast(0) }
    val drinkLine = listOf(beanName, style).filter { it.isNotBlank() }.joinToString("  ·  ")
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (drinkLine.isNotBlank()) {
            Text(
                drinkLine,
                color = ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
        if (output.isNotBlank()) {
            Text(
                strings.extractionTarget(output, ratio),
                color = muted,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        }
        if (live) {
            ClockButton(
                running = clock.running,
                enabled = true,
                onClick = {
                    if (clock.running) link.stopTimer() else link.startTimer()
                }
            )
        } else {
            ClockButton(
                running = timer.running,
                enabled = timer.running || elapsed < ShotTimer.MAX_MILLIS,
                onClick = {
                    clock.phoneOwns = true
                    if (timer.running) timer.pause() else timer.start()
                    frame++
                }
            )
        }
        ExtractionRing(
            time = formatTimer(elapsed),
            grams = cupGrams,
            progress = progress,
            dark = dark
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            MetricRow(
                strings.firstDropLabel,
                firstDrop?.let { "${(it / 1000.0).pretty()} s" } ?: "—"
            )
            MetricDivider()
            MetricRow(
                strings.flowTimeLabel,
                flowMillis?.let { "${(it / 1000.0).pretty()} s" } ?: "—"
            )
            MetricDivider()
            MetricRow(
                strings.currentFlowLabel,
                scale.weight?.flowText()?.let { "$it g/s" } ?: "—"
            )
        }
        FirstDropButton(
            enabled = if (live) {
                (timer.running || scaleClockRunning) && firstDrop == null
            } else {
                timer.running && firstDrop == null
            },
            onClick = {
                timer.markFirstDrop(allowPaused = live && !timer.running)
                frame++
            }
        )
        if (!live) {
            OutlinedButton(
                enabled = elapsed > 0 || timer.running,
                onClick = {
                    clock.phoneOwns = true
                    timer.reset()
                    frame++
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.timerReset) }
        }
        if (link.supported) {
            ScaleBlock(
                live = live,
                scale = scale,
                onToggle = {
                    val busy = scale.status == BookooLinkStatus.Scanning ||
                        scale.status == BookooLinkStatus.Connecting || live
                    if (busy) {
                        link.close()
                        scale = BookooLinkSnapshot()
                        clock.clear()
                    } else {
                        link.open { next ->
                            next.weight?.let { clock.accept(it.elapsedMillis, timer) }
                            if (next.status != BookooLinkStatus.Live) clock.running = false
                            scale = next
                            frame++
                        }
                    }
                    frame++
                }
            )
        }
        if (live) {
            val reading = scale.weight
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        strings.scaleSection,
                        color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    reading?.batteryPercent?.takeIf { it in 0..100 }?.let {
                        Text(strings.scaleBattery(it), color = ink)
                    }
                }
                TextButton(onClick = {
                    link.close()
                    scale = BookooLinkSnapshot()
                    clock.clear()
                    frame++
                }) { Text(strings.disconnectScale) }
            }
            Text(strings.scaleTimerHint, color = muted, fontSize = 13.sp)
            OutlinedButton(
                onClick = { link.tare() },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.scaleTare) }
            val doseText = reading?.grams?.let { doseFromScale(it) }
            OutlinedButton(
                enabled = doseText != null,
                onClick = {
                    capturedDose = doseText
                    if (capturedOutput == null && lastScaleYield == doseText) {
                        lastScaleYield = null
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.useAsDose) }
            val yieldText = reading?.grams?.let { yieldFromScale(it) }
            OutlinedButton(
                enabled = yieldText != null,
                onClick = {
                    capturedOutput = yieldText
                    clearedYield = null
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.useAsYield) }
            OutlinedButton(
                enabled = (reading?.elapsedMillis ?: 0L) > 0 || clock.running,
                onClick = { link.resetTimer() },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.scaleResetTimer) }
            capturedDose?.let {
                CapturedValue("${strings.dose}: $it g") { capturedDose = null }
            }
            resolvedOutput?.let {
                CapturedValue("${strings.yield}: $it g") {
                    capturedOutput = null
                    lastScaleYield = null
                    clearedYield = liveYield
                }
            }
            Text(
                strings.phoneClock,
                modifier = Modifier.fillMaxWidth(),
                color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            ClockButton(
                running = timer.running,
                enabled = timer.running || elapsed < ShotTimer.MAX_MILLIS,
                onClick = {
                    clock.phoneOwns = true
                    if (timer.running) timer.pause() else timer.start()
                    frame++
                }
            )
            OutlinedButton(
                enabled = elapsed > 0 || timer.running,
                onClick = {
                    clock.phoneOwns = true
                    timer.reset()
                    frame++
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(strings.timerReset) }
        }
        if (live || manualTime.isNotBlank()) {
            Field(
                label = strings.manualTime,
                value = manualTime,
                error = if (manual == ManualTime.Invalid) strings.errSeconds else null,
                saving = false,
                decimal = true
            ) { manualTime = it }
        }
        if (live && clock.phoneOwns) {
            TextButton(onClick = {
                clock.phoneOwns = false
                val millis = (scale.weight?.elapsedMillis ?: 0L)
                    .coerceAtMost(ShotTimer.MAX_MILLIS)
                timer.follow(millis)
                clock.accept(millis, timer)
                frame++
            }) { Text(strings.useScaleTime) }
        }
        firstDrop?.let {
            TextButton(onClick = {
                timer.clearFirstDrop()
                frame++
            }) { Text(strings.removeMark) }
        }
        if (elapsed >= ShotTimer.MAX_MILLIS) Text(strings.timerMaxReached)
        val stopwatchReady = elapsed >= 100 && !timer.running && !scaleClockRunning
        val canLog = manual == ManualTime.Ready ||
            (manual == ManualTime.Empty && stopwatchReady)
        Button(
            enabled = canLog,
            onClick = {
                val seconds = if (manual == ManualTime.Ready) {
                    manualTime.trim()
                } else {
                    (elapsed / 1000.0).pretty()
                }
                val drop = timer.firstDropMillis?.let { (it / 1000.0).pretty() }.orEmpty()
                val secondsValue = seconds.decimal()
                val dropFits = drop.isBlank() ||
                    drop.decimal()?.let { secondsValue != null && it <= secondsValue } == true
                onUse(seconds, if (dropFits) drop else "", capturedDose, resolvedOutput)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    fromForm -> strings.useTheseTimes
                    else -> strings.stopExtraction
                }
            )
        }
        Text(strings.timerIncludesFirstDrop, color = muted, fontSize = 13.sp)
    }
}

@Composable
private fun ExtractionRing(time: String, grams: String, progress: Float, dark: Boolean) {
    val track = if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand
    val fill = if (dark) CoffeeLook.latte else CoffeeLook.cacao
    val hole = MaterialTheme.colorScheme.background
    val ink = if (dark) MaterialTheme.colorScheme.onBackground else CoffeeLook.ink
    val muted = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else CoffeeLook.muted
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(280.dp)) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    color = fill,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            drawCircle(color = hole, radius = size.minDimension / 2 - stroke - 4.dp.toPx())
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                time,
                color = ink,
                fontSize = 55.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-1.65).sp
            )
            Text(
                "$grams g",
                color = fill,
                fontSize = 35.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                LocalStrings.current.inCup,
                color = muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    val dark = coffeeLookDark()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = if (dark) MaterialTheme.colorScheme.onSurfaceVariant else CoffeeLook.muted,
            fontSize = 15.sp
        )
        Text(
            value,
            color = if (dark) MaterialTheme.colorScheme.onBackground else CoffeeLook.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun MetricDivider() {
    val dark = coffeeLookDark()
    Box(
        Modifier.fillMaxWidth().height(1.dp).background(
            if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand
        )
    )
}

@Composable
private fun ClockButton(running: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val strings = LocalStrings.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(96.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (running) strings.stopClockTop else strings.startClockTop,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                strings.clockBottom,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FirstDropButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    ) { Text(LocalStrings.current.markFirstDrop) }
}

@Composable
private fun ScaleBlock(live: Boolean, scale: BookooLinkSnapshot, onToggle: () -> Unit) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    val name = scale.name?.takeIf { it.isNotBlank() }
    if (live) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(10.dp).background(
                    if (dark) CoffeeLook.navSelected else CoffeeLook.nav,
                    CircleShape
                )
            )
            Text(
                name?.let { strings.scaleConnected(it) } ?: strings.scaleLive,
                modifier = Modifier.padding(start = 8.dp),
                color = if (dark) CoffeeLook.navSelected else CoffeeLook.nav,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }
    } else {
        scaleStatus(strings, scale).takeIf { it.isNotBlank() }?.let { Text(it) }
        Text(strings.scaleOneConnection)
        Button(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
            val busy = scale.status == BookooLinkStatus.Scanning ||
                scale.status == BookooLinkStatus.Connecting
            Text(if (busy) strings.disconnectScale else strings.connectScale)
        }
    }
}

@Composable
private fun CapturedValue(text: String, onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text)
        TextButton(onClick = onClear) { Text(LocalStrings.current.clearValue) }
    }
}

private fun formatTimer(elapsed: Long): String =
    "${(elapsed / 60000).toString().padStart(2, '0')}:" +
        "${(elapsed / 1000 % 60).toString().padStart(2, '0')}." +
        "${elapsed / 100 % 10}"

private class ScaleClock {
    var previous: Long? = null
    var running: Boolean = false
    var phoneOwns: Boolean = false
    fun accept(millis: Long, timer: ShotTimer) {
        val capped = millis.coerceAtMost(ShotTimer.MAX_MILLIS)
        running = previous != null && capped > previous!!
        if (scaleDrivesClock(phoneOwns, previous, capped)) timer.follow(capped)
        previous = capped
    }
    fun clear() {
        previous = null
        running = false
        phoneOwns = false
    }
}

private object PreviewBookooLink : BookooLink {
    override val supported = true
    override fun open(onChange: (BookooLinkSnapshot) -> Unit) = Unit
    override fun tare() = Unit
    override fun startTimer() = Unit
    override fun stopTimer() = Unit
    override fun resetTimer() = Unit
    override fun close() = Unit
}

private val previewConnectedScale = BookooLinkSnapshot(
    status = BookooLinkStatus.Live,
    name = "Themis Ultra",
    weight = BookooWeight(
        elapsedMillis = 22_400L,
        grams = 25.8,
        flowGramsPerSecond = 1.8,
        batteryPercent = 86
    )
)

@Composable
private fun ShotTimerConnectedScalePreview(dark: Boolean) {
    MaterialTheme(
        colorScheme = if (dark) coffeeDarkColorScheme() else coffeeLightColorScheme()
    ) {
        CompositionLocalProvider(LocalStrings provides SpanishStrings) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SpanishStrings.extractionHeading,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = {}) { Text(SpanishStrings.actionBack) }
                }
                ShotTimerScreen(
                    timer = ShotTimer(initialMillis = 22_400L, initialFirstDrop = 6_200L),
                    fromForm = false,
                    beanName = "Huila",
                    style = "Latte",
                    dose = "18",
                    output = "36",
                    previewScale = previewConnectedScale,
                    previewClockRunning = true,
                    previewCapturedDose = "18.0",
                    previewCapturedOutput = null,
                    previewManualTime = "22.4",
                    onUse = { _, _, _, _ -> }
                )
            }
        }
    }
}

@Preview(
    name = "Extracción · balanza conectada",
    showBackground = true,
    widthDp = 390,
    heightDp = 1800
)
@Composable
private fun ShotTimerConnectedScaleLightPreview() {
    ShotTimerConnectedScalePreview(dark = false)
}

@Preview(
    name = "Extracción · balanza conectada · oscuro",
    showBackground = true,
    widthDp = 390,
    heightDp = 1800
)
@Composable
private fun ShotTimerConnectedScaleDarkPreview() {
    ShotTimerConnectedScalePreview(dark = true)
}

private fun scaleStatus(strings: AppStrings, scale: BookooLinkSnapshot): String {
    val name = scale.name?.takeIf { it.isNotBlank() }
    return when (scale.status) {
        BookooLinkStatus.Scanning -> strings.scaleScanning
        BookooLinkStatus.Connecting -> strings.scaleConnecting
        BookooLinkStatus.Live -> name?.let { "${strings.scaleLive} · $it" } ?: strings.scaleLive
        BookooLinkStatus.Denied -> strings.scaleDenied
        BookooLinkStatus.Missing -> strings.scaleMissing
        BookooLinkStatus.Lost -> strings.scaleLost
        BookooLinkStatus.Unavailable -> strings.scaleUnavailable
        BookooLinkStatus.Off -> ""
    }
}
