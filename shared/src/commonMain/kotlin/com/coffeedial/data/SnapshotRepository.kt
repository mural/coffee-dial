package com.coffeedial.data

import com.coffeedial.backup.BackupBeanV1
import com.coffeedial.backup.BackupCupV1
import com.coffeedial.backup.BackupException
import com.coffeedial.backup.BackupFormat
import com.coffeedial.backup.BackupGrinderV1
import com.coffeedial.backup.BackupMachineV1
import com.coffeedial.backup.BackupShotV1
import com.coffeedial.backup.BackupV1
import com.coffeedial.backup.ImportSummary
import com.coffeedial.backup.planImport
import com.coffeedial.backup.resolveEquipment
import com.coffeedial.domain.Bean
import com.coffeedial.domain.BeanDraft
import com.coffeedial.domain.BrewAmounts
import com.coffeedial.domain.BrewDefault
import com.coffeedial.domain.Cup
import com.coffeedial.domain.CupDraft
import com.coffeedial.domain.Grinder
import com.coffeedial.domain.GrinderDraft
import com.coffeedial.domain.Machine
import com.coffeedial.domain.MachineDraft
import com.coffeedial.domain.Recipe
import com.coffeedial.domain.Shot
import com.coffeedial.domain.ShotDraft
import com.coffeedial.domain.decimal
import com.coffeedial.domain.normalizeShotTags
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Atomic compare-and-swap prevents stale browser tabs from overwriting data. */
interface SnapshotStore {
    suspend fun read(): String?
    suspend fun compareAndSet(expected: String?, next: String): Boolean
}

@kotlinx.serialization.Serializable
private data class StoredSnapshot(
    val storageVersion: Int = 2,
    val backup: BackupV1,
    val checkpoint: String? = null
)

