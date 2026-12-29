package dev.gymtracker.app.workout.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors

/** Recebe o alarme do fim do descanso e a ação "Pular" da notificação. */
class RestAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val timer = EntryPointAccessors.fromApplication(context, RestTimerEntryPoint::class.java).restTimer()
        when (intent.action) {
            ACTION_FINISHED -> timer.onFinished()
            ACTION_SKIP -> timer.stop()
        }
    }

    companion object {
        const val ACTION_FINISHED = "dev.gymtracker.app.REST_FINISHED"
        const val ACTION_SKIP = "dev.gymtracker.app.REST_SKIP"
    }
}
