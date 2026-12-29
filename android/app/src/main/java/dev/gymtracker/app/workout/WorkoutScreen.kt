package dev.gymtracker.app.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.EmptyState
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.plan.ExerciseRef
import dev.gymtracker.app.plan.PlanSummary
import dev.gymtracker.app.plan.formatReps
import dev.gymtracker.app.plan.formatRest
import dev.gymtracker.app.workout.components.ConfirmDialog
import dev.gymtracker.app.workout.components.EntryDialog
import dev.gymtracker.app.workout.components.NotesDialog
import dev.gymtracker.app.workout.components.SetDialog
import dev.gymtracker.app.workout.timer.RestTimerState
import java.time.Instant
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(
    onAddExercises: (sessionId: String) -> Unit,
    onSwapExercise: (sessionId: String, entryId: String) -> Unit,
    onOpenStatus: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val rest by viewModel.restTimer.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Short)
            viewModel.dismissMessage()
        }
    }
    if (state.session != null) RequestNotificationPermission()

    val session = state.session
    ScreenScaffold(
        title = session?.title ?: "Treino",
        snackbarHostState = snackbar,
        actions = {
            if (session != null) {
                TextButton(onClick = viewModel::askFinish, enabled = !state.busy) { Text("Finalizar") }
                SessionMenu(onNotes = viewModel::openNotes, onCancel = viewModel::askCancel)
            } else {
                IconButton(onClick = onOpenStatus) {
                    Icon(painterResource(R.drawable.ic_cloud), contentDescription = "Status da conexão")
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> LoadingState()
                state.error != null -> ErrorState(state.error!!, viewModel::load)
                session == null -> StartContent(
                    plans = state.plans,
                    finished = state.finished,
                    busy = state.busy,
                    onStart = viewModel::start,
                    onDismissFinished = viewModel::dismissFinished,
                )
                else -> SessionContent(
                    session = session,
                    state = state,
                    rest = rest,
                    actions = SessionActions(
                        onDraftChange = viewModel::onDraftChange,
                        onAddSet = viewModel::addSet,
                        onOpenSet = viewModel::openSet,
                        onOpenEntry = viewModel::openEntry,
                        onAddExercises = { onAddExercises(session.id) },
                        onNotes = viewModel::openNotes,
                        onAddRest = viewModel::addRest,
                        onSkipRest = viewModel::skipRest,
                    ),
                )
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    state.setForm?.let { form ->
        SetDialog(
            form = form,
            onChange = viewModel::onSetFormChange,
            onConfirm = viewModel::submitSet,
            onRemove = viewModel::removeSet,
            onDismiss = viewModel::dismissSetForm,
        )
    }
    state.entryForm?.let { form ->
        EntryDialog(
            form = form,
            onChange = viewModel::onEntryFormChange,
            onConfirm = viewModel::submitEntry,
            onSwap = {
                viewModel.dismissEntryForm()
                session?.let { onSwapExercise(it.id, form.entryId) }
            },
            onRemove = viewModel::askRemoveEntry,
            onDismiss = viewModel::dismissEntryForm,
        )
    }
    state.notesForm?.let { form ->
        NotesDialog(
            form = form,
            onChange = viewModel::onNotesChange,
            onConfirm = viewModel::submitNotes,
            onDismiss = viewModel::dismissNotes,
        )
    }
    if (session != null) {
        state.confirm?.let { confirm ->
            ConfirmDialog(
                confirm = confirm,
                session = session,
                busy = state.busy,
                onConfirm = viewModel::confirm,
                onDismiss = viewModel::dismissConfirm,
            )
        }
    }
}

/** Android 13+: o aviso de fim do descanso precisa da permissão de notificações. */
@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun SessionMenu(onNotes: () -> Unit, onCancel: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "Mais opções")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Anotação do treino") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_notes), contentDescription = null) },
                onClick = { open = false; onNotes() },
            )
            DropdownMenuItem(
                text = { Text("Cancelar treino") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_close), contentDescription = null) },
                onClick = { open = false; onCancel() },
            )
        }
    }
}

// ---------- sem treino em andamento ----------

