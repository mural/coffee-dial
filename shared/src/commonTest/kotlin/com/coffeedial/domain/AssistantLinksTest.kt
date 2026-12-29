package com.coffeedial.domain

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AssistantLinksTest {
    @Test fun claudeOpensTheCustomConnectorWithThisServer() {
        assertEquals(
            "https://claude.ai/customize/connectors?modal=add-custom-connector" +
                "&connectorName=Coffee%20Dial" +
                "&connectorUrl=https%3A%2F%2Fauth-coffee.muralooo.win%2Fmcp",
            AssistantLinks.claude()
        )
    }

    @Test fun cursorInstallCarriesOnlyTheServerAddress() {
        val url = AssistantLinks.cursor()
        val config = url.substringAfter("config=").replace("%3D", "=")
        val decoded = Base64.decode(config).decodeToString()
        assertEquals("https://cursor.com/install-mcp?name=coffee-dial&", url.substringBefore("config="))
        assertEquals("""{"url":"https://auth-coffee.muralooo.win/mcp"}""", decoded)
    }

    @Test fun chatGptOpensThePluginPage() {
        assertEquals("https://chatgpt.com/plugins", AssistantLinks.chatGpt())
    }

    @Test fun publicPagesLiveOnTheWebApp() {
        assertEquals("https://coffee.muralooo.win/mcp.html", AssistantLinks.CONNECT_PAGE)
        assertEquals("https://coffee.muralooo.win/privacidad.html", AssistantLinks.PRIVACY_PAGE)
    }

    @Test fun assistantFollowsTheAccountEmail() {
        assertTrue(AssistantLinks.connects("persona@correo.com"))
        assertTrue(AssistantLinks.connects("  persona@correo.com  "))
        assertFalse(AssistantLinks.connects(null))
        assertFalse(AssistantLinks.connects("   "))
    }
}
