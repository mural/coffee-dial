package com.coffeedial.telemetry

import platform.Foundation.NSUserDefaults

private const val USAGE_KEY = "coffee_usage_variant"

internal actual fun readUsageBucket(): String? =
    NSUserDefaults.standardUserDefaults.stringForKey(USAGE_KEY)

internal actual fun writeUsageBucket(variant: String) {
    NSUserDefaults.standardUserDefaults.setObject(variant, forKey = USAGE_KEY)
}
