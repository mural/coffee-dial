package com.coffeedial.domain

import com.coffeedial.photos.BeanPhoto
import kotlinx.serialization.Serializable

@Serializable
data class RemoteConfig(val homeBeanPhoto: Boolean = false, val usageVariant: String? = null)

val USAGE_VARIANTS = setOf("A", "B", "C")

fun showHomeBeanPhoto(enabled: Boolean, photo: BeanPhoto?): Boolean =
    enabled && !photo?.jpeg.isNullOrBlank()

fun resolveUsageVariant(flag: String?, stored: String?, next: () -> String): String? = when (flag) {
    "A", "B", "C" -> flag
    "split" -> stored?.takeIf { it in USAGE_VARIANTS } ?: next().takeIf { it in USAGE_VARIANTS }
    else -> null
}
