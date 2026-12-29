package dev.gymtracker.app.exercise

import kotlinx.coroutines.flow.MutableSharedFlow

/** Repositório em memória: filtra, pagina e permite injetar falhas por operação. */
class FakeExerciseRepository(
    exercises: List<Exercise> = emptyList(),
) : ExerciseRepository {

    val exercises = exercises.toMutableList()
    val listCalls = mutableListOf<Pair<ExerciseQuery, Int>>()

    var listFailure: Throwable? = null
    var getFailure: Throwable? = null
    var saveFailure: Throwable? = null
    var actionFailure: Throwable? = null
    var optionsFailure: Throwable? = null
    var lastInput: ExerciseInput? = null

    override val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override suspend fun list(query: ExerciseQuery, page: Int, size: Int): Result<PageResponse<Exercise>> {
        listCalls += query to page
        listFailure?.let { return Result.failure(it) }
        val filtered = exercises
            .filter { it.active == (query.active == ActiveFilter.ACTIVE) }
            .filter { query.muscleGroup == null || it.muscleGroup == query.muscleGroup }
            .filter { query.equipment == null || it.equipment == query.equipment }
            .filter { query.text == null || it.name.contains(query.text, ignoreCase = true) }
            .sortedBy { it.name }
        val content = filtered.drop(page * size).take(size)
        val totalPages = (filtered.size + size - 1) / size
        return Result.success(PageResponse(content, page, size, filtered.size.toLong(), totalPages))
    }

    override suspend fun get(id: String): Result<Exercise> {
        getFailure?.let { return Result.failure(it) }
        return exercises.find { it.id == id }?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException(id))
    }

    override suspend fun create(input: ExerciseInput): Result<Exercise> = save(input) {
        Exercise("new-${exercises.size}", input.name, input.muscleGroup, input.equipment, input.description, input.instructions)
            .also { exercises += it }
    }

    override suspend fun update(id: String, input: ExerciseInput): Result<Exercise> = save(input) {
        val updated = exercises.first { it.id == id }.copy(
            name = input.name,
            muscleGroup = input.muscleGroup,
            equipment = input.equipment,
            description = input.description,
            instructions = input.instructions,
        )
        exercises.replaceAll { if (it.id == id) updated else it }
        updated
    }

    override suspend fun archive(id: String): Result<Unit> = setActive(id, false).map { }

    override suspend fun restore(id: String): Result<Exercise> = setActive(id, true)

    override suspend fun options(): Result<ExerciseOptions> {
        optionsFailure?.let { return Result.failure(it) }
        return Result.success(OPTIONS)
    }

    private fun save(input: ExerciseInput, block: () -> Exercise): Result<Exercise> {
        lastInput = input
        saveFailure?.let { return Result.failure(it) }
        return Result.success(block()).also { changes.tryEmit(Unit) }
    }

    private fun setActive(id: String, active: Boolean): Result<Exercise> {
        actionFailure?.let { return Result.failure(it) }
        val updated = exercises.first { it.id == id }.copy(active = active)
        exercises.replaceAll { if (it.id == id) updated else it }
        changes.tryEmit(Unit)
        return Result.success(updated)
    }

    companion object {
        val OPTIONS = ExerciseOptions(
            muscleGroups = listOf(Option("PEITO", "Peito"), Option("COSTAS", "Costas")),
            equipment = listOf(Option("BARRA", "Barra"), Option("HALTER", "Halter")),
        )

        fun exercise(
            id: String,
            name: String,
            muscleGroup: String = "PEITO",
            equipment: String = "BARRA",
            active: Boolean = true,
            description: String? = null,
        ) = Exercise(id, name, muscleGroup, equipment, description = description, active = active)
    }
}
