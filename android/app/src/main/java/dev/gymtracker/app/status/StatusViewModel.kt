package dev.gymtracker.app.status

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.userMessage
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StatusUiState {
    val baseUrl: String

    data class Checking(override val baseUrl: String) : StatusUiState
    data class Connected(override val baseUrl: String, val serverStatus: String) : StatusUiState
    data class Failed(override val baseUrl: String, val message: String) : StatusUiState
}

@HiltViewModel
class StatusViewModel @Inject constructor(
    private val repository: StatusRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<StatusUiState>(StatusUiState.Checking(repository.baseUrl))
    val state: StateFlow<StatusUiState> = _state.asStateFlow()

    init {
        check()
    }

    fun check() {
        _state.value = StatusUiState.Checking(repository.baseUrl)
        viewModelScope.launch {
            _state.value = repository.check().fold(
                onSuccess = { StatusUiState.Connected(it.baseUrl, it.serverStatus) },
                onFailure = { error ->
                    val message = (error as? ApiError)?.userMessage() ?: "Erro inesperado: ${error.message}"
                    StatusUiState.Failed(repository.baseUrl, message)
                },
            )
        }
    }
}
