package dev.gymtracker.app.plan

import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.Problem
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanFormsTest {

    private val item = PlanItemForm.from(FakePlanRepository.item("1", 1))

    @Test
    fun `formatos de repeticoes e descanso`() {
        assertEquals("8–12", formatReps(8, 12))
        assertEquals("10", formatReps(10, 10))
        assertEquals("1:30", formatRest(90))
        assertEquals("sem descanso", formatRest(0))
        assertEquals("3 × 8–12 · descanso 1:30", FakePlanRepository.item("1", 1).prescription())
    }

    @Test
    fun `nome da ficha obrigatorio e com limite`() {
        assertEquals("Informe o nome.", PlanNameForm(name = "  ").validated().nameError)
        assertEquals("Use no máximo 60 caracteres.", PlanNameForm(name = "x".repeat(61)).validated().nameError)
        val ok = PlanNameForm(name = " A ", description = "  ").validated()
        assertFalse(ok.hasErrors)
        assertEquals(PlanInput("A", null), ok.toInput())
    }

    @Test
    fun `nome em uso vai para o campo nome`() {
        val failed = PlanNameForm(name = "A", saving = true).withFailure(
            ApiError.Http(409, Problem(detail = "Já existe uma ficha ativa chamada 'A'", code = "plan-name-taken")),
        )
        assertEquals("Já existe uma ficha ativa chamada 'A'", failed.nameError)
        assertFalse(failed.saving)
        assertNull(failed.error)
    }

    @Test
    fun `item valida limites e faixa de repeticoes`() {
        val errors = item.copy(sets = "0", repsMin = "12", repsMax = "8", restSeconds = "601").validate()
        assertEquals(
            mapOf(
                ItemField.SETS to "De 1 a 20.",
                ItemField.REPS_MAX to "Menor que o mínimo.",
                ItemField.REST to "De 0 a 600 s.",
            ),
            errors,
        )
        assertTrue(item.copy(repsMin = "10", repsMax = "10", restSeconds = "0").validate().isEmpty())
        assertEquals("De 1 a 100.", item.copy(repsMin = "").validate()[ItemField.REPS_MIN])
    }

    @Test
    fun `campos numericos aceitam so digitos e editar a faixa limpa os dois erros`() {
        val withErrors = item.copy(errors = mapOf(ItemField.REPS_MIN to "x", ItemField.REPS_MAX to "y", ItemField.SETS to "z"))

        val edited = withErrors.edit(ItemField.REPS_MAX, "1a2")

        assertEquals("12", edited.repsMax)
        assertEquals(setOf(ItemField.SETS), edited.errors.keys)
    }

    @Test
    fun `erros da API no item vao para os campos ou viram mensagem geral`() {
        val byField = item.withFailure(ApiError.Http(400, Problem(errors = mapOf("repsMax" to "deve ser maior"))))
        assertEquals(mapOf(ItemField.REPS_MAX to "deve ser maior"), byField.errors)

        val general = item.withFailure(ApiError.Network(IOException()))
        assertTrue(general.error!!.startsWith("Sem conexão"))
    }
}
