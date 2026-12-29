package dev.gymtracker.app.workout.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.plan.picker.CatalogPicker

@Composable
fun SessionPickerScreen(onDone: () -> Unit, viewModel: SessionPickerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    CatalogPicker(
        title = if (state.replacing) "Trocar exercício" else "Adicionar ao treino",
        hint = if (state.replacing) "Escolha o exercício que entra no lugar." else "Cada toque adiciona o exercício ao fim do treino.",
        adding = state.adding,
        added = state.added,
        message = state.message,
        onDismissMessage = viewModel::dismissMessage,
        onPick = viewModel::pick,
        onDone = onDone,
        doneLabel = if (state.replacing) null else "Concluir",
    )
}
