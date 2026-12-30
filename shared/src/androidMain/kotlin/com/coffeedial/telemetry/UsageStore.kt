package com.coffeedial.telemetry

import android.content.Context

private const val PREFS = "coffee_settings"
private const val USAGE_KEY = "usage_variant"

private val androidContext: Context?
    get() = try {
        val field = Class.forName("com.coffeedial.ui.ThemeStoreKt")
            .getDeclaredField("themeContext")
        field.isAccessible = true
        field.get(null) as? Context
    } catch (_: Exception) {
        null
    }

internal actual fun readUsageBucket(): String? = androidContext
    ?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    ?.getString(USAGE_KEY, null)

internal actual fun writeUsageBucket(variant: String) {
    androidContext
        ?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        ?.edit()
        ?.putString(USAGE_KEY, variant)
        ?.apply()
}
