package dev.gymtracker.app.workout.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Agenda um alarme exato para o fim do descanso ([RestAlarmReceiver] notifica) e mostra uma
 * notificação contínua com a contagem regressiva. O estado fica em SharedPreferences para
 * sobreviver ao processo ser encerrado.
 */
@Singleton
class AndroidRestTimer @Inject constructor(
    @ApplicationContext private val context: Context,
) : RestTimer {

    private val prefs = context.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = RestNotifications(context)

    private val _state = MutableStateFlow(restore())
    override val state: StateFlow<RestTimerState?> = _state.asStateFlow()

    override fun start(seconds: Int, label: String) {
        if (seconds <= 0) return stop()
        schedule(RestTimerState(System.currentTimeMillis() + seconds * 1000L, seconds, label))
    }

    override fun add(seconds: Int) {
        val current = _state.value ?: return
        val endsAt = current.endsAtMillis + seconds * 1000L
        if (endsAt <= System.currentTimeMillis()) return stop()
        schedule(current.copy(endsAtMillis = endsAt, totalSeconds = (current.totalSeconds + seconds).coerceAtLeast(1)))
    }

    override fun stop() {
        alarms.cancel(alarmIntent())
        notifications.cancelCountdown()
        clear()
    }

    /** Chamado pelo alarme: o descanso acabou. */
    internal fun onFinished() {
        val label = _state.value?.label
        notifications.cancelCountdown()
        notifications.showFinished(label)
        clear()
    }

    private fun schedule(timer: RestTimerState) {
        val pending = alarmIntent()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timer.endsAtMillis, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timer.endsAtMillis, pending)
        }
        notifications.cancelFinished()
        notifications.showCountdown(timer)
        prefs.edit {
            putLong(KEY_ENDS_AT, timer.endsAtMillis)
            putInt(KEY_TOTAL, timer.totalSeconds)
            putString(KEY_LABEL, timer.label)
        }
        _state.value = timer
    }

    private fun clear() {
        prefs.edit { clear() }
        _state.value = null
    }

    private fun restore(): RestTimerState? {
        val endsAt = prefs.getLong(KEY_ENDS_AT, 0)
        if (endsAt <= System.currentTimeMillis()) return null
        return RestTimerState(endsAt, prefs.getInt(KEY_TOTAL, 0), prefs.getString(KEY_LABEL, null).orEmpty())
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, RestAlarmReceiver::class.java).setAction(RestAlarmReceiver.ACTION_FINISHED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val KEY_ENDS_AT = "endsAt"
        const val KEY_TOTAL = "total"
        const val KEY_LABEL = "label"
    }
}

/** Acesso ao timer a partir do [RestAlarmReceiver], que o Hilt não injeta diretamente. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface RestTimerEntryPoint {
    fun restTimer(): AndroidRestTimer
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RestTimerModule {
    @Binds
    abstract fun restTimer(impl: AndroidRestTimer): RestTimer
}
