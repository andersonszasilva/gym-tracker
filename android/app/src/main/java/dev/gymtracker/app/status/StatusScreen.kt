package dev.gymtracker.app.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme

@Composable
fun StatusScreen(onBack: () -> Unit, viewModel: StatusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatusContent(state = state, onBack = onBack, onRetry = viewModel::check)
}

@Composable
private fun StatusContent(state: StatusUiState, onBack: () -> Unit, onRetry: () -> Unit) {
    ScreenScaffold(title = "Status da conexão", onBack = onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val (containerColor, contentColor) = when (state) {
                is StatusUiState.Connected ->
                    MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                is StatusUiState.Failed ->
                    MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                is StatusUiState.Checking ->
                    MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (state) {
                        is StatusUiState.Checking -> {
                            CircularProgressIndicator()
                            Text("Verificando…", style = MaterialTheme.typography.titleMedium)
                        }
                        is StatusUiState.Connected -> {
                            Text("Conectado", style = MaterialTheme.typography.titleLarge)
                            Text("Servidor: ${state.serverStatus} · autenticação OK")
                        }
                        is StatusUiState.Failed -> {
                            Text("Falha na conexão", style = MaterialTheme.typography.titleLarge)
                            Text(state.message)
                        }
                    }
                    Text("API: ${state.baseUrl}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(onClick = onRetry, enabled = state !is StatusUiState.Checking) {
                Text("Verificar novamente")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusConnectedPreview() {
    GymTrackerTheme(dynamicColor = false) {
        StatusContent(StatusUiState.Connected("http://10.0.2.2:8081/", "UP"), onBack = {}, onRetry = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun StatusFailedPreview() {
    GymTrackerTheme(dynamicColor = false) {
        StatusContent(
            StatusUiState.Failed("http://10.0.2.2:8081/", "Sem conexão com o servidor. Verifique se a API está rodando."),
            onBack = {},
            onRetry = {},
        )
    }
}
