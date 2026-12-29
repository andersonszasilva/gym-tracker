package dev.gymtracker.app.workout

import dev.gymtracker.app.workout.timer.RestTimer
import dev.gymtracker.app.workout.timer.RestTimerState
import kotlinx.coroutines.flow.MutableStateFlow

/** Timer sem relógio real: guarda só a duração pedida. */
class FakeRestTimer : RestTimer {
    override val state = MutableStateFlow<RestTimerState?>(null)

    override fun start(seconds: Int, label: String) {
        state.value = RestTimerState(seconds * 1000L, seconds, label)
    }

    override fun add(seconds: Int) {
        val current = state.value ?: return
        val total = current.totalSeconds + seconds
        state.value = if (total <= 0) null else current.copy(endsAtMillis = total * 1000L, totalSeconds = total)
    }

    override fun stop() {
        state.value = null
    }
}
