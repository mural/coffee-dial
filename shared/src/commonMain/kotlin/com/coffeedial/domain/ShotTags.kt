package com.coffeedial.domain

import kotlinx.serialization.json.Json

const val MAX_SHOT_TAGS = 12
const val MAX_TAG_LENGTH = 40

/** Trim, collapse spaces, and keep the first spelling of each tag. */
fun normalizeShotTags(values: List<String>): List<String> {
    val seen = linkedSetOf<String>()
    val result = mutableListOf<String>()
    for (raw in values) {
        val tag = raw.trim().replace(Regex("\\s+"), " ")
        if (tag.isEmpty() || !seen.add(tag.lowercase())) continue
        result += tag
    }
    return result
}

fun shotTagsAreValid(tags: List<String>): Boolean {
    if (tags.size > MAX_SHOT_TAGS) return false
    if (tags.any { it.length > MAX_TAG_LENGTH || it.isBlank() || it != it.trim() }) return false
    if (tags.any { Regex("\\s{2,}").containsMatchIn(it) }) return false
    return tags.map { it.lowercase() }.distinct().size == tags.size
}

fun Shot.matchesTagSearch(query: String): Boolean = matchesTagSearch(tags, query)

fun matchesTagSearch(tags: List<String>, query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val folded = tags.map { it.lowercase() }
    return words.all { word -> folded.any { tag -> tag.contains(word) } }
}

fun encodeShotTags(tags: List<String>): String? {
    val normalized = normalizeShotTags(tags)
    return if (normalized.isEmpty()) null else Json.encodeToString(normalized)
}

fun decodeShotTags(stored: String?): List<String> = if (stored.isNullOrBlank()) {
    emptyList()
} else {
    normalizeShotTags(Json.decodeFromString(stored))
}
