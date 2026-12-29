package dev.gymtracker.app.workout

import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.Problem
import dev.gymtracker.app.workout.FakeSessionRepository.Companion.entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutFormsTest {

    @Test
    fun `carga em pt-BR com virgula e sem zeros`() {
        assertEquals("82,5", formatKg(82.5))
        assertEquals("80", formatKg(80.0))
        assertEquals("5.400", formatKg(5400.0))
        assertEquals("80 × 8", formatSet(80.0, 8))
        assertEquals("12 reps", formatSet(0.0, 12))
    }

    @Test
    fun `carga aceita virgula ou ponto`() {
        assertEquals(82.5, parseKg("82,5")!!, 0.0)
        assertEquals(82.5, parseKg(" 82.5 ")!!, 0.0)
        assertNull(parseKg(""))
        assertNull(parseKg("abc"))
        assertNull(parseKg("-5"))
    }

    @Test
    fun `duracao do treino`() {
        assertEquals("0:05", formatElapsed(5))
        assertEquals("42:07", formatElapsed(42 * 60 + 7L))
        assertEquals("1:05:09", formatElapsed(3909))
        assertEquals("0:00", formatElapsed(-3))
    }

    @Test
    fun `validacao da serie segue os limites da API`() {
        assertFalse(SetDraft("82,5", "8").validated().hasErrors)
        assertFalse(SetDraft("0", "0").validated().hasErrors) // peso corporal, série falhada
        assertEquals("Informe a carga", SetDraft("", "8").validated().weightError)
        assertEquals("Entre 0 e 999,99", SetDraft("1000", "8").validated().weightError)
        assertEquals("Até 2 casas decimais", SetDraft("80,125", "8").validated().weightError)
        assertEquals("Entre 0 e 100", SetDraft("80", "101").validated().repsError)
        assertEquals("Informe as reps", SetDraft("80", " ").validated().repsError)
        assertEquals(SetInput(82.5, 8, true), SetDraft("82,5", "8", warmup = true).toInput())
    }

    @Test
    fun `erros por campo do servidor vao para o campo certo`() {
        val error = ApiError.Http(400, Problem(errors = mapOf("weightKg" to "inválido")))
        val (draft, message) = SetDraft("80", "8").withServerErrors(error)
        assertEquals("inválido", draft.weightError)
        assertNull(message)

        val (_, other) = SetDraft("80", "8").withServerErrors(ApiError.Http(409, Problem(detail = "Treino finalizado")))
        assertEquals("Treino finalizado", other)
    }

    @Test
    fun `sugestao repete a ultima serie do treino`() {
        val e = entry("x", 1, sets = listOf(SetEntry("1", 1, 60.0, 12, warmup = true), SetEntry("2", 2, 82.5, 8)),
            previous = Previous("old", "2026-12-20T10:00:00Z", listOf(PreviousSet(1, 70.0, 10))))
        assertEquals(SetDraft("82,5", "8"), suggestNextSet(e))
    }

    @Test
    fun `primeira serie usa a primeira valida da ultima vez`() {
        val e = entry("x", 1, previous = Previous("old", "2026-12-20T10:00:00Z",
            listOf(PreviousSet(1, 40.0, 12, warmup = true), PreviousSet(2, 77.5, 8))))
        assertEquals(SetDraft("77,5", "8"), suggestNextSet(e))
        assertEquals(SetDraft(), suggestNextSet(entry("y", 1)))
    }

    @Test
    fun `descanso do exercicio entre 0 e 600`() {
        val form = EntryForm.from(entry("x", 1))
        assertEquals("90", form.rest)
        assertTrue(form.copy(rest = "601").validated().hasErrors)
        assertTrue(form.copy(rest = "").validated().hasErrors)
        assertFalse(form.copy(rest = "0", notes = " ok ").validated().hasErrors)
        assertEquals(UpdateEntryInput(restSeconds = 0, notes = "ok"), form.copy(rest = "0", notes = " ok ").toInput())
    }

    @Test
    fun `mensagem de recorde junta os tipos`() {
        assertNull(recordsMessage("Supino", emptyList()))
        assertEquals("Novo recorde em Supino: maior carga!", recordsMessage("Supino", listOf("MAX_WEIGHT")))
        assertEquals(
            "Novo recorde em Supino: maior carga, maior 1RM estimado e maior volume numa sessão!",
            recordsMessage("Supino", listOf("MAX_WEIGHT", "MAX_ESTIMATED_1RM", "MAX_SESSION_VOLUME")),
        )
    }

    @Test
    fun `resumo do treino`() {
        assertEquals("42:07 · 18 séries · 5.400 kg", summaryLine(42 * 60 + 7L, 18, 5400.0))
        assertEquals("0:30 · 1 série · 82,5 kg", summaryLine(30, 1, 82.5))
    }
}
