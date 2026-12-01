package com.coffeedial.domain

import com.coffeedial.backup.BackupFormat
import com.coffeedial.data.SnapshotRepository
import com.coffeedial.data.SnapshotStore
import com.coffeedial.sync.SyncDocument
import com.coffeedial.sync.mergeSync
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ScaleTest {
    private fun store() = object : SnapshotStore {
        var value: String? = null
        override suspend fun read() = value
        override suspend fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    @Test fun scalesSurviveReopenImportAndRemoval() = runTest {
        val store = store()
        val repo = SnapshotRepository.open(store)
        repo.saveScale(null, ScaleDraft("Themis Ultra", "BOOKOO", "Manual"))
        val scale = repo.scales.value.single()
        assertEquals(scale, SnapshotRepository.open(store).scales.value.single())
        repo.saveScale(scale.id, ScaleDraft(scale.name, scale.brandModel, "Updated"))
        val backup = repo.exportBackup()
        val other = SnapshotRepository.open(store())
        val preview = other.prepareImport(backup)
        assertEquals(1, preview.summary.newScales)
        other.importBackup(preview)
        assertEquals("Updated", other.scales.value.single().notes)
        assertEquals(0, other.prepareImport(backup).summary.newScales)
        repo.deleteScale(scale.id)
        assertTrue(SnapshotRepository.open(store).scales.value.isEmpty())
        other.replaceWithBackup(repo.exportBackup())
        assertTrue(other.scales.value.isEmpty())
    }

    @Test fun validationVersioningAndConflicts() {
        val old = BackupFormat.create(emptyList(), emptyList()).copy(schemaVersion = 18)
        assertTrue(BackupFormat.decode(BackupFormat.encode(old)).scales.isEmpty())
        val base = old.copy(schemaVersion = 19, scales = listOf(Scale("s", "Ultra")))
        assertFails { BackupFormat.encode(base.copy(schemaVersion = 18)) }
        assertFails { BackupFormat.encode(base.copy(scales = listOf(Scale("s", " ")))) }
        val local = base.copy(scales = listOf(base.scales.single().copy(notes = "mine")))
        val remote = base.copy(scales = listOf(base.scales.single().copy(notes = "theirs")))
        assertEquals(
            "scales",
            mergeSync(base, local, SyncDocument(backup = remote)).conflicts.single().kind
        )
        val deleted =
            SyncDocument(
                backup = base.copy(scales = emptyList()),
                deleted = mapOf("scales" to listOf("s"))
            )
        assertTrue(mergeSync(base, base, deleted).backup.scales.isEmpty())
    }
}