@Composable
private fun StartContent(
    plans: List<PlanSummary>,
    finished: SessionDetail?,
    busy: Boolean,
    onStart: (planId: String?) -> Unit,
    onDismissFinished: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        finished?.let { done ->
            item { FinishedCard(done, onDismissFinished) }
        }
        item {
            Text(
                "Iniciar treino",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            )
        }
        if (plans.isEmpty()) {
            item {
                Text(
                    "Nenhuma ficha ativa. Monte uma na aba Fichas ou comece um treino livre.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        items(plans, key = PlanSummary::id) { plan ->
            ListItem(
                modifier = Modifier.clickable(enabled = !busy) { onStart(plan.id) },
                headlineContent = { Text(plan.name, style = MaterialTheme.typography.titleMedium) },
                supportingContent = {
                    val count = if (plan.itemCount == 1) "1 exercício" else "${plan.itemCount} exercícios"
                    Text(listOfNotNull(plan.description, count).joinToString(" · "))
                },
                trailingContent = { Icon(painterResource(R.drawable.ic_workout), contentDescription = "Iniciar") },
            )
            HorizontalDivider()
        }
        item {
            OutlinedButton(
                onClick = { onStart(null) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Treino livre")
            }
        }
    }
}

@Composable
private fun FinishedCard(session: SessionDetail, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Treino concluído", style = MaterialTheme.typography.titleMedium)
                Text(session.title)
                Text(summaryLine(session.durationSeconds ?: 0, session.setCount, session.volumeKg))
            }
            IconButton(onClick = onDismiss) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Fechar resumo")
            }
        }
    }
}

/** "42:07 · 18 séries · 5.400 kg". */
fun summaryLine(durationSeconds: Long, sets: Int, volumeKg: Double): String {
    val count = if (sets == 1) "1 série" else "$sets séries"
    return "${formatElapsed(durationSeconds)} · $count · ${formatKg(volumeKg)} kg"
}

// ---------- treino em andamento ----------

private data class SessionActions(
    val onDraftChange: (entryId: String, SetDraft) -> Unit,
    val onAddSet: (entryId: String) -> Unit,
    val onOpenSet: (entryId: String, setId: String) -> Unit,
    val onOpenEntry: (entryId: String) -> Unit,
    val onAddExercises: () -> Unit,
    val onNotes: () -> Unit,
    val onAddRest: (Int) -> Unit,
    val onSkipRest: () -> Unit,
)

/** Relógio que avança a cada segundo, para cronômetros na tela. */
@Composable
private fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000)
        }
    }
    return now
}

