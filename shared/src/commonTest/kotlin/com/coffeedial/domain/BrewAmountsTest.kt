package com.coffeedial.domain

import com.coffeedial.backup.BackupException
import com.coffeedial.backup.BackupFormat
import com.coffeedial.sync.BrewAmountsConflict
import com.coffeedial.sync.SyncCheckpoint
import com.coffeedial.sync.SyncDocument
import com.coffeedial.sync.mergeSync
import com.coffeedial.sync.planResolution
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BrewAmountsTest {
    @Test
    fun emptyDefaultsKeepTheUsualStartingShot() {
        assertEquals(ShotDraft(), ShotDraft().withBrewAmounts(BrewAmounts()))
        assertEquals(
            ShotDraft(),
            emptyList<BrewDefault>().newShot(
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList()
            )
        )
    }

    @Test
    fun doseKeepsTheStartingRatioAndWaterMilkFillEmptyFields() {
        val draft = ShotDraft().withBrewAmounts(
            BrewAmounts(doseGrams = 20.0, waterMl = 40.0, milkMl = 80.0)
        )
        assertEquals("20", draft.dose)
        assertEquals("40", draft.output)
        assertEquals("40", draft.extraWater)
        assertEquals("80", draft.milk)
        assertEquals(
            "18",
            ShotDraft().withBrewAmounts(BrewAmounts(waterMl = 30.0)).dose
        )
    }

    @Test
    fun draftRejectsOutOfRangeValuesAndBlankMeansUnset() {
        assertTrue(BrewAmountsDraft("0", "40", "80").errors().containsKey("doseGrams"))
        assertTrue(BrewAmountsDraft("18", "0.5", "").errors().containsKey("waterMl"))
        assertTrue(BrewAmountsDraft("", "", "1000").errors().containsKey("milkMl"))
        assertEquals(BrewAmounts(), BrewAmountsDraft().toAmounts())
        assertEquals(
            BrewAmounts(18.5, 40.0, null),
            BrewAmountsDraft("18,5", "40", "").toAmounts()
        )
    }

    @Test
    fun oldBackupsHaveNoAmountsAndNewOnesRejectInvalidOrOlderVersions() {
        val old = BackupFormat.create(emptyList(), emptyList()).copy(schemaVersion = 20)
        assertTrue(BackupFormat.decode(BackupFormat.encode(old)).brewAmounts.isEmpty())
        val next = old.copy(
            schemaVersion = 21,
            brewAmounts = BrewAmounts(doseGrams = 19.0, waterMl = 50.0)
        )
        assertEquals(next.brewAmounts, BackupFormat.decode(BackupFormat.encode(next)).brewAmounts)
        assertFailsWith<BackupException> { BackupFormat.encode(next.copy(schemaVersion = 20)) }
        assertFailsWith<BackupException> {
            BackupFormat.encode(next.copy(brewAmounts = BrewAmounts(doseGrams = 0.0)))
        }
    }

    @Test
    fun concurrentAmountEditsRequireResolution() {
        val base = BackupFormat.create(emptyList(), emptyList())
        val local = base.copy(brewAmounts = BrewAmounts(doseGrams = 18.0))
        val remote = SyncDocument(backup = base.copy(brewAmounts = BrewAmounts(doseGrams = 20.0)))
        val conflict = mergeSync(base, local, remote).conflicts.single()
        assertTrue(conflict is BrewAmountsConflict)
        val resolved = planResolution(
            local,
            SyncCheckpoint("test", SyncDocument(backup = base)),
            remote,
            conflict,
            false,
            "test"
        )
        assertEquals(remote.backup.brewAmounts, resolved.backup.brewAmounts)
        val waterOnly = local.copy(brewAmounts = BrewAmounts(waterMl = 30.0))
        assertEquals(
            waterOnly.brewAmounts,
            mergeSync(local, waterOnly, SyncDocument(backup = local)).backup.brewAmounts
        )
    }
}
