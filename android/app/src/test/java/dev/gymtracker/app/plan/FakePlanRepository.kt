package dev.gymtracker.app.plan

import kotlinx.coroutines.flow.MutableSharedFlow

/** Repositório de fichas em memória, com falhas injetáveis por operação. */
class FakePlanRepository(plans: List<PlanDetail> = emptyList()) : PlanRepository {

    val plans = plans.toMutableList()
    var failure: Throwable? = null
    var reorderFailure: Throwable? = null
    val reorders = mutableListOf<List<String>>()
    private var nextId = 0

    override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override suspend fun list(archived: Boolean): Result<List<PlanSummary>> = read {
        plans.filter { it.active != archived }.map {
            PlanSummary(it.id, it.name, it.description, it.displayOrder, it.active, it.items.size,
                it.items.map { i -> i.exercise.muscleGroup }.distinct())
        }
    }

    override suspend fun get(id: String) = read { find(id) }

    override suspend fun create(input: PlanInput) = write {
        PlanDetail("p${nextId++}", input.name, input.description).also { plans += it }
    }

    override suspend fun update(id: String, input: PlanInput) = write {
        replace(find(id).copy(name = input.name, description = input.description))
    }

    override suspend fun archive(id: String) = write { replace(find(id).copy(active = false)); Unit }

    override suspend fun restore(id: String) = write { replace(find(id).copy(active = true)) }

    override suspend fun duplicate(id: String) = write {
        val source = find(id)
        source.copy(id = "p${nextId++}", name = "${source.name} (cópia)").also { plans += it }
    }

    override suspend fun addItem(planId: String, input: PlanItemInput) = write {
        val plan = find(planId)
        val item = PlanItem("i${nextId++}", plan.items.size + 1, exercise(input.exerciseId!!), input.sets,
            input.repsMin, input.repsMax, input.restSeconds, input.notes)
        replace(plan.copy(items = plan.items + item))
    }

    override suspend fun updateItem(planId: String, itemId: String, input: PlanItemInput) = write {
        val plan = find(planId)
        replace(plan.copy(items = plan.items.map {
            if (it.id == itemId) it.copy(sets = input.sets, repsMin = input.repsMin, repsMax = input.repsMax,
                restSeconds = input.restSeconds, notes = input.notes) else it
        }))
    }

    override suspend fun removeItem(planId: String, itemId: String) = write {
        val plan = find(planId)
        replace(plan.copy(items = plan.items.filter { it.id != itemId }.renumbered()))
    }

    override suspend fun reorder(planId: String, itemIds: List<String>): Result<PlanDetail> {
        reorders += itemIds
        reorderFailure?.let { return Result.failure(it) }
        return write {
            val plan = find(planId)
            replace(plan.copy(items = itemIds.map { id -> plan.items.first { it.id == id } }.renumbered()))
        }
    }

    private fun find(id: String) = plans.first { it.id == id }

    private fun replace(plan: PlanDetail): PlanDetail {
        plans.replaceAll { if (it.id == plan.id) plan else it }
        return plan
    }

    private fun <T> read(block: () -> T): Result<T> = failure?.let { Result.failure(it) } ?: Result.success(block())

    private fun <T> write(block: () -> T): Result<T> =
        failure?.let { Result.failure(it) } ?: Result.success(block()).also { changes.tryEmit(Unit) }

    companion object {
        fun exercise(id: String, name: String = "Exercício $id", group: String = "PEITO") =
            ExerciseRef(id, name, group, "BARRA")

        fun item(id: String, position: Int, exercise: ExerciseRef = exercise("e$id")) =
            PlanItem(id, position, exercise, sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90)

        fun plan(id: String, name: String, vararg items: PlanItem, active: Boolean = true) =
            PlanDetail(id, name, items = items.toList(), active = active)

        private fun List<PlanItem>.renumbered() = mapIndexed { i, item -> item.copy(position = i + 1) }
    }
}
