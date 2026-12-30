package com.coffeedial.telemetry

import com.coffeedial.domain.RemoteConfig
import com.coffeedial.sync.httpGetText
import com.coffeedial.sync.httpPostJson
import kotlinx.serialization.json.Json

internal const val TELEMETRY_ORIGIN = "https://auth-coffee.muralooo.win"

private val json = Json { ignoreUnknownKeys = true }

internal suspend fun trackEvent(
    name: String,
    post: suspend (String, String, Map<String, String>) -> String = ::httpPostJson
) {
    if (name != "app_open" && name != "shot_saved" && name != "home_viewed") return
    runCatching { post("$TELEMETRY_ORIGIN/api/events", """{"name":"$name"}""", emptyMap()) }
}

internal suspend fun loadRemoteConfig(
    get: suspend (String, Map<String, String>) -> String = ::httpGetText
): RemoteConfig = runCatching {
    json.decodeFromString<RemoteConfig>(get("$TELEMETRY_ORIGIN/api/config", emptyMap()))
}.getOrDefault(RemoteConfig())
