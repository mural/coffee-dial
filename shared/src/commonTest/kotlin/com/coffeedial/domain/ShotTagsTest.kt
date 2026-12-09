package com.coffeedial.domain

import com.coffeedial.backup.BackupException
import com.coffeedial.backup.BackupFormat
import com.coffeedial.backup.V1_FIXTURE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShotTagsTest {
    @Test
    fun normalizesCaseAndSearchesByEachWord() {
        assertEquals(
            listOf("Andrea", "Desayuno"),
            normalizeShotTags(listOf("  Andrea ", "andrea", "Desayuno  "))
        )
        val shot = sample(listOf("Andrea", "Desayuno"))
        assertTrue(shot.matchesTagSearch("andrea"))
        assertTrue(shot.matchesTagSearch("Desa"))
        assertTrue(shot.matchesTagSearch("andrea desayuno"))
        assertFalse(shot.matchesTagSearch("oficina"))
        assertTrue(shot.matchesTagSearch("  "))
    }

    @Test
    fun rejectsTooManyOrTooLongAndKeepsThemOffARepeat() {
        assertFalse(shotTagsAreValid(List(MAX_SHOT_TAGS + 1) { "t$it" }))
        assertFalse(shotTagsAreValid(listOf("a".repeat(MAX_TAG_LENGTH + 1))))
        val shot = sample(listOf("Andrea"))
        assertEquals(listOf("Andrea"), shot.toDraft().tags)
        assertEquals(emptyList(), shot.repeatDraft().tags)
        assertTrue(shot.copy(tags = listOf("a".repeat(41))).toDraft().errors().containsKey("tags"))
    }

    @Test
    fun backupRoundTripAcceptsOldFilesAndRejectsTagsOnAnOlderVersion() {
        val old = BackupFormat.decode(V1_FIXTURE)
        assertEquals(emptyList(), old.shots.single().tags)
        val tagged = old.copy(
            shots = listOf(old.shots.single().copy(tags = listOf("Andrea", "Desayuno")))
        )
        assertEquals(
            listOf("Andrea", "Desayuno"),
            BackupFormat.decode(BackupFormat.encode(tagged)).shots.single().tags
        )
        assertFailsWith<BackupException> {
            BackupFormat.encode(tagged.copy(schemaVersion = 19))
        }
    }

    private fun sample(tags: List<String>) = Shot(
        "shot", Bean("bean", "Brasil", ""), 1L,
        18.0, 36.0, 28.0, "12", null, null, null, "", 4,
        tags = tags
    )
}
