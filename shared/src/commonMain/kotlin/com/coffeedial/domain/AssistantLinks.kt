package com.coffeedial.domain

import kotlin.io.encoding.Base64

/** Public links that open an assistant with the Coffee Dial server already filled in. */
object AssistantLinks {
    const val SERVER_URL = "https://auth-coffee.muralooo.win/mcp"
    const val CONNECT_PAGE = "https://coffee.muralooo.win/mcp.html"
    const val PRIVACY_PAGE = "https://coffee.muralooo.win/privacidad.html"

    fun claude(serverUrl: String = SERVER_URL): String {
        val name = percentEncode("Coffee Dial")
        val server = percentEncode(serverUrl)
        return "https://claude.ai/customize/connectors" +
            "?modal=add-custom-connector&connectorName=$name&connectorUrl=$server"
    }

    fun cursor(serverUrl: String = SERVER_URL): String {
        val config = percentEncode(Base64.encode("""{"url":"$serverUrl"}""".encodeToByteArray()))
        return "https://cursor.com/install-mcp?name=coffee-dial&config=$config"
    }

    fun chatGpt(): String = "https://chatgpt.com/plugins"

    /** The cloud diary follows the account email. Google and Apple with that email share it. */
    fun connects(email: String?): Boolean = !email?.trim().isNullOrEmpty()

    private fun percentEncode(value: String): String = buildString {
        for (char in value) {
            val plain = char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-_.~"
            if (plain) append(char) else append("%${char.code.toString(16).uppercase().padStart(2, '0')}")
        }
    }
}
