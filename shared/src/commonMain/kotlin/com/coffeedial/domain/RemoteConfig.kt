package com.coffeedial.domain

import com.coffeedial.photos.BeanPhoto
import kotlinx.serialization.Serializable

@Serializable
data class RemoteConfig(val homeBeanPhoto: Boolean = false)

fun showHomeBeanPhoto(enabled: Boolean, photo: BeanPhoto?): Boolean =
    enabled && !photo?.jpeg.isNullOrBlank()
