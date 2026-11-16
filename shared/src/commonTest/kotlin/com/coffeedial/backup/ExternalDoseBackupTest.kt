package com.coffeedial.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ExternalDoseBackupTest {
    @Test
    fun olderBackupsLeaveOutsideUseEmptyAndVersion17RoundTripsIt() {
        val old = BackupFormat.decode(V1_FIXTURE)
        assertNull(old.beans.single().externalDoseGrams)
        val withUse = old.copy(
            beans = listOf(old.beans.single().copy(externalDoseGrams = 36.0))
        )
        val decoded = BackupFormat.decode(BackupFormat.encode(withUse))
        assertEquals(BackupFormat.CURRENT_VERSION, decoded.schemaVersion)
        assertEquals(36.0, decoded.beans.single().externalDoseGrams)
        val zero = BackupFormat.decode(
            BackupFormat.encode(
                withUse.copy(beans = listOf(old.beans.single().copy(externalDoseGrams = 0.0)))
            )
        )
        assertEquals(0.0, zero.beans.single().externalDoseGrams)
        assertFailsWith<BackupException> {
            BackupFormat.encode(withUse.copy(schemaVersion = 16))
        }
        listOf(-1.0, Double.NaN, 100_001.0).forEach { grams ->
            assertFailsWith<BackupException> {
                BackupFormat.encode(
                    withUse.copy(
                        beans = listOf(old.beans.single().copy(externalDoseGrams = grams))
                    )
                )
            }
        }
        val labeledOld = BackupFormat.encode(withUse).replace(
            "\"schemaVersion\": ${BackupFormat.CURRENT_VERSION}",
            "\"schemaVersion\": 16"
        )
        assertFailsWith<BackupException> { BackupFormat.decode(labeledOld) }
    }
}
