package com.coffeedial.telemetry

import kotlinx.browser.localStorage

private const val USAGE_KEY = "coffee_usage_variant"

internal actual fun readUsageBucket(): String? = try {
    localStorage.getItem(USAGE_KEY)
} catch (_: Exception) {
    null
}

internal actual fun writeUsageBucket(variant: String) {
    try {
        localStorage.setItem(USAGE_KEY, variant)
    } catch (_: Exception) {
        // Private mode can block storage. The assignment still applies for this visit.
    }
}
