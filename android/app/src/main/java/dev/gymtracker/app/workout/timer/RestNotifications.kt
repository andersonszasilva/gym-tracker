package dev.gymtracker.app.workout.timer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.gymtracker.app.R

/** Notificações do descanso: contagem regressiva (silenciosa) e aviso de fim (com vibração). */
internal class RestNotifications(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    init {
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_COUNTDOWN, "Descanso em andamento", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Contagem regressiva do descanso entre séries"
                setShowBadge(false)
            },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_FINISHED, "Fim do descanso", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisa com vibração quando o descanso acaba"
                enableVibration(true)
                vibrationPattern = VIBRATION
            },
        )
    }

    fun showCountdown(timer: RestTimerState) {
        val skip = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, RestAlarmReceiver::class.java).setAction(RestAlarmReceiver.ACTION_SKIP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Descansando")
            .setContentText(timer.label.ifBlank { null })
            .setWhen(timer.endsAtMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openApp())
            .addAction(0, "Pular", skip)
            .build()
        notify(ID_COUNTDOWN, notification)
    }

    fun showFinished(label: String?) {
        val notification = NotificationCompat.Builder(context, CHANNEL_FINISHED)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Descanso terminado")
            .setContentText(label?.takeIf { it.isNotBlank() }?.let { "Próxima série: $it" } ?: "Hora da próxima série")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openApp())
            .build()
        notify(ID_FINISHED, notification)
    }

    fun cancelCountdown() = manager.cancel(ID_COUNTDOWN)

    fun cancelFinished() = manager.cancel(ID_FINISHED)

    private fun notify(id: Int, notification: android.app.Notification) {
        // Sem a permissão (Android 13+) o timer funciona só dentro do app.
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33
        if (allowed) manager.notify(id, notification)
    }

    /** Volta ao app como se tocasse no ícone (traz a tarefa existente para a frente). */
    private fun openApp(): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 2, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private companion object {
        const val CHANNEL_COUNTDOWN = "rest_countdown"
        const val CHANNEL_FINISHED = "rest_finished"
        const val ID_COUNTDOWN = 100
        const val ID_FINISHED = 101
        val VIBRATION = longArrayOf(0, 400, 200, 400, 200, 600)
    }
}