@Composable
private fun SessionContent(session: SessionDetail, state: WorkoutUiState, rest: RestTimerState?, actions: SessionActions) {
    val now = rememberNow()
    val startedAt = remember(session.startedAt) { runCatching { Instant.parse(session.startedAt).toEpochMilli() }.getOrNull() }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                startedAt?.let { formatElapsed((now - it) / 1000) } ?: "",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            val count = if (session.setCount == 1) "1 série" else "${session.setCount} séries"
            Text(
                "$count · ${formatKg(session.volumeKg)} kg",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (session.stale) {
            Banner("Este treino está aberto há mais de 12 horas. Finalize ou cancele se esqueceu de fechar.")
        }
        rest?.takeIf { it.remainingSeconds(now) > 0 }?.let { RestBar(it, now, actions.onAddRest, actions.onSkipRest) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (session.exercises.isEmpty()) {
                item {
                    EmptyState(
                        title = "Nenhum exercício",
                        message = "Adicione os exercícios conforme for fazendo.",
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            items(session.exercises, key = SessionEntry::id) { entry ->
                EntryCard(
                    entry = entry,
                    draft = state.draftFor(entry),
                    saving = entry.id in state.savingSets,
                    actions = actions,
                )
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = actions.onAddExercises, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Adicionar exercício")
                    }
                    session.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Text(
                            "Anotação: $notes",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(onClick = actions.onNotes),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Banner(text: String) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** Descanso em contagem regressiva, com ajuste rápido (F3.3). */
@Composable
private fun RestBar(rest: RestTimerState, now: Long, onAdd: (Int) -> Unit, onSkip: () -> Unit) {
    val remaining = rest.remainingSeconds(now)
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_timer), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Descanso ${formatElapsed(remaining)}", style = MaterialTheme.typography.titleMedium)
                    if (rest.label.isNotBlank()) {
                        Text(rest.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = { onAdd(-15) }) { Text("−15s") }
                TextButton(onClick = { onAdd(30) }) { Text("+30s") }
                TextButton(onClick = onSkip) { Text("Pular") }
            }
            LinearProgressIndicator(
                progress = { if (rest.totalSeconds > 0) remaining.toFloat() / rest.totalSeconds else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun EntryCard(entry: SessionEntry, draft: SetDraft, saving: Boolean, actions: SessionActions) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { actions.onOpenEntry(entry.id) }.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(entry.exercise.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        entry.targetLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(painterResource(R.drawable.ic_edit), contentDescription = "Descanso, anotação e mais")
            }
            entry.planNotes?.takeIf { it.isNotBlank() }?.let { NoteLine("Ficha: $it") }
            entry.notes?.takeIf { it.isNotBlank() }?.let { NoteLine("Anotação: $it") }
            entry.previous?.takeIf { it.sets.isNotEmpty() }?.let { previous ->
                NoteLine(
                    "Última vez (${formatShortDate(previous.finishedAt)}): " +
                        previous.sets.joinToString(", ") { formatSet(it.weightKg, it.reps) + if (it.warmup) " (aq.)" else "" },
                )
            }
            entry.sets.forEach { set ->
                SetRow(set) { actions.onOpenSet(entry.id, set.id) }
            }
            QuickSetRow(
                setNumber = entry.sets.size + 1,
                draft = draft,
                saving = saving,
                onChange = { actions.onDraftChange(entry.id, it) },
                onSubmit = { actions.onAddSet(entry.id) },
            )
        }
    }
}

/** "3 × 8–12 · descanso 1:30" (sem alvo em treino livre ou exercício adicionado). */
private fun SessionEntry.targetLine(): String {
    val target = if (targetSets != null && targetRepsMin != null && targetRepsMax != null) {
        "$targetSets × ${formatReps(targetRepsMin, targetRepsMax)} · "
    } else {
        ""
    }
    return "${target}descanso ${formatRest(restSeconds)}"
}

@Composable
private fun NoteLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
    )
}

@Composable
private fun SetRow(set: SetEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${set.setNumber}", modifier = Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (set.weightKg == 0.0) "${set.reps} reps" else "${formatKg(set.weightKg)} kg × ${set.reps}",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (set.warmup) {
            Text("aquecimento", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

/** Próxima série já preenchida: um toque em ✓ registra (A3). */
@Composable
private fun QuickSetRow(
    setNumber: Int,
    draft: SetDraft,
    saving: Boolean,
    onChange: (SetDraft) -> Unit,
    onSubmit: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$setNumber", modifier = Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = draft.weight,
            onValueChange = { onChange(draft.copy(weight = it)) },
            label = { Text("kg") },
            isError = draft.weightError != null,
            supportingText = draft.weightError?.let { { Text(it) } },
            singleLine = true,
            enabled = !saving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = draft.reps,
            onValueChange = { onChange(draft.copy(reps = it)) },
            label = { Text("reps") },
            isError = draft.repsError != null,
            supportingText = draft.repsError?.let { { Text(it) } },
            singleLine = true,
            enabled = !saving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.weight(1f),
        )
        FilterChip(
            selected = draft.warmup,
            onClick = { onChange(draft.copy(warmup = !draft.warmup)) },
            label = { Text("Aq.") },
            enabled = !saving,
        )
        FilledIconButton(onClick = onSubmit, enabled = !saving) {
            if (saving) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(painterResource(R.drawable.ic_check), contentDescription = "Registrar série $setNumber")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SessionPreview() {
    val entry = SessionEntry(
        id = "s1",
        position = 1,
        exercise = ExerciseRef("e1", "Supino reto", "PEITO", "BARRA"),
        targetSets = 3,
        targetRepsMin = 8,
        targetRepsMax = 12,
        restSeconds = 90,
        planNotes = "Pegada média",
        sets = listOf(SetEntry("x1", 1, 40.0, 12, warmup = true), SetEntry("x2", 2, 80.0, 8)),
        previous = Previous("old", "2026-12-22T10:00:00Z", listOf(PreviousSet(1, 77.5, 8))),
    )
    val session = SessionDetail("1", "p1", "A", "IN_PROGRESS", Instant.now().minusSeconds(900).toString(), exercises = listOf(entry))
    GymTrackerTheme(dynamicColor = false) {
        SessionContent(
            session = session,
            state = WorkoutUiState(loading = false, session = session),
            rest = RestTimerState(System.currentTimeMillis() + 60_000, 90, "Supino reto"),
            actions = SessionActions({ _, _ -> }, {}, { _, _ -> }, {}, {}, {}, {}, {}),
        )
    }
}
