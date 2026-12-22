package com.coffeedial.data

import com.coffeedial.backup.BackupBeanV1
import com.coffeedial.backup.BackupCupV1
import com.coffeedial.backup.BackupException
import com.coffeedial.backup.BackupFormat
import com.coffeedial.backup.BackupMachineV1
import com.coffeedial.backup.BackupShotV1
import com.coffeedial.domain.CupDraft
import com.coffeedial.domain.MachineDraft
import com.coffeedial.domain.ShotDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SnapshotRepositoryTest {
    @Test fun tagsPersistAcrossReopenUpdateAndBackup() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        repo.save(ShotDraft(tags = listOf(" Andrea ", "Desayuno")))
        assertEquals(
            listOf("Andrea", "Desayuno"),
            SnapshotRepository.open(store).history.value.single().tags
        )
        val shot = repo.history.value.single()
        repo.update(shot.id, ShotDraft())
        assertEquals(
            emptyList(),
            BackupFormat.decode(repo.exportBackup()).shots.single().tags
        )
    }

    @Test fun foamPersistsAcrossReopenUpdateAndBackup() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        repo.save(ShotDraft(milk = "60", milkFoam = com.coffeedial.domain.MilkFoam.MEDIUM))
        val shot = SnapshotRepository.open(store).history.value.single()
        assertEquals(com.coffeedial.domain.MilkFoam.MEDIUM, shot.milkFoam)
        repo.update(shot.id, ShotDraft(milk = "60", milkFoam = com.coffeedial.domain.MilkFoam.NONE))
        assertEquals(
            com.coffeedial.domain.MilkFoam.NONE,
            BackupFormat.decode(repo.exportBackup()).shots.single().milkFoam
        )
        repo.update(shot.id, ShotDraft(milk = "60"))
        assertNull(SnapshotRepository.open(store).history.value.single().milkFoam)
    }

    @Test
    fun legacyTasteScalesOnceOnOpenAndStaysMigratedAfterSave() = runTest {
        val store = Store()
        val old = BackupFormat.decode(com.coffeedial.backup.V1_FIXTURE).let { backup ->
            backup.copy(
                schemaVersion = 13,
                shots = listOf(
                    backup.shots.single().copy(
                        taste = com.coffeedial.domain.TasteProfile(body = 9, bitterness = 3)
                    )
                )
            )
        }
        store.text = BackupFormat.encode(old)
        val repo = SnapshotRepository.open(store)
        assertEquals(5, repo.history.value.single().taste?.body)
        assertEquals(2, repo.history.value.single().taste?.bitterness)
        repo.save(com.coffeedial.domain.ShotDraft())
        val reopened = SnapshotRepository.open(store)
        assertEquals(5, reopened.history.value.find { it.id == old.shots.single().id }?.taste?.body)
        assertEquals(
            BackupFormat.CURRENT_VERSION,
            BackupFormat.decode(reopened.exportBackup()).schemaVersion
        )
    }

    @Test
    fun defaultsSurviveReopenSyncAndBackupAndCanBeUnset() = runTest {
        val store = Store()
        val first = SnapshotRepository.open(store)
        first.saveBean(com.coffeedial.domain.BeanDraft("Brasil", "Tostador"))
        val choice = com.coffeedial.domain.BrewDefault("beans", first.beans.value.single().id)
        first.setBrewDefault(choice)
        val reopened = SnapshotRepository.open(store)
        assertEquals(listOf(choice), reopened.brewDefaults.value)
        val backup = reopened.exportBackup()
        val imported = SnapshotRepository.open(Store())
        imported.importBackup(imported.prepareImport(backup))
        assertEquals(listOf(choice), imported.brewDefaults.value)
        val local = reopened.readSyncLocal()
        val next = local.backup.copy(brewDefaults = listOf(choice.copy(selectedId = "next")))
        reopened.commitSync(local, next, "checkpoint")
        assertEquals(next.brewDefaults, SnapshotRepository.open(store).brewDefaults.value)
        reopened.setBrewDefault(choice.copy(selectedId = null))
        assertEquals(null, SnapshotRepository.open(store).brewDefaults.value.single().selectedId)
    }

    @Test
    fun amountsSurviveReopenSyncAndBackupAndCanBeCleared() = runTest {
        val store = Store()
        val first = SnapshotRepository.open(store)
        val amounts = com.coffeedial.domain.BrewAmounts(20.0, 40.0, 80.0)
        first.setBrewAmounts(amounts)
        val reopened = SnapshotRepository.open(store)
        assertEquals(amounts, reopened.brewAmounts.value)
        val backup = reopened.exportBackup()
        val imported = SnapshotRepository.open(Store())
        imported.importBackup(imported.prepareImport(backup))
        assertEquals(amounts, imported.brewAmounts.value)
        val local = reopened.readSyncLocal()
        val next = local.backup.copy(brewAmounts = com.coffeedial.domain.BrewAmounts())
        reopened.commitSync(local, next, "checkpoint")
        assertEquals(
            com.coffeedial.domain.BrewAmounts(),
            SnapshotRepository.open(store).brewAmounts.value
        )
    }

    private class Store : SnapshotStore {
        var text: String? = null
        var fail = false
        var conflict = false
        override suspend fun read() = text
        override suspend fun compareAndSet(expected: String?, next: String): Boolean {
            check(!fail)
            if (conflict || text != expected) return false
            text = next
            return true
        }
    }

    @Test
    fun reopenAndBackupRoundTripPreserveData() = runTest {
        val store = Store()
        val first = SnapshotRepository.open(store)
        first.save(
            ShotDraft(
                beanName = "Brasil",
                firstDrop = "6.2",
                taste = com.coffeedial.domain.TasteProfile(body = 4, acidity = 2),
                dialIn = com.coffeedial.domain.DialInContext(
                    grinder = "J-Ultra",
                    previousShotId = "previous",
                    favorite = true
                ),
                grind = "12",
                milk = "80",
                notes = "Chocolate",
                extraWater = "100,5",
                style = "Americano"
            )
        )
        first.saveMachine(MachineDraft("Bambino"))
        val reopened = SnapshotRepository.open(store)
        assertEquals(4, reopened.history.value.single().taste?.body)
        assertEquals(true, reopened.history.value.single().dialIn?.favorite)
        assertEquals(6.2, reopened.history.value.single().firstDrop)
        assertEquals(100.5, reopened.history.value.single().extraWater)
        assertEquals("Americano", reopened.history.value.single().style)
        assertEquals(first.history.value, reopened.history.value)
        assertEquals(first.machines.value, reopened.machines.value)
        val target = SnapshotRepository.open(Store())
        val backup = reopened.exportBackup()
        target.importBackup(target.prepareImport(backup))
        assertEquals(reopened.history.value, target.history.value)
        assertEquals(1, target.prepareImport(backup).summary.duplicates)
        val shot = reopened.history.value.single()
        reopened.update(shot.id, ShotDraft(grind = "14"))
        assertEquals(shot.id, reopened.history.value.single().id)
        assertEquals(shot.createdAt, reopened.history.value.single().createdAt)
        assertEquals(null, reopened.history.value.single().extraWater)
        assertEquals(null, reopened.history.value.single().style)
        reopened.delete(shot.id)
        assertTrue(SnapshotRepository.open(store).history.value.isEmpty())
    }

    @Test
    fun machineEditKeepsIdAndSurvivesReopen() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        repo.saveMachine(MachineDraft("Original"))
        val id = repo.machines.value.single().id
        repo.updateMachine(id, MachineDraft("Editada", "Filtro", "2025"))
        val machine = SnapshotRepository.open(store).machines.value.single()
        assertEquals(id, machine.id)
        assertEquals("Editada", machine.name)
        assertEquals("Filtro", machine.type)
        assertEquals("2025", machine.year)
        repo.deleteMachine(id)
        assertFailsWith<IllegalStateException> {
            repo.updateMachine(id, MachineDraft("No revivir"))
        }
    }

    @Test fun shotKeepsMachineAndCupIdentityWhenTheCatalogIsRenamedOrRemoved() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        repo.saveMachine(MachineDraft("Bianca"))
        repo.saveCup(CupDraft("Cerámica", "180", "250"))
        val machine = repo.machines.value.single()
        val cup = repo.cups.value.single()
        assertEquals(250.0, cup.capacity)
        repo.save(
            ShotDraft(
                machine = machine.name,
                machineId = machine.id,
                cup = cup.name,
                cupId = cup.id
            )
        )
        val shot = repo.history.value.single()
        assertEquals(machine.id, shot.machineId)
        assertEquals(cup.id, shot.cupId)
        repo.updateMachine(machine.id, MachineDraft("Lelit Bianca"))
        repo.updateCup(cup.id, CupDraft("Gres", "180", "300"))
        assertEquals(300.0, repo.cups.value.single().capacity)
        val renamed = repo.history.value.single()
        assertEquals(machine.id, renamed.machineId)
        assertEquals("Lelit Bianca", renamed.machine)
        assertEquals(cup.id, renamed.cupId)
        assertEquals("Gres", renamed.cup)
        repo.deleteMachine(machine.id)
        repo.deleteCup(cup.id)
        val detached = repo.history.value.single()
        assertNull(detached.machineId)
        assertNull(detached.cupId)
        assertEquals("Lelit Bianca", detached.machine)
        assertEquals("Gres", detached.cup)
    }

    @Test fun shotKeepsGrinderIdentityWhenTheCatalogIsRenamedOrRemoved() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        repo.saveGrinder(com.coffeedial.domain.GrinderDraft("Niche"))
        val grinder = repo.grinders.value.single()
        repo.save(ShotDraft(grinder = grinder.name, grinderId = grinder.id))
        assertEquals(grinder.id, repo.history.value.single().grinderId)
        repo.updateGrinder(grinder.id, com.coffeedial.domain.GrinderDraft("Niche Zero", "Manual"))
        val renamed = repo.history.value.single()
        assertEquals(grinder.id, renamed.grinderId)
        assertEquals("Niche Zero", renamed.grinder)
        repo.deleteGrinder(grinder.id)
        val detached = repo.history.value.single()
        assertNull(detached.grinderId)
        assertEquals("Niche Zero", detached.grinder)
        assertFailsWith<IllegalStateException> {
            repo.updateGrinder(grinder.id, com.coffeedial.domain.GrinderDraft("No revivir"))
        }
    }

    @Test fun legacyBackupLinksUniqueEquipmentAndLeavesAmbiguousNamesAlone() = runTest {
        val bean = BackupBeanV1("bean", "Brasil", "")
        val robot = BackupMachineV1("m-robot", "Robot", "Manual", "")
        val first = BackupMachineV1("m1", "Bianca", "Espresso", "")
        val second = BackupMachineV1("m2", "Bianca", "Espresso", "")
        val cup = BackupCupV1("c1", "Cerámica", 180.0)
        fun shot(id: String, machine: String?, cupName: String?) = BackupShotV1(
            id, bean.id, 1, 18.0, 36.0, 28.0, "12", null, notes = "", rating = 4,
            machine = machine, cup = cupName
        )
        val old = BackupFormat.create(
            listOf(bean),
            listOf(shot("linked", "robot", "Cerámica"), shot("ambiguous", "Bianca", null)),
            listOf(robot, first, second),
            listOf(cup)
        ).copy(schemaVersion = 8)
        val store = Store()
        store.text = BackupFormat.encode(old)
        val shots = SnapshotRepository.open(store).history.value.associateBy { it.id }
        assertEquals("m-robot", shots.getValue("linked").machineId)
        assertEquals("c1", shots.getValue("linked").cupId)
        assertEquals("robot", shots.getValue("linked").machine)
        assertNull(shots.getValue("ambiguous").machineId)
    }

    @Test
    fun failedWriteNeverPublishesUnsavedData() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        store.fail = true
        assertFailsWith<IllegalStateException> { repo.save(ShotDraft(grind = "12")) }
        assertTrue(repo.history.value.isEmpty())
        assertEquals(null, store.text)
        store.fail = false
        store.conflict = true
        assertFailsWith<BackupException> { repo.save(ShotDraft(grind = "12")) }
        assertTrue(repo.history.value.isEmpty())
    }

    @Test
    fun otherTabChangesInvalidateImportPreviewWithoutOverwriting() = runTest {
        val store = Store()
        val a = SnapshotRepository.open(store)
        val b = SnapshotRepository.open(store)
        val source = SnapshotRepository.open(Store())
        source.save(ShotDraft(grind = "10"))
        val preview = a.prepareImport(source.exportBackup())
        b.save(ShotDraft(grind = "20"))
        assertFailsWith<BackupException> { a.importBackup(preview) }
        assertEquals("20", a.history.value.single().grind)
        a.save(ShotDraft(grind = "30"))
        assertEquals(2, SnapshotRepository.open(store).history.value.size)
    }

    @Test
    fun futureOrCorruptStorageIsNotReset() = runTest {
        val store = Store()
        val future = BackupFormat.encode(BackupFormat.create(emptyList(), emptyList()))
            .replace("\"schemaVersion\": ${BackupFormat.CURRENT_VERSION}", "\"schemaVersion\": 999")
        store.text = future
        assertFailsWith<BackupException> { SnapshotRepository.open(store) }
        assertEquals(future, store.text)
        store.text = "broken"
        assertFailsWith<BackupException> { SnapshotRepository.open(store) }
        assertEquals("broken", store.text)
    }

    @Test
    fun legacyWrapperKeepsCheckpointWhileAddingAndRestoringCups() = runTest {
        val store = Store()
        val legacy = BackupFormat.encode(
            BackupFormat.create(emptyList(), emptyList()).copy(schemaVersion = 2)
        )
        store.text = """{"storageVersion":2,"backup":$legacy,"checkpoint":"saved-base"}"""
        val repo = SnapshotRepository.open(store)
        assertEquals("saved-base", repo.readSyncLocal().checkpoint)
        repo.saveCup(com.coffeedial.domain.CupDraft("Cerámica", "120"))
        val reopened = SnapshotRepository.open(store)
        assertEquals("saved-base", reopened.readSyncLocal().checkpoint)
        assertEquals("Cerámica", reopened.cups.value.single().name)
        val target = SnapshotRepository.open(Store())
        val preview = target.prepareImport(reopened.exportBackup())
        assertEquals(1, preview.summary.newCups)
        target.importBackup(preview)
        assertEquals(reopened.cups.value, target.cups.value)
        val local = reopened.readSyncLocal()
        reopened.commitSync(local, local.backup, "new-base")
        assertEquals("new-base", SnapshotRepository.open(store).readSyncLocal().checkpoint)
    }

    @Test
    fun bareV2BackupRemainsReadableAndCupChangesParticipateInSync() = runTest {
        val store = Store()
        store.text = BackupFormat.encode(
            BackupFormat.create(emptyList(), emptyList()).copy(schemaVersion = 2)
        )
        val repo = SnapshotRepository.open(store)
        val before = repo.readSyncLocal().backup
        repo.saveCup(com.coffeedial.domain.CupDraft("Vidrio"))
        val after = repo.readSyncLocal().backup
        assertTrue(!com.coffeedial.sync.sameData(before, after))
        val merged = com.coffeedial.sync.mergeSync(
            before,
            after,
            com.coffeedial.sync.SyncDocument(backup = before)
        )
        assertEquals(after.cups, merged.backup.cups)
        assertFailsWith<IllegalArgumentException> {
            repo.saveCup(com.coffeedial.domain.CupDraft("Inválida", "NaN"))
        }
    }

    @Test
    fun deletingBeanPreservesShotAndStaysDeletedAfterEditRestoreAndSync() = runTest {
        val store = Store()
        val repo = SnapshotRepository.open(store)
        val draft = ShotDraft(beanName = "Brasil", roaster = "Tostador")
        repo.save(draft)
        val original = repo.history.value.single()
        val base = repo.readSyncLocal().backup
        repo.deleteBean(original.bean.id)
        assertTrue(repo.beans.value.isEmpty())
        assertEquals(original, repo.history.value.single())
        repo.update(original.id, draft.copy(notes = "Editado"))
        assertTrue(repo.beans.value.isEmpty())
        assertEquals(original.bean, repo.history.value.single().bean)
        assertTrue(SnapshotRepository.open(store).beans.value.isEmpty())
        val target = SnapshotRepository.open(Store())
        target.importBackup(target.prepareImport(repo.exportBackup()))
        assertTrue(target.beans.value.isEmpty())
        assertEquals(repo.history.value, target.history.value)
        val merged = com.coffeedial.sync.mergeSync(
            base,
            base,
            com.coffeedial.sync.SyncDocument(backup = repo.readSyncLocal().backup)
        )
        assertTrue(merged.backup.beans.single().archived)
        assertEquals(1, merged.backup.shots.size)
        repo.save(draft)
        assertEquals(1, repo.beans.value.size)
        assertEquals(2, repo.history.value.size)
        assertTrue(repo.beans.value.single().id != original.bean.id)
    }
}
