package com.coffeedial.telemetry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class TelemetryTest {
    @Test fun postsOnlyTheEventName() = runTest {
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

    @Test fun ignoresUnknownEventsAndFailedConfig() = runTest {
        var posted = false
        trackEvent("login") { _, _, _ ->
            posted = true
            """{"ok":true}"""
        }
        assertFalse(posted)
        val config = loadRemoteConfig { _, _ -> error("offline") }
        assertFalse(config.homeBeanPhoto)
        val enabled = loadRemoteConfig { url, _ ->
            assertEquals("https://auth-coffee.muralooo.win/api/config", url)
            """{"homeBeanPhoto":true}"""
        }
        assertTrue(enabled.homeBeanPhoto)
    }
}