class SnapshotRepository private constructor(
    private val store: SnapshotStore,
    private var raw: String?
) : ShotRepository {
    private val storageJson = kotlinx.serialization.json.Json { encodeDefaults = true }
    private fun decodeStorage(text: String?): StoredSnapshot = try {
        readStorage(text)
    } catch (error: Exception) {
        throw BackupException(
            "i18n.local_damaged",
            error
        )
    }
    private fun readStorage(text: String?): StoredSnapshot {
        if (text ==
            null
        ) {
            return StoredSnapshot(backup = BackupFormat.create(emptyList(), emptyList()))
        }
        val root = kotlinx.serialization.json.Json.parseToJsonElement(
            text
        ) as kotlinx.serialization.json.JsonObject
        if ("storageVersion" !in root) return StoredSnapshot(backup = BackupFormat.decode(text))
        val decoded = kotlinx.serialization.json.Json.decodeFromString<StoredSnapshot>(text)
        require(decoded.storageVersion == 2)
        return decoded.copy(backup = BackupFormat.migrate(decoded.backup))
    }
    private var stored = decodeStorage(raw)
    private var data = stored.backup
    private val mutex = Mutex()
    override val history = MutableStateFlow<List<Shot>>(emptyList())
    override val machines = MutableStateFlow<List<Machine>>(emptyList())
    override val beans = MutableStateFlow<List<Bean>>(emptyList())
    override val cups = MutableStateFlow<List<Cup>>(emptyList())
    override val brewDefaults = MutableStateFlow<List<BrewDefault>>(emptyList())
    override val brewAmounts = MutableStateFlow(BrewAmounts())
    override val recipes = MutableStateFlow<List<Recipe>>(emptyList())
    override val scales = MutableStateFlow<List<com.coffeedial.domain.Scale>>(emptyList())
    override val grinders = MutableStateFlow<List<Grinder>>(emptyList())

    init {
        publish()
    }

    companion object {
        suspend fun open(store: SnapshotStore) = SnapshotRepository(store, store.read())
    }

    private fun publish() {
        val beansMap = data.beans.associateBy { it.id }
        beans.value =
            data.beans.filterNot {
                it.archived
            }.sortedBy { it.name }.map {
                Bean(
                    it.id,
                    it.name,
                    it.roaster,
                    it.photo,
                    it.roastDate,
                    it.origin,
                    it.process,
                    it.bagWeightGrams,
                    it.externalDoseGrams
                )
            }
        history.value =
            data.shots.sortedWith(
                compareByDescending<BackupShotV1> {
                    it.createdAt
                }.thenBy { it.id }
            ).map {
                val bean = beansMap[it.beanId] ?: BackupBeanV1(it.beanId, "Café molido", "")
                Shot(
                    it.id,
                    Bean(
                        bean.id,
                        bean.name,
                        bean.roaster,
                        bean.photo,
                        bean.roastDate,
                        bean.origin,
                        bean.process,
                        bean.bagWeightGrams,
                        bean.externalDoseGrams
                    ),
                    it.createdAt,
                    it.dose,
                    it.output,
                    it.seconds,
                    it.grind,
                    it.temperature,
                    it.milk,
                    it.machine,
                    it.notes,
                    it.rating,
                    it.extraWater,
                    it.style,
                    it.cup,
                    it.firstDrop,
                    it.taste,
                    it.dialIn,
                    machineId = it.machineId,
                    cupId = it.cupId,
                    grinder = it.grinder,
                    grinderId = it.grinderId, milkFoam = it.milkFoam,
                    tags = it.tags
                )
            }
        machines.value =
            data.machines.sortedBy { it.name }.map { Machine(it.id, it.name, it.type, it.year) }
        cups.value =
            data.cups.sortedBy {
                it.name
            }.map { Cup(it.id, it.name, it.weight, it.capacity, it.photo) }
        brewDefaults.value = data.brewDefaults
        brewAmounts.value = data.brewAmounts
        recipes.value = data.recipes.sortedBy { it.name }
        scales.value = data.scales.sortedBy { it.name }
        grinders.value =
            data.grinders.sortedBy {
                it.name
            }.map { Grinder(it.id, it.name, it.type, it.adjustmentMode, it.calibration) }
    }

    private suspend fun refresh() {
        val latest = store.read()
        if (latest != raw) {
            val decoded = decodeStorage(latest)
            raw = latest
            stored = decoded
            data = decoded.backup
            publish()
        }
    }

    private suspend fun change(transform: (BackupV1) -> BackupV1) = mutex.withLock {
        refresh()
        val next = transform(data).copy(
            schemaVersion = BackupFormat.CURRENT_VERSION,
            exportedAt = Clock.System.now().toString()
        )
        BackupFormat.validate(next)
        val text = storageJson.encodeToString(stored.copy(backup = next))
        if (!store.compareAndSet(raw, text)) {
            refresh()
            throw BackupException(
                "i18n.other_tab"
            )
        }
        raw = text
        data = next
        stored = stored.copy(backup = next)
        publish()
    }

    override suspend fun readSyncLocal(): com.coffeedial.sync.SyncLocal = mutex.withLock {
        refresh()
        com.coffeedial.sync.SyncLocal(data, stored.checkpoint)
    }
    override suspend fun commitSync(
        expected: com.coffeedial.sync.SyncLocal,
        next: BackupV1,
        checkpoint: String
    ) = mutex.withLock {
        refresh()
        check(
            com.coffeedial.sync.sameData(data, expected.backup) &&
                stored.checkpoint == expected.checkpoint
        ) {
            "i18n.sync_changed"
        }
        BackupFormat.validate(next)
        val nextStored = StoredSnapshot(backup = next, checkpoint = checkpoint)
        val text = storageJson.encodeToString(nextStored)
        check(store.compareAndSet(raw, text)) {
            "i18n.tab_changed"
        }
        raw = text
        stored = nextStored
        data = next
        publish()
    }

    private fun withShot(
        local: BackupV1,
        draft: ShotDraft,
        id: String?,
        createdAt: Long
    ): BackupV1 {
        require(draft.errors().isEmpty())
        val previousBeanId = local.shots.find { it.id == id }?.beanId
        val bean =
            local.beans.find {
                it.id == previousBeanId && it.name == draft.beanName.trim() &&
                    it.roaster == draft.roaster.trim()
            } ?: local.beans.find {
                !it.archived &&
                    it.name == draft.beanName.trim() &&
                    it.roaster == draft.roaster.trim()
            }
                ?: BackupBeanV1(
                    Uuid.random().toString(),
                    draft.beanName.trim(),
                    draft.roaster.trim()
                )
        val shot = BackupShotV1(
            id ?: Uuid.random().toString(), bean.id, createdAt,
            requireNotNull(draft.dose.decimal()), requireNotNull(draft.output.decimal()),
            requireNotNull(
                draft.seconds.decimal()
            ),
            draft.grind.trim(), draft.temperature.decimal(),
            draft.milk.decimal(),
            draft.machine.trim().ifBlank {
                null
            },
            draft.notes.trim(), draft.rating, draft.extraWater.decimal(),
            draft.style.trim().ifBlank {
                null
            },
            draft.cup.trim().ifBlank { null }, draft.firstDrop.decimal(), draft.taste, draft.dialIn,
            machineId = draft.machineId, cupId = draft.cupId,
            grinder = draft.grinder.trim().ifBlank {
                null
            },
            grinderId = draft.grinderId, milkFoam = draft.milkFoam,
            tags = normalizeShotTags(draft.tags)
        ).let { shot ->
            val linked = resolveEquipment(
                shot.machineId,
                shot.machine,
                shot.cupId,
                shot.cup,
                local.machines,
                local.cups,
                shot.grinderId,
                shot.grinder,
                local.grinders
            )
            shot.copy(
                machineId = linked.machineId,
                machine = linked.machine,
                cupId = linked.cupId,
                cup = linked.cup,
                grinderId = linked.grinderId,
                grinder = linked.grinder
            )
        }
        return local.copy(
            beans = if (bean in local.beans) local.beans else local.beans + bean,
            shots = local.shots.filterNot { it.id == shot.id } + shot
        )
    }

    override suspend fun save(draft: ShotDraft) = change {
        withShot(it, draft, null, Clock.System.now().toEpochMilliseconds())
    }
    override suspend fun update(id: String, draft: ShotDraft) = change {
        val old =
            it.shots.find { shot -> shot.id == id }
                ?: throw BackupException("i18n.shot_gone")
        withShot(it, draft, id, old.createdAt)
    }
    override suspend fun delete(id: String) = change {
        it.copy(
            shots = it.shots.filterNot { shot ->
                shot.id ==
                    id
            }
        )
    }

    override suspend fun saveBean(draft: BeanDraft) = change {
        require(draft.errors().isEmpty())
        val name = draft.name.trim()
        val roaster = draft.roaster.trim()
        if (it.beans.any { bean ->
                !bean.archived && bean.name == name && bean.roaster == roaster
            }
        ) {
            it
        } else {
            it.copy(
                beans = it.beans + BackupBeanV1(
                    Uuid.random().toString(),
                    name,
                    roaster,
                    photo = draft.photo,
                    roastDate = draft.roastDate,
                    origin = draft.origin.trim().ifBlank { null },
                    process = draft.process.trim().ifBlank { null },
                    bagWeightGrams = draft.bagWeightGrams.decimal(),
                    externalDoseGrams = draft.externalDoseGrams.decimal()
                )
            )
        }
    }

    override suspend fun updateBean(id: String, draft: BeanDraft) = change {
        require(draft.errors().isEmpty())
        check(it.beans.any { b -> b.id == id && !b.archived }) { "i18n.bean_gone" }
        val name = draft.name.trim()
        val roaster = draft.roaster.trim()
        it.copy(
            beans = it.beans.map { bean ->
                if (bean.id == id) {
                    BackupBeanV1(
                        id,
                        name,
                        roaster,
                        photo = draft.photo,
                        roastDate = draft.roastDate,
                        origin = draft.origin.trim().ifBlank { null },
                        process = draft.process.trim().ifBlank { null },
                        bagWeightGrams = draft.bagWeightGrams.decimal(),
                        externalDoseGrams = draft.externalDoseGrams.decimal()
                    )
                } else {
                    bean
                }
            }
        )
    }

    override suspend fun deleteBean(id: String) = change {
        it.copy(
            beans = it.beans.map { bean ->
                if (bean.id == id) bean.copy(archived = true, photo = null) else bean
            }
        )
    }

    override suspend fun saveCup(draft: CupDraft) = change {
        require(draft.errors().isEmpty())
        val name = draft.name.trim()
        val weight = draft.weight.decimal()
        val capacity = draft.capacity.decimal()
        if (it.cups.any { cup -> cup.name == name }) {
            it
        } else {
            it.copy(
                cups = it.cups + BackupCupV1(
                    Uuid.random().toString(),
                    name,
                    weight,
                    capacity,
                    draft.photo
                )
            )
        }
    }

    override suspend fun updateCup(id: String, draft: CupDraft) = change {
        require(draft.errors().isEmpty())
        check(it.cups.any { c -> c.id == id }) { "i18n.cup_gone" }
        val name = draft.name.trim()
        val weight = draft.weight.decimal()
        val capacity = draft.capacity.decimal()
        it.copy(
            cups = it.cups.map { cup ->
                if (cup.id == id) BackupCupV1(id, name, weight, capacity, draft.photo) else cup
            },
            shots = it.shots.map { shot ->
                if (shot.cupId == id) shot.copy(cup = name) else shot
            }
        )
    }

    override suspend fun deleteCup(id: String) = change {
        it.copy(
            cups = it.cups.filterNot { cup -> cup.id == id },
            shots = it.shots.map { shot ->
                if (shot.cupId == id) shot.copy(cupId = null) else shot
            }
        )
    }

    override suspend fun setBrewDefault(value: BrewDefault) = change {
        require(value.isValid())
        it.copy(brewDefaults = it.brewDefaults.filterNot { item -> item.id == value.id } + value)
    }

    override suspend fun setBrewAmounts(value: BrewAmounts) = change {
        require(value.isValid())
        it.copy(brewAmounts = value)
    }

    override suspend fun saveRecipe(recipe: Recipe) = change {
        require(recipe.isValid())
        it.copy(recipes = it.recipes.filterNot { item -> item.id == recipe.id } + recipe)
    }
    override suspend fun deleteRecipe(id: String) = change {
        it.copy(recipes = it.recipes.filterNot { item -> item.id == id })
    }

    override suspend fun saveGrinder(draft: GrinderDraft) = change {
        require(draft.errors().isEmpty())
        if (it.grinders.any { grinder -> grinder.name == draft.name.trim() }) {
            it
        } else {
            it.copy(
                grinders = it.grinders + BackupGrinderV1(
                    Uuid.random().toString(),
                    draft.name.trim(),
                    draft.type.trim(),
                    draft.adjustmentMode,
                    draft.calibration.trim().ifBlank {
                        null
                    }
                )
            )
        }
    }

    override suspend fun updateGrinder(id: String, draft: GrinderDraft) = change {
        require(draft.errors().isEmpty())
        check(it.grinders.any { grinder -> grinder.id == id }) { "i18n.grinder_gone" }
        val name = draft.name.trim()
        val type = draft.type.trim()
        it.copy(
            grinders = it.grinders.map { grinder ->
                if (grinder.id ==
                    id
                ) {
                    BackupGrinderV1(
                        id,
                        name,
                        type,
                        draft.adjustmentMode,
                        draft.calibration.trim().ifBlank {
                            null
                        }
                    )
                } else {
                    grinder
                }
            },
            shots = it.shots.map { shot ->
                if (shot.grinderId == id) shot.copy(grinder = name) else shot
            }
        )
    }

    override suspend fun deleteGrinder(id: String) = change {
        it.copy(
            grinders = it.grinders.filterNot { grinder -> grinder.id == id },
            shots = it.shots.map { shot ->
                if (shot.grinderId == id) shot.copy(grinderId = null) else shot
            }
        )
    }

    override suspend fun saveScale(id: String?, draft: com.coffeedial.domain.ScaleDraft) = change {
        require(draft.isValid())
        check(id == null || it.scales.any { scale -> scale.id == id })
        val scale = com.coffeedial.domain.Scale(
            id ?: Uuid.random().toString(),
            draft.name.trim(),
            draft.brandModel.trim(),
            draft.notes.trim()
        )
        it.copy(scales = it.scales.filterNot { old -> old.id == scale.id } + scale)
    }
    override suspend fun deleteScale(id: String) = change {
        it.copy(scales = it.scales.filterNot { scale -> scale.id == id })
    }
    override suspend fun saveMachine(draft: MachineDraft) = change {
        require(draft.errors().isEmpty())
        if (it.machines.any { machine -> machine.name == draft.name.trim() }) {
            it
        } else {
            it.copy(
                machines =
                    it.machines +
                        BackupMachineV1(
                            Uuid.random().toString(),
                            draft.name.trim(),
                            draft.type.trim(),
                            draft.year.trim()
                        )
            )
        }
    }
    override suspend fun updateMachine(id: String, draft: MachineDraft) = change {
        require(draft.errors().isEmpty())
        check(it.machines.any { m -> m.id == id }) { "i18n.machine_gone" }
        val name = draft.name.trim()
        val type = draft.type.trim()
        val year = draft.year.trim()
        it.copy(
            machines = it.machines.map { machine ->
                if (machine.id == id) BackupMachineV1(id, name, type, year) else machine
            },
            shots = it.shots.map { shot ->
                if (shot.machineId == id) shot.copy(machine = name) else shot
            }
        )
    }
    override suspend fun deleteMachine(id: String) = change {
        it.copy(
            machines = it.machines.filterNot { machine -> machine.id == id },
            shots = it.shots.map { shot ->
                if (shot.machineId == id) shot.copy(machineId = null) else shot
            }
        )
    }
    override suspend fun exportBackup(): String = mutex.withLock {
        refresh()
        BackupFormat.encode(
            data.copy(
                schemaVersion = BackupFormat.CURRENT_VERSION,
                exportedAt = Clock.System.now().toString()
            )
        )
    }
    override suspend fun prepareImport(text: String): PreparedImport = mutex.withLock {
        val incoming = BackupFormat.decode(text)
        refresh()
        PreparedImport(data, planImport(data, incoming))
    }
    override suspend fun importBackup(prepared: PreparedImport): ImportSummary {
        change {
            if (it.beans != prepared.local.beans || it.shots != prepared.local.shots ||
                it.machines != prepared.local.machines || it.cups != prepared.local.cups ||
                it.grinders != prepared.local.grinders || it.recipes != prepared.local.recipes ||
                it.brewDefaults != prepared.local.brewDefaults ||
                it.scales != prepared.local.scales ||
                it.brewAmounts != prepared.local.brewAmounts
            ) {
                throw BackupException(
                    "i18n.history_changed"
                )
            }
            it.copy(
                beans = it.beans + prepared.plan.beans,
                shots = it.shots + prepared.plan.shots,
                scales = it.scales + prepared.plan.scales,
                machines = it.machines + prepared.plan.machines,
                cups = it.cups + prepared.plan.cups,
                recipes = it.recipes + prepared.plan.recipes,
                brewDefaults = it.brewDefaults + prepared.plan.brewDefaults,
                grinders = it.grinders + prepared.plan.grinders,
                brewAmounts = prepared.plan.brewAmounts ?: it.brewAmounts
            )
        }
        return prepared.summary
    }

    override suspend fun forceImportBackup(text: String): ImportSummary {
        val incoming = BackupFormat.decode(text)
        change {
            it.copy(
                beans = (it.beans + incoming.beans).distinctBy { bean -> bean.id },
                shots = (it.shots + incoming.shots).distinctBy { shot -> shot.id },
                scales = (it.scales + incoming.scales).distinctBy { scale -> scale.id },
                machines = (it.machines + incoming.machines).distinctBy { machine -> machine.id },
                cups = (it.cups + incoming.cups).distinctBy { cup -> cup.id },
                recipes = (it.recipes + incoming.recipes).distinctBy { recipe -> recipe.id },
                brewDefaults = (it.brewDefaults + incoming.brewDefaults).distinctBy { value ->
                    value.id
                },
                grinders = (it.grinders + incoming.grinders).distinctBy { grinder -> grinder.id },
                brewAmounts = if (it.brewAmounts.isEmpty()) incoming.brewAmounts else it.brewAmounts
            )
        }
        return ImportSummary(
            incoming.beans.size,
            incoming.shots.size,
            incoming.machines.size,
            0,
            0,
            newScales = incoming.scales.size,
            newCups = incoming.cups.size,
            newGrinders = incoming.grinders.size,
            newRecipes = incoming.recipes.size
        )
    }

    override suspend fun replaceWithBackup(text: String): ImportSummary {
        val incoming = BackupFormat.decode(text)
        change {
            it.copy(
                beans = incoming.beans,
                shots = incoming.shots,
                scales = incoming.scales,
                machines = incoming.machines,
                cups = incoming.cups,
                recipes = incoming.recipes,
                brewDefaults = incoming.brewDefaults,
                grinders = incoming.grinders,
                brewAmounts = incoming.brewAmounts
            )
        }
        return ImportSummary(
            incoming.beans.size,
            incoming.shots.size,
            incoming.machines.size,
            0,
            0,
            newScales = incoming.scales.size,
            newCups = incoming.cups.size,
            newGrinders = incoming.grinders.size,
            newRecipes = incoming.recipes.size
        )
    }
}
