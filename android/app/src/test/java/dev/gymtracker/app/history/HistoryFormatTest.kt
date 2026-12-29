package dev.gymtracker.app.history

import dev.gymtracker.app.history.progress.nearest
import dev.gymtracker.app.history.progress.niceTicks
import dev.gymtracker.app.workout.formatDeltaKg
import dev.gymtracker.app.workout.formatLongDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFormatTest {

    @Test
    fun `diferenca com sinal`() {
        assertEquals("+2,5 kg", formatDeltaKg(2.5))
        assertEquals("−10 kg", formatDeltaKg(-10.0))
        assertEquals("sem mudança", formatDeltaKg(0.0))
    }

    @Test
    fun `data longa no fuso de Sao Paulo`() {
        // 01h UTC do dia 29 ainda é dia 28 em São Paulo
        assertEquals("seg., 28/12/2026", formatLongDate("2026-12-29T01:00:00Z", ZoneId.of("America/Sao_Paulo")))
    }

    @Test
    fun `marcas do eixo cobrem o intervalo com passos redondos`() {
        val ticks = niceTicks(60.0, 114.0)
        assertTrue(ticks.first() <= 60.0 && ticks.last() >= 114.0)
        assertEquals(listOf(60.0, 80.0, 100.0, 120.0), ticks)
        val flat = niceTicks(80.0, 80.0) // um só treino
        assertTrue(flat.first() < 80.0 && flat.last() > 80.0)
    }

    @Test
    fun `toque escolhe o treino mais proximo no tempo`() {
        val xs = listOf(0.0, 10.0, 100.0)
        assertEquals(0, nearest(0f, 0f, 100f, xs))
        assertEquals(1, nearest(8f, 0f, 100f, xs))
        assertEquals(2, nearest(70f, 0f, 100f, xs))
        assertEquals(2, nearest(500f, 0f, 100f, xs)) // fora do gráfico: limita ao fim
    }
}
