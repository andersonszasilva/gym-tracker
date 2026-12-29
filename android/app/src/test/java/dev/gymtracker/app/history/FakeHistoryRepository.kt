package dev.gymtracker.app.history

import dev.gymtracker.app.exercise.PageResponse
import java.time.LocalDate

/** Histórico em memória; registra as consultas feitas. */
class FakeHistoryRepository(
    var sessions: List<SessionSummary> = emptyList(),
    var points: List<ExerciseHistoryPoint> = emptyList(),
    var records: ExerciseRecords = ExerciseRecords("e1"),
    var comparison: SessionComparison = SessionComparison("s"),
) : HistoryRepository {

    var failure: Throwable? = null
    val sessionQueries = mutableListOf<Pair<String?, Int>>()
    val historyFroms = mutableListOf<LocalDate?>()
    var comparisonCalls = 0

    override suspend fun sessions(planId: String?, page: Int): Result<PageResponse<SessionSummary>> = result {
        sessionQueries += planId to page
        val filtered = sessions.filter { planId == null || it.planId == planId }
        val size = HistoryRepository.PAGE_SIZE
        val pages = (filtered.size + size - 1) / size
        PageResponse(filtered.drop(page * size).take(size), page, size, filtered.size.toLong(), pages)
    }

    override suspend fun comparison(sessionId: String) = result { comparisonCalls++; comparison }

    override suspend fun exerciseHistory(exerciseId: String, from: LocalDate?) = result { historyFroms += from; points }

    override suspend fun records(exerciseId: String) = result { records }

    private fun <T> result(block: () -> T): Result<T> = failure?.let { Result.failure(it) } ?: Result.success(block())

    companion object {
        fun summary(i: Int, planId: String? = "p1") =
            SessionSummary("h$i", planId, "A", "FINISHED", "2026-12-%02dT21:00:00Z".format(1 + i % 28), durationSeconds = 3600)
    }
}
