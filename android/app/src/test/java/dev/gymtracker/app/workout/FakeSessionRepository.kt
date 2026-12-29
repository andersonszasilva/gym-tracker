package dev.gymtracker.app.workout

import dev.gymtracker.app.plan.ExerciseRef
import kotlinx.coroutines.flow.MutableSharedFlow

/** Treino em memória, com falha injetável e recordes configuráveis por exercício. */
class FakeSessionRepository(var session: SessionDetail? = null) : SessionRepository {

    var failure: Throwable? = null
    var startFailure: Throwable? = null
    /** Recordes devolvidos ao registrar série do exercício (id do exercício → códigos). */
    val records = mutableMapOf<String, List<String>>()
    val addedSets = mutableListOf<SetInput>()
    val updates = mutableListOf<UpdateEntryInput>()
    private var nextId = 0

    override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override suspend fun current(): Result<SessionDetail?> = failure?.let { Result.failure(it) } ?: Result.success(session)

    /** Treinos já encerrados, consultáveis por [get] e editáveis (F3.9). */
    val past = mutableListOf<SessionDetail>()

    override suspend fun get(id: String): Result<SessionDetail> = failure?.let { Result.failure(it) }
        ?: (session?.takeIf { it.id == id } ?: past.find { it.id == id })?.let { Result.success(it) }
        ?: Result.failure(IllegalStateException("treino $id não existe"))

    override suspend fun start(planId: String?): Result<SessionDetail> = startFailure?.let { Result.failure(it) } ?: write {
        SessionDetail("s${nextId++}", planId, if (planId == null) "Treino livre" else "Ficha $planId", "IN_PROGRESS",
            "2026-12-29T10:00:00Z").also { session = it }
    }

    override suspend fun updateNotes(id: String, notes: String) = write { save(current(id).copy(notes = notes)) }

    override suspend fun finish(id: String) = write {
        current(id).copy(status = "FINISHED", finishedAt = "2026-12-29T11:00:00Z", durationSeconds = 3600)
            .also { session = null }
    }

    override suspend fun cancel(id: String) = write { current(id).copy(status = "CANCELLED").also { session = null } }

    override suspend fun addExercise(id: String, exerciseId: String) = write {
        val s = current(id)
        save(s.copy(exercises = s.exercises + entry("x${nextId++}", s.exercises.size + 1, exerciseRef(exerciseId))))
    }

    override suspend fun updateEntry(id: String, entryId: String, input: UpdateEntryInput) = write {
        updates += input
        mapEntry(id, entryId) {
            it.copy(
                exercise = input.exerciseId?.let(::exerciseRef) ?: it.exercise,
                restSeconds = input.restSeconds ?: it.restSeconds,
                notes = input.notes ?: it.notes,
            )
        }
    }

    override suspend fun removeEntry(id: String, entryId: String) = write {
        val s = current(id)
        save(s.copy(exercises = s.exercises.filter { it.id != entryId }))
    }

    override suspend fun addSet(id: String, entryId: String, input: SetInput) = write {
        addedSets += input
        val setId = "set${nextId++}"
        var result: SetResult? = null
        mapEntry(id, entryId) { e ->
            val number = e.sets.size + 1
            result = SetResult(setId, number, input.weightKg, input.reps, input.warmup, e.restSeconds,
                records[e.exercise.id].orEmpty())
            e.copy(sets = e.sets + SetEntry(setId, number, input.weightKg, input.reps, input.warmup))
        }
        result!!
    }

    override suspend fun updateSet(id: String, entryId: String, setId: String, input: SetInput) = write {
        mapEntry(id, entryId) { e ->
            e.copy(sets = e.sets.map { if (it.id == setId) it.copy(weightKg = input.weightKg, reps = input.reps, warmup = input.warmup) else it })
        }
    }

    override suspend fun removeSet(id: String, entryId: String, setId: String) = write {
        mapEntry(id, entryId) { e ->
            e.copy(sets = e.sets.filter { it.id != setId }.mapIndexed { i, s -> s.copy(setNumber = i + 1) })
        }
    }

    private fun current(id: String) = checkNotNull(session?.takeIf { it.id == id } ?: past.find { it.id == id }) {
        "treino $id não existe"
    }

    private fun save(s: SessionDetail) = s.also { saved ->
        if (past.any { it.id == saved.id }) past.replaceAll { if (it.id == saved.id) saved else it } else session = saved
    }

    private fun mapEntry(id: String, entryId: String, change: (SessionEntry) -> SessionEntry): SessionDetail {
        val s = current(id)
        return save(s.copy(exercises = s.exercises.map { if (it.id == entryId) change(it) else it }))
    }

    private fun <T> write(block: () -> T): Result<T> =
        failure?.let { Result.failure(it) } ?: Result.success(block()).also { changes.tryEmit(Unit) }

    companion object {
        fun exerciseRef(id: String, name: String = "Exercício $id") = ExerciseRef(id, name, "PEITO", "BARRA")

        fun entry(id: String, position: Int, exercise: ExerciseRef = exerciseRef("e$id"), sets: List<SetEntry> = emptyList(),
                  previous: Previous? = null, rest: Int = 90) =
            SessionEntry(id, position, exercise, restSeconds = rest, sets = sets, previous = previous)

        fun session(id: String = "s", vararg entries: SessionEntry) =
            SessionDetail(id, null, "A", "IN_PROGRESS", "2026-12-29T10:00:00Z", exercises = entries.toList())
    }
}
