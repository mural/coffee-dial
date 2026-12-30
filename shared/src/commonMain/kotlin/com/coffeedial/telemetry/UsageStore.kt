package com.coffeedial.telemetry

internal expect fun readUsageBucket(): String?

internal expect fun writeUsageBucket(variant: String)
