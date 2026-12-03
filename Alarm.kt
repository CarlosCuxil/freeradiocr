package com.calin.antenamundo.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.calin.antenamundo.app
import com.calin.antenamundo.data.AlarmConfig
import com.calin.antenamundo.playback.PlaybackService
import com.calin.antenamundo.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {

    fun canSchedule(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    /** Programa (o cancela) el próximo despertar. Usa setAlarmClock: Android lo respeta aunque el teléfono duerma. */
    fun schedule(context: Context, config: AlarmConfig) {
        val am = context.getSystemService(AlarmManager::class.java)
        val fire = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(fire)
        if (!config.enabled || config.days.isEmpty() || !canSchedule(context)) return
        val show = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(nextTrigger(config), show), fire)
    }

    fun nextTrigger(config: AlarmConfig, now: LocalDateTime = LocalDateTime.now()): Long {
        var t = now.withHour(config.hour).withMinute(config.minute).withSecond(0).withNano(0)
        if (!t.isAfter(now)) t = t.plusDays(1)
        var guard = 0
        while (t.dayOfWeek.value !in config.days && guard < 8) {
            t = t.plusDays(1)
            guard++
        }
        return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

/** Suena el despertador: arranca el servicio de radio en primer plano. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = Intent(context, PlaybackService::class.java).setAction(PlaybackService.ACTION_ALARM)
        ContextCompat.startForegroundService(context, service)
    }

    companion object {
        const val ACTION_FIRE = "com.calin.antenamundo.action.ALARM_FIRE"
    }
}

/** Al reiniciar el teléfono, Android borra las alarmas: las volvemos a programar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmScheduler.schedule(context, context.app.library.alarm.first())
            } finally {
                pending.finish()
            }
        }
    }
}
