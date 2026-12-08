package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.delay

@Composable
fun ShotTimerScreen(
    timer: ShotTimer,
    fromForm: Boolean,
    onUse: (String, String, String?, String?) -> Unit
) {
    var frame by remember { mutableLongStateOf(0L) }
    val elapsed = remember(frame) { timer.elapsedMillis }
    val link = remember { bookooLink() }
    var scale by remember { mutableStateOf(BookooLinkSnapshot()) }
    val clock = remember { ScaleClock() }
    var dose by remember { mutableStateOf<String?>(null) }
    var output by remember { mutableStateOf<String?>(null) }
    var manualTime by remember { mutableStateOf("") }
    DisposableEffect(link) { onDispose { link.close() } }
    LaunchedEffect(timer.running) {
        while (timer.running) {
            delay(50)
            if (timer.elapsedMillis >= ShotTimer.MAX_MILLIS) timer.pause()
            frame++
        }
    }
    val strings = LocalStrings.current
    val live = scale.status == BookooLinkStatus.Live
    val manual = manualShotTime(manualTime)
    val scaleClockRunning = live && !clock.phoneOwns && clock.running
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(strings.shotTimerTitle, style = MaterialTheme.typography.headlineLarge)
        Text(strings.shotTimerHint)
        if (link.supported) {
            CoffeeSection(strings.connectScale) {
                scaleStatus(strings, scale).takeIf { it.isNotBlank() }?.let { Text(it) }
                if (!live) Text(strings.scaleOneConnection)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val busy = scale.status == BookooLinkStatus.Scanning ||
                        scale.status == BookooLinkStatus.Connecting || live
                    Button(onClick = {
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
                    }) { Text(if (busy) strings.disconnectScale else strings.connectScale) }
                }
                scale.weight?.let { reading ->
                    Text(
                        "${strings.scaleWeight} ${formatScaleGrams(reading.grams)} g",
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Monospace
                    )
                    reading.flowText()?.let { Text(strings.scaleFlow(it)) }
                    if (reading.batteryPercent in
                        0..100
                    ) {
                        Text(strings.scaleBattery(reading.batteryPercent))
                    }
                    Text(strings.scaleTimerHint)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { link.tare() }) { Text(strings.scaleTare) }
                        val doseText = doseFromScale(reading.grams)
                        Button(enabled = doseText != null, onClick = { dose = doseText }) {
                            Text(strings.useAsDose)
                        }
                        val yieldText = yieldFromScale(reading.grams)
                        Button(enabled = yieldText != null, onClick = { output = yieldText }) {
                            Text(strings.useAsYield)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = {
                            if (clock.running) link.stopTimer() else link.startTimer()
                        }) {
                            Text(
                                if (clock.running) strings.scaleStopTimer else strings.scaleStartTimer
                            )
                        }
                        OutlinedButton(
                            enabled = reading.elapsedMillis > 0 || clock.running,
                            onClick = { link.resetTimer() }
                        ) { Text(strings.scaleResetTimer) }
                    }
                }
                dose?.let {
                    Text("${strings.dose}: $it g")
                    TextButton(onClick = { dose = null }) { Text(strings.clearValue) }
                }
                output?.let {
                    Text("${strings.yield}: $it g")
                    TextButton(onClick = { output = null }) { Text(strings.clearValue) }
                }
            }
        }
        CoffeeSection(strings.extractionRunning) {
            Text(
                "${(elapsed / 60000).toString().padStart(2, '0')}:" +
                    "${(elapsed / 1000 % 60).toString().padStart(2, '0')}.${elapsed / 100 % 10}",
                style = MaterialTheme.typography.displayLarge,
                fontFamily = FontFamily.Monospace
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(enabled = timer.running || elapsed < ShotTimer.MAX_MILLIS, onClick = {
                    clock.phoneOwns = true
                    if (timer.running) timer.pause() else timer.start()
                    frame++
                }) {
                    Text(
                        if (timer.running) {
                            strings.timerPause
                        } else if (elapsed == 0L) {
                            strings.timerStart
                        } else {
                            strings.timerResume
                        }
                    )
                }
                OutlinedButton(enabled = elapsed > 0 || timer.running, onClick = {
                    clock.phoneOwns = true
                    timer.reset()
                    frame++
                }) { Text(strings.timerReset) }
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
            OutlinedButton(
                enabled = (timer.running || scaleClockRunning) && timer.firstDropMillis == null,
                onClick = {
                    timer.markFirstDrop(allowPaused = !timer.running)
                    frame++
                }
            ) { Text(strings.markFirstDrop) }
            timer.firstDropMillis?.let {
                Text(
                    strings.firstDropAt((it / 1000.0).pretty()),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = {
                    timer.clearFirstDrop()
                    frame++
                }) { Text(strings.removeMark) }
            }
            if (elapsed >= ShotTimer.MAX_MILLIS) Text(strings.timerMaxReached)
        }

        CoffeeSection(strings.logTheExtraction) {
            val stopwatchReady = elapsed >= 100 && !timer.running && !scaleClockRunning
            val canLog = manual == ManualTime.Ready ||
                (manual == ManualTime.Empty && stopwatchReady)
            Button(enabled = canLog, onClick = {
                val seconds = if (manual == ManualTime.Ready) {
                    manualTime.trim()
                } else {
                    (elapsed / 1000.0).pretty()
                }
                val drop = timer.firstDropMillis?.let { (it / 1000.0).pretty() }.orEmpty()
                val secondsValue = seconds.decimal()
                val dropFits = drop.isBlank() ||
                    drop.decimal()?.let { secondsValue != null && it <= secondsValue } == true
                onUse(seconds, if (dropFits) drop else "", dose, output)
            }) {
                Text(if (fromForm) strings.useTheseTimes else strings.logShotWithTimes)
            }
            Text(strings.timerIncludesFirstDrop)
        }
    }
}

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
