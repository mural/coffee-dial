package com.coffeedial.telemetry

import com.coffeedial.domain.RemoteConfig
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class TelemetryTest {
    @AfterTest fun reset() {
        resetUsageTelemetry()
    }

    @Test fun postsOnlyTheEventName() = runTest {
        applyRemoteUsage(RemoteConfig(), stored = null, persist = {})
        var url = ""
        var body = ""
        trackEvent("home_viewed") { requestUrl, jsonBody, _ ->
            url = requestUrl
            body = jsonBody
            """{"ok":true}"""
        }
        assertEquals("https://auth-coffee.muralooo.win/api/events", url)
        assertEquals("""{"name":"home_viewed"}""", body)
        assertFalse(body.contains("email"))
        assertFalse(body.contains("notes"))
    }

    @Test fun includesAssignedVariantAndNewScreenEvents() = runTest {
        applyRemoteUsage(RemoteConfig(usageVariant = "B"), stored = null, persist = {})
        var body = ""
        trackEvent("track_viewed") { _, jsonBody, _ ->
            body = jsonBody
            """{"ok":true}"""
        }
        assertEquals("""{"name":"track_viewed","variant":"B"}""", body)
        trackEvent("shot_started") { _, jsonBody, _ ->
            body = jsonBody
            """{"ok":true}"""
        }
        assertEquals("""{"name":"shot_started","variant":"B"}""", body)
    }

    @Test fun ignoresUnknownEventsAndFailedConfig() = runTest {
        applyRemoteUsage(RemoteConfig(), stored = null, persist = {})
        var posted = false
        trackEvent("login") { _, _, _ ->
            posted = true
            """{"ok":true}"""
        }
        assertFalse(posted)
        val config = loadRemoteConfig { _, _ -> error("offline") }
        assertFalse(config.homeBeanPhoto)
        assertNull(config.usageVariant)
        val enabled = loadRemoteConfig { url, _ ->
            assertEquals("https://auth-coffee.muralooo.win/api/config", url)
            """{"homeBeanPhoto":true,"usageVariant":"split"}"""
        }
        assertTrue(enabled.homeBeanPhoto)
        assertEquals("split", enabled.usageVariant)
    }

    @Test fun mapsMainScreensWithoutRepeatingHome() {
        assertNull(screenUsageEvent("home"))
        assertEquals("track_viewed", screenUsageEvent("track"))
        assertEquals("history_viewed", screenUsageEvent("history"))
        assertEquals("shot_form_viewed", screenUsageEvent("new"))
        assertEquals("shot_form_viewed", screenUsageEvent("edit"))
        assertEquals("beans_viewed", screenUsageEvent("bean"))
        assertNull(screenUsageEvent("admin"))
    }
}
