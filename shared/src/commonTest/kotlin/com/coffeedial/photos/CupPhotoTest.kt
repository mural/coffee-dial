package com.coffeedial.photos

import com.coffeedial.backup.BackupCupV1
import com.coffeedial.backup.BackupFormat
import com.coffeedial.data.SnapshotRepository
import com.coffeedial.data.SnapshotStore
import com.coffeedial.domain.CupDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class CupPhotoTest {
    @Test fun backupAndSnapshotPreserveAndRemovePhoto() = runTest {
        val store = object : SnapshotStore {
            var value: String? = null
            override suspend fun read() = value
            override suspend fun compareAndSet(expected: String?, next: String): Boolean {
                if (value != expected) return false
                value = next
                return true
            }
        }
        val repo = SnapshotRepository.open(store)
        repo.saveCup(CupDraft("Cup", "100", "200", referencePhoto))
        val cup = repo.cups.value.single()
        assertEquals(referencePhoto, SnapshotRepository.open(store).cups.value.single().photo)
        val backup = BackupFormat.decode(repo.exportBackup())
        assertEquals(referencePhoto, backup.cups.single().photo)
        assertFails { BackupFormat.encode(backup.copy(schemaVersion = 17)) }
        assertFails {
            BackupFormat.encode(
                backup.copy(
                    cups = listOf(
                        backup.cups.single().copy(photo = referencePhoto.copy(jpeg = null))
                    )
                )
            )
        }
        val legacy = backup.copy(schemaVersion = 17, cups = listOf(BackupCupV1(cup.id, cup.name)))
        assertNull(BackupFormat.decode(BackupFormat.encode(legacy)).cups.single().photo)
        repo.updateCup(cup.id, CupDraft("Cup", "100", "200"))
        assertNull(SnapshotRepository.open(store).cups.value.single().photo)
    }
}
