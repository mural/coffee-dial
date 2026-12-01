package com.coffeedial.domain

import kotlinx.serialization.Serializable

@Serializable
data class Scale(
    val id: String,
    val name: String,
    val brandModel: String = "",
    val notes: String = ""
)

data class ScaleDraft(val name: String = "", val brandModel: String = "", val notes: String = "") {
    fun isValid() =
        name.isNotBlank() && name.length <= 200 && brandModel.length <= 200 && notes.length <= 2000
}
