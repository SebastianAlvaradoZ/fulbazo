package com.vapsa.fulbazo.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vapsa.fulbazo.R
import com.vapsa.fulbazo.domain.model.MatchStatus
import com.vapsa.fulbazo.domain.repository.AuthRepository
import com.vapsa.fulbazo.domain.repository.CourtRepository
import com.vapsa.fulbazo.domain.repository.MatchRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import com.vapsa.fulbazo.ui.navigation.LaunchTarget

/** Acceso a los mismos repositorios que utiliza la aplicación. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface MatchReminderDependencies {
    fun authRepository(): AuthRepository
    fun matchRepository(): MatchRepository
    fun courtRepository(): CourtRepository
}

/** Registra un único trabajo periódico para toda la aplicación. */
@Singleton
class MatchReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun start() {

        val request = PeriodicWorkRequestBuilder<MatchReminderWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "fulbazo_match_reminders",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

/** Revisa los próximos partidos del usuario y avisa durante los 60 minutos previos. */
class MatchReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        createChannel()
        if (!canPostNotifications()) {
            Log.d(TAG, "Notificaciones deshabilitadas")
            return Result.success()
        }
        val channel = applicationContext.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_ID)
        if (channel?.importance == NotificationManager.IMPORTANCE_NONE) {
            Log.d(TAG, "Canal de recordatorios deshabilitado")
            return Result.success()
        }

        return try {
            withTimeoutOrNull(25_000L) { checkMatches() } ?: Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "Error del recordatorio: ${error.javaClass.simpleName}")
            Result.retry()
        }
    }

    private suspend fun checkMatches(): Result {
        val dependencies = EntryPointAccessors.fromApplication(
            applicationContext,
            MatchReminderDependencies::class.java,
        )
        val auth = dependencies.authRepository()
        // Con la app cerrada el perfil no está cargado: se usa la sesión que Firebase
        // guarda en el teléfono, igual que el widget.
        val userId = withTimeoutOrNull(5_000L) { auth.observeSessionUserId().first() }
        if (userId == null) {
            Log.d(TAG, "No hay sesion disponible")
            return Result.success()
        }
        val now = LocalDateTime.now(ZoneId.of("America/Lima"))
        val allMatches = dependencies.matchRepository().observeMatches().first()
        val ownMatches = allMatches.filter { userId in it.playerIds }
        Log.d(TAG, "Hora Lima: $now; partidos propios: ${ownMatches.size}")
        ownMatches.forEach { Log.d(TAG, "Fecha: ${it.dateTime}; estado: ${it.status}") }
        val matches = ownMatches.filter { match ->
            userId in match.playerIds &&
                    match.status != MatchStatus.CANCELLED &&
                    match.status != MatchStatus.FINISHED &&
                    match.dateTime.isAfter(now) &&
                    !match.dateTime.isAfter(now.plusMinutes(60))
        }

        Log.d(TAG, "Partidos elegibles: ${matches.size}")
        if (matches.isEmpty()) return Result.success()

        val courts = dependencies.courtRepository().observeCourts().first().associateBy { it.id }
        val preferences = applicationContext.getSharedPreferences("match_reminders", Context.MODE_PRIVATE)
        createChannel()

        for (match in matches) {
            if (auth.observeSessionUserId().first() != userId || !canPostNotifications()) break
            if (!match.dateTime.isAfter(LocalDateTime.now(ZoneId.of("America/Lima")))) continue
            val key = "$userId:${match.id}:${match.dateTime}"
            if (preferences.getBoolean(key, false)) {
                Log.d(TAG, "Recordatorio ya registrado")
                continue
            }

            val courtName = courts[match.courtId]?.name ?: applicationContext.getString(R.string.reminder_court_fallback)
            val time = match.dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
            showReminder(key, match.id, courtName, time)
            Log.d(TAG, "Notificacion enviada al sistema")
            // Persiste el aviso incluso si la aplicación se reinicia.
            preferences.edit().putBoolean(key, true).commit()
        }
        return Result.success()
    }

    @Suppress("MissingPermission")
    private fun showReminder(key: String, matchId: String, courtName: String, time: String) {
        // Al tocarlo se abre el partido (si no hay sesión, después del Login).
        val openApp = LaunchTarget.intent(applicationContext, LaunchTarget.MatchDetail(matchId))
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(applicationContext.getString(R.string.reminder_title))
            .setContentText(applicationContext.getString(R.string.reminder_text, courtName, time))
            .setStyle(NotificationCompat.BigTextStyle().bigText(applicationContext.getString(R.string.reminder_text_long, courtName, time)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)

        if (openApp != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    applicationContext,
                    key.hashCode(),
                    openApp,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        NotificationManagerCompat.from(applicationContext).notify("match_reminder:$key", 1, builder.build())
    }

    private fun canPostNotifications(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, applicationContext.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = applicationContext.getString(R.string.reminder_channel_description) }
        applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val TAG = "FulbazoReminder"
        const val CHANNEL_ID = "match_reminders"
    }
}
