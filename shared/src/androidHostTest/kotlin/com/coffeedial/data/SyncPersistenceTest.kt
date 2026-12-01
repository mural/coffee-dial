package com.coffeedial.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.coffeedial.database.CoffeeDatabase
import com.coffeedial.domain.GrinderDraft
import com.coffeedial.domain.MachineDraft
import com.coffeedial.domain.Recipe
import com.coffeedial.domain.ShotDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SyncPersistenceTest {
    @Test fun scaleMigrationAndSqlBackup() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            driver.execute(null, "DROP TABLE scale", 0)
            CoffeeDatabase.Schema.migrate(driver, 23, 24)
            val repo = ShotRepository(driver)
            repo.saveScale(
                null,
                com.coffeedial.domain.ScaleDraft("Themis Ultra", "BOOKOO", "Manual")
            )
            val scale = repo.scales.first().single()
            assertEquals(scale, ShotRepository(driver).scales.first().single())
            val backup = repo.exportBackup()
            repo.deleteScale(scale.id)
            assertEquals(1, repo.prepareImport(backup).summary.newScales)
            repo.importBackup(repo.prepareImport(backup))
            assertEquals(scale, repo.scales.first().single())
            repo.saveScale(scale.id, com.coffeedial.domain.ScaleDraft("Ultra", "BOOKOO", "Updated"))
            assertEquals("Updated", repo.scales.first().single().notes)
        }
    }

    @Test fun cupPhotoPersistsAndMigrationPreservesExistingCups() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            val repo = ShotRepository(driver)
            repo.saveCup(
                com.coffeedial.domain.CupDraft(
                    "Cup",
                    "100",
                    "200",
                    com.coffeedial.photos.referencePhoto
                )
            )
            val saved = repo.cups.first().single()
            assertEquals(saved, ShotRepository(driver).cups.first().single())
            assertEquals(
                saved.photo,
                com.coffeedial.backup.BackupFormat.decode(repo.exportBackup()).cups.single().photo
            )
            driver.execute(null, "ALTER TABLE cup DROP COLUMN photo", 0)
            CoffeeDatabase.Schema.migrate(driver, 22, 23)
            val migrated = ShotRepository(driver).cups.first().single()
            assertEquals(saved.id, migrated.id)
            assertEquals(saved.capacity, migrated.capacity)
            assertNull(migrated.photo)
        }
    }

    @Test fun grinderProfileSurvivesSqlReopenAndMigration() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            val repo = ShotRepository(driver)
            repo.saveGrinder(GrinderDraft("G5", "Eléctrico", "STEPLESS", "Zero"))
            val saved = repo.grinders.first().single()
            assertEquals(saved, ShotRepository(driver).grinders.first().single())
            driver.execute(null, "ALTER TABLE grinder DROP COLUMN adjustment_mode", 0)
            driver.execute(null, "ALTER TABLE grinder DROP COLUMN calibration", 0)
            CoffeeDatabase.Schema.migrate(driver, 20, 21)
            val migrated = ShotRepository(driver).grinders.first().single()
            assertEquals(saved.id, migrated.id)
            assertEquals(saved.name, migrated.name)
            assertNull(migrated.adjustmentMode)
            assertNull(migrated.calibration)
        }
    }

    @Test fun migratesLegacyTasteOnceWithoutChangingIdentityOrOtherData() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys=ON", 0)
            CoffeeDatabase.Schema.create(driver)
            val repo = ShotRepository(driver)
            repo.save(ShotDraft(beanName = "Brasil", notes = "Original"))
            val before = repo.history.first().single()
            driver.execute(null, "ALTER TABLE shot DROP COLUMN taste_scale", 0)
            driver.execute(
                null,
                """UPDATE shot SET taste = '{"body":7,"acidity":0,"bitterness":10}'""",
                0
            )
            driver.execute(
                null,
                "ALTER TABLE shot ADD COLUMN taste_scale INTEGER NOT NULL DEFAULT 10",
                0
            )
            val migrated = ShotRepository(driver).history.first().single()
            assertEquals(before.id, migrated.id)
            assertEquals(before.createdAt, migrated.createdAt)
            assertEquals(before.notes, migrated.notes)
            assertEquals(
                com.coffeedial.domain.TasteProfile(body = 4, acidity = 1, bitterness = 5),
                migrated.taste
            )
            assertEquals(migrated, ShotRepository(driver).history.first().single())
            assertEquals(
                5L,
                CoffeeDatabase(driver).coffeeQueries.allShots().executeAsOne().taste_scale
            )
        }
    }

    @Test fun failedCommitRollsBackDataAndCheckpointTogether() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            val repo = ShotRepository(driver)
            repo.save(ShotDraft(grind = "12"))
            val before = repo.readSyncLocal()
            driver.execute(
                null,
                "CREATE TRIGGER fail_sync BEFORE INSERT ON shot BEGIN SELECT RAISE(ABORT, 'simulated disk failure'); END",
                0
            )
            assertFails { repo.commitSync(before, before.backup, "next") }
            assertEquals(before.backup.shots, repo.readSyncLocal().backup.shots)
            assertNull(repo.readSyncLocal().checkpoint)
            driver.execute(null, "DROP TRIGGER fail_sync", 0)
            repo.commitSync(before, before.backup, "next")
            assertEquals("next", repo.readSyncLocal().checkpoint)
            repo.update(before.backup.shots.single().id, ShotDraft(grind = "14"))
            assertFails { repo.commitSync(before, before.backup, "stale") }
            assertEquals("14", repo.readSyncLocal().backup.shots.single().grind)
        }
    }

    @Test fun versionFourMigrationPreservesIdsAndAllowsDistinctBeansWithSameName() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            driver.execute(
                null,
                "CREATE TABLE bean (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, roaster TEXT NOT NULL, UNIQUE(name, roaster))",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE machine (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, year TEXT NOT NULL)",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE shot (id TEXT NOT NULL PRIMARY KEY, bean_id TEXT NOT NULL REFERENCES bean(id), created_at INTEGER NOT NULL, dose REAL NOT NULL, output REAL NOT NULL, seconds REAL NOT NULL, grind TEXT NOT NULL, temperature REAL, notes TEXT NOT NULL, rating INTEGER NOT NULL, milk REAL, machine TEXT)",
                0
            )
            driver.execute(null, "CREATE INDEX shot_created_at ON shot(created_at DESC)", 0)
            driver.execute(null, "CREATE INDEX shot_bean_id ON shot(bean_id)", 0)
            driver.execute(null, "INSERT INTO bean VALUES ('b', 'Brasil', '')", 0)
            driver.execute(
                null,
                "INSERT INTO shot VALUES ('s', 'b', 100, 18, 36, 28, '12', NULL, 'original', 4, NULL, NULL)",
                0
            )
            CoffeeDatabase(driver).transaction {
                CoffeeDatabase.Schema.migrate(driver, 4, CoffeeDatabase.Schema.version)
            }
            val repo = ShotRepository(driver)
            val shot = repo.readSyncLocal().backup.shots.single()
            assertEquals("s", shot.id)
            assertEquals("b", shot.beanId)
            assertEquals("original", shot.notes)
            assertNull(shot.extraWater)
            assertNull(shot.style)
            repo.update(
                shot.id,
                ShotDraft(beanName = "Brasil", extraWater = "150", style = "Americano")
            )
            assertEquals(150.0, repo.readSyncLocal().backup.shots.single().extraWater)
            driver.execute(
                null,
                "INSERT INTO bean (id, name, roaster) VALUES ('b2', 'Brasil', '')",
                0
            )
            assertEquals(2, repo.readSyncLocal().backup.beans.size)
        }
    }

    @Test fun migration12LinksAUniqueMachineAndCupAndSkipsAmbiguousNames() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            driver.execute(
                null,
                "CREATE TABLE bean (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, roaster TEXT NOT NULL, UNIQUE(name, roaster))",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE machine (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, year TEXT NOT NULL)",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE shot (id TEXT NOT NULL PRIMARY KEY, bean_id TEXT NOT NULL REFERENCES bean(id), created_at INTEGER NOT NULL, dose REAL NOT NULL, output REAL NOT NULL, seconds REAL NOT NULL, grind TEXT NOT NULL, temperature REAL, notes TEXT NOT NULL, rating INTEGER NOT NULL, milk REAL, machine TEXT)",
                0
            )
            driver.execute(null, "CREATE INDEX shot_created_at ON shot(created_at DESC)", 0)
            driver.execute(null, "CREATE INDEX shot_bean_id ON shot(bean_id)", 0)
            driver.execute(null, "INSERT INTO bean VALUES ('b', 'Brasil', '')", 0)
            driver.execute(
                null,
                "INSERT INTO shot VALUES ('s', 'b', 100, 18, 36, 28, '12', NULL, 'original', 4, NULL, NULL)",
                0
            )
            CoffeeDatabase.Schema.migrate(driver, 4, 12)
            driver.execute(null, "INSERT INTO machine VALUES ('m-robot', 'Robot', 'Manual', '')", 0)
            driver.execute(null, "INSERT INTO machine VALUES ('m1', 'Bianca', 'Espresso', '')", 0)
            driver.execute(null, "INSERT INTO machine VALUES ('m2', 'Bianca', 'Espresso', '')", 0)
            driver.execute(
                null,
                "INSERT INTO cup (id, name, weight) VALUES ('c1', 'Cerámica', 180)",
                0
            )
            driver.execute(
                null,
                "INSERT INTO shot (id, bean_id, created_at, dose, output, seconds, grind, notes, rating, machine, cup) VALUES ('linked', 'b', 1, 18, 36, 28, '12', '', 4, 'robot', 'Cerámica')",
                0
            )
            driver.execute(
                null,
                "INSERT INTO shot (id, bean_id, created_at, dose, output, seconds, grind, notes, rating, machine) VALUES ('ambiguous', 'b', 2, 18, 36, 28, '12', '', 4, 'Bianca')",
                0
            )
            CoffeeDatabase.Schema.migrate(driver, 12, CoffeeDatabase.Schema.version)
            val shots = ShotRepository(driver).readSyncLocal().backup.shots.associateBy { it.id }
            assertEquals("m-robot", shots.getValue("linked").machineId)
            assertEquals("c1", shots.getValue("linked").cupId)
            assertEquals("robot", shots.getValue("linked").machine)
            assertNull(shots.getValue("ambiguous").machineId)
            assertNull(shots.getValue("s").machineId)
        }
    }

    @Test fun renamingOrDeletingAMachineKeepsTheShotLinkUntilTheMachineIsGone() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            val repo = ShotRepository(driver)
            repo.saveMachine(MachineDraft("Bianca"))
            val id = repo.machines.first().single().id
            repo.save(ShotDraft(machine = "Bianca", machineId = id))
            repo.updateMachine(id, MachineDraft("Lelit Bianca"))
            val renamed = repo.readSyncLocal().backup.shots.single()
            assertEquals(id, renamed.machineId)
            assertEquals("Lelit Bianca", renamed.machine)
            repo.deleteMachine(id)
            val kept = repo.readSyncLocal().backup.shots.single()
            assertNull(kept.machineId)
            assertEquals("Lelit Bianca", kept.machine)
        }
    }

    @Test fun deletingBeanKeepsSqlHistoryAndBackupWithoutRestoringCatalogEntry() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            CoffeeDatabase.Schema.create(driver)
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            val repo = ShotRepository(driver)
            val draft = ShotDraft(beanName = "Brasil")
            repo.save(draft)
            val shot = repo.history.first().single()
            repo.deleteBean(shot.bean.id)
            assertEquals(emptyList(), repo.beans.first())
            assertEquals(shot, repo.history.first().single())
            repo.update(shot.id, draft.copy(notes = "Editado"))
            assertEquals(emptyList(), repo.beans.first())
            val backup = repo.exportBackup()
            repo.replaceWithBackup(backup)
            assertEquals(emptyList(), repo.beans.first())
            assertEquals(shot.bean, repo.history.first().single().bean)
            assertEquals("Editado", repo.history.first().single().notes)
        }
    }

    @Test fun migration13AddsGrinderColumnsAndKeepsTheExistingShot() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            driver.execute(
                null,
                "CREATE TABLE bean (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, roaster TEXT NOT NULL, UNIQUE(name, roaster))",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE machine (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, year TEXT NOT NULL)",
                0
            )
            driver.execute(
                null,
                "CREATE TABLE shot (id TEXT NOT NULL PRIMARY KEY, bean_id TEXT NOT NULL REFERENCES bean(id), created_at INTEGER NOT NULL, dose REAL NOT NULL, output REAL NOT NULL, seconds REAL NOT NULL, grind TEXT NOT NULL, temperature REAL, notes TEXT NOT NULL, rating INTEGER NOT NULL, milk REAL, machine TEXT)",
                0
            )
            driver.execute(null, "CREATE INDEX shot_created_at ON shot(created_at DESC)", 0)
            driver.execute(null, "CREATE INDEX shot_bean_id ON shot(bean_id)", 0)
            driver.execute(null, "INSERT INTO bean VALUES ('b', 'Brasil', '')", 0)
            driver.execute(
                null,
                "INSERT INTO shot VALUES ('s', 'b', 100, 18, 36, 28, '12', NULL, 'original', 4, NULL, NULL)",
                0
            )
            CoffeeDatabase(driver).transaction {
                CoffeeDatabase.Schema.migrate(driver, 4, CoffeeDatabase.Schema.version)
            }
            val repo = ShotRepository(driver)
            val shot = repo.readSyncLocal().backup.shots.single()
            assertEquals("s", shot.id)
            assertEquals("original", shot.notes)
            assertNull(shot.grinder)
            assertNull(shot.grinderId)
            repo.saveGrinder(GrinderDraft("Comandante", "Manual"))
            assertEquals("Comandante", repo.grinders.first().single().name)
            val recipe = Recipe("r", "Diario", "Brasil", "", 18.0, 36.0, "12")
            repo.saveRecipe(recipe)
            assertEquals(listOf(recipe), repo.recipes.first())
            assertEquals("original", repo.readSyncLocal().backup.shots.single().notes)
        }
    }
}
