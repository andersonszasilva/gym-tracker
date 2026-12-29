package dev.gymtracker.app.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A2: ao abrir o app com um treino em andamento, vai direto para ele (uma vez por abertura). */
@HiltViewModel
class ResumeWorkoutViewModel @Inject constructor(repository: SessionRepository) : ViewModel() {

    private val _resume = MutableStateFlow(false)
    val resume: StateFlow<Boolean> = _resume.asStateFlow()

    init {
        viewModelScope.launch {
            if (repository.current().getOrNull() != null) _resume.value = true
        }
    }

    fun onResumed() {
        _resume.value = false
    }
}
