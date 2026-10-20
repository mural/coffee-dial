package com.coffeedial.domain

import com.coffeedial.backup.BackupFormat
import com.coffeedial.data.SnapshotRepository
import com.coffeedial.data.SnapshotStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class GrinderProfileTest {
    private fun store() = object : SnapshotStore {
        var value: String? = null
        override suspend fun read() = value
        override suspend fun compareAndSet(expected: String?, next: String): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    @Test fun profileSurvivesReopenAndBackup() = runTest {
        val store = store()
        val repo = SnapshotRepository.open(store)
        repo.saveGrinder(GrinderDraft("G5", "Eléctrico", "STEPLESS", "Zero at burr touch"))
        val saved = BackupFormat.decode(repo.exportBackup()).grinders.single()
        assertEquals("STEPLESS", saved.adjustmentMode)
        assertEquals("Zero at burr touch", saved.calibration)
        assertEquals(
            saved,
            BackupFormat.decode(SnapshotRepository.open(store).exportBackup()).grinders.single()
        )
        repo.updateGrinder(saved.id, GrinderDraft("G5", "Eléctrico", "CLICKS", "New zero"))
        assertEquals(
            "CLICKS",
            BackupFormat.decode(repo.exportBackup()).grinders.single().adjustmentMode
        )
        val backup = BackupFormat.decode(repo.exportBackup())
        assertFails { BackupFormat.encode(backup.copy(schemaVersion = 15)) }
        assertFails {
            BackupFormat.encode(
                backup.copy(grinders = listOf(saved.copy(adjustmentMode = "UNKNOWN")))
            )
        }
        val legacy = backup.copy(
            schemaVersion = 15,
            grinders = listOf(saved.copy(adjustmentMode = null, calibration = null))
        )
        assertNull(
            BackupFormat.decode(BackupFormat.encode(legacy)).grinders.single().adjustmentMode
        )
    }

    @Test fun remembersOnlySameBeanAndGrinderWithoutChangingDraft() {
        val bean = Bean("bean", "Brasil", "Roaster")
        val shot =
            Shot("s", bean, 1, 18.0, 36.0, 25.0, "Stepless: 2.5", null, null, null, "", 4, grinderId = "g")
        val draft =
            ShotDraft(
                beanName = bean.name,
                roaster = bean.roaster,
                grinderId = "g",
                grind = "Recipe setting"
            )
        assertEquals(
            "Stepless: 3",
            rememberedGrind(
                draft,
                listOf(bean),
                listOf(shot, shot.copy(id = "new", createdAt = 2, grind = "Stepless: 3"))
            )
        )
        assertEquals("Recipe setting", draft.grind)
        assertNull(rememberedGrind(draft.copy(grinderId = "other"), listOf(bean), listOf(shot)))
        assertNull(rememberedGrind(draft, listOf(bean, bean.copy(id = "duplicate")), listOf(shot)))
        assertNull(rememberedGrind(draft, listOf(bean), emptyList()))
    }
}
