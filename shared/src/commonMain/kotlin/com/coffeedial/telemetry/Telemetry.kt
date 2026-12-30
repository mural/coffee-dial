package com.coffeedial.telemetry

import com.coffeedial.domain.RemoteConfig
import com.coffeedial.domain.USAGE_VARIANTS
import com.coffeedial.domain.resolveUsageVariant
import com.coffeedial.sync.httpGetText
import com.coffeedial.sync.httpPostJson
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json

internal const val TELEMETRY_ORIGIN = "https://auth-coffee.muralooo.win"

internal val USAGE_EVENTS = setOf(
    "app_open", "home_viewed", "shot_saved",
    "track_viewed", "improve_viewed", "account_viewed",
    "history_viewed", "beans_viewed", "analysis_viewed",
    "recipes_viewed", "timer_viewed", "shot_form_viewed",
    "shot_detail_viewed", "assistant_viewed", "tips_viewed",
    "backup_viewed",
    "shot_started", "timer_started", "recipe_saved"
)

private val json = Json { ignoreUnknownKeys = true }
private var assignedUsageVariant: String? = null
private var usageReady = CompletableDeferred<Unit>()

internal fun screenUsageEvent(screen: String): String? = when (screen) {
    "home" -> null
    "track" -> "track_viewed"
    "improve" -> "improve_viewed"
    "account" -> "account_viewed"
    "history" -> "history_viewed"
    "beans", "bean" -> "beans_viewed"
    "analysis" -> "analysis_viewed"
    "recipes" -> "recipes_viewed"
    "timer" -> "timer_viewed"
    "new", "edit" -> "shot_form_viewed"
    "detail" -> "shot_detail_viewed"
    "assistant" -> "assistant_viewed"
    "tips" -> "tips_viewed"
    "backup" -> "backup_viewed"
    else -> null
}

internal fun applyRemoteUsage(
    config: RemoteConfig,
    stored: String? = readUsageBucket(),
    persist: (String) -> Unit = ::writeUsageBucket,
    next: () -> String = { USAGE_VARIANTS.elementAt(Random.nextInt(USAGE_VARIANTS.size)) }
) {
    assignedUsageVariant = resolveUsageVariant(config.usageVariant, stored, next)
    if (config.usageVariant == "split") {
        assignedUsageVariant?.let(persist)
    }
    usageReady.complete(Unit)
}

internal fun resetUsageTelemetry() {
    assignedUsageVariant = null
    if (usageReady.isCompleted) usageReady = CompletableDeferred()
}

internal suspend fun trackEvent(
    name: String,
    post: suspend (String, String, Map<String, String>) -> String = ::httpPostJson
) {
    if (name !in USAGE_EVENTS) return
    usageReady.await()
    val variant = assignedUsageVariant
    val body = if (variant == null) {
        """{"name":"$name"}"""
    } else {
        """{"name":"$name","variant":"$variant"}"""
    }
    runCatching { post("$TELEMETRY_ORIGIN/api/events", body, emptyMap()) }
}

internal suspend fun loadRemoteConfig(
    get: suspend (String, Map<String, String>) -> String = ::httpGetText
): RemoteConfig = runCatching {
    json.decodeFromString<RemoteConfig>(get("$TELEMETRY_ORIGIN/api/config", emptyMap()))
}.getOrDefault(RemoteConfig())
