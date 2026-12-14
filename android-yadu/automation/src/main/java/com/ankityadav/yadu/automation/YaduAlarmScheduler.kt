package com.ankityadav.yadu.automation

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ankityadav.yadu.memory.PersonalAlarmEntity
import com.ankityadav.yadu.memory.YaduDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class AlarmScheduleStatus(
    val exactAlarmsAllowed: Boolean,
    val scheduledCount: Int,
    val note: String
)

/**
 * Reliable Android AlarmManager scheduler supporting exact/inexact timing checks,
 * weekly repeat masks, custom TTS voice messages, Snooze & Stop actions, and reboot persistence.
 */
object YaduAlarmScheduler {

    const val ACTION_ALARM_TRIGGERED = "com.ankityadav.yadu.action.ALARM_TRIGGERED"
    const val ACTION_ALARM_SNOOZE = "com.ankityadav.yadu.action.ALARM_SNOOZE"
    const val ACTION_ALARM_STOP = "com.ankityadav.yadu.action.ALARM_STOP"
    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_ALARM_LABEL = "alarm_label"
    const val EXTRA_VOICE_MSG = "voice_message"
    const val EXTRA_SNOOZE_MINS = "snooze_minutes"
    const val EXTRA_SPEECH_RATE = "speech_rate"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarm(context: Context, alarm: PersonalAlarmEntity): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return true
        }
        val triggerMs = computeNextTriggerMillis(alarm.hour, alarm.minute, alarm.daysCsv, alarm.repeatDaily)
        val pending = buildTriggerPendingIntent(context, alarm)

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
                Log.w("YaduAlarm", "Scheduled inexact alarm '${alarm.label}' (exact alarm permission not granted)")
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
                Log.d("YaduAlarm", "Scheduled exact alarm '${alarm.label}' at $triggerMs")
            }
            true
        } catch (se: SecurityException) {
            Log.e("YaduAlarm", "SecurityException scheduling alarm: ${se.message}")
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
            false
        }
    }

    fun scheduleSnooze(context: Context, alarmId: String, label: String, voiceMsg: String, snoozeMinutes: Int, speechRate: Float) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerMs = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 60) * 60_000L
        val intent = Intent(context, YaduAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGERED
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, "$label (Snoozed)")
            putExtra(EXTRA_VOICE_MSG, voiceMsg)
            putExtra(EXTRA_SNOOZE_MINS, snoozeMinutes)
            putExtra(EXTRA_SPEECH_RATE, speechRate)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, YaduAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGERED
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    suspend fun rescheduleAllEnabled(context: Context): AlarmScheduleStatus {
        val dao = YaduDatabase.getInstance(context).memoryDao()
        val enabledAlarms = dao.getEnabledAlarmsOnce()
        val exactAllowed = canScheduleExactAlarms(context)
        enabledAlarms.forEach { scheduleAlarm(context, it) }
        val note = if (exactAllowed) {
            "Exact alarms enabled and ${enabledAlarms.size} schedule(s) active."
        } else {
            "Exact alarm permission disabled in Android Settings; using battery-friendly approximate timing."
        }
        return AlarmScheduleStatus(exactAllowed, enabledAlarms.size, note)
    }

    fun computeNextTriggerMillis(hour: Int, minute: Int, daysCsv: String, repeatDaily: Boolean, nowMs: Long = System.currentTimeMillis()): Long {
        val allowedDays = if (repeatDaily || daysCsv.isBlank()) {
            setOf(0, 1, 2, 3, 4, 5, 6)
        } else {
            daysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet().ifEmpty { setOf(0, 1, 2, 3, 4, 5, 6) }
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
        }
        if (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        for (i in 0..7) {
            val dayZeroSun = cal.get(Calendar.DAY_OF_WEEK) - 1 // Calendar.SUNDAY == 1 -> 0
            if (dayZeroSun in allowedDays) {
                return cal.timeInMillis
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun buildTriggerPendingIntent(context: Context, alarm: PersonalAlarmEntity): PendingIntent {
        val intent = Intent(context, YaduAlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGERED
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_VOICE_MSG, alarm.customVoiceMessage)
            putExtra(EXTRA_SNOOZE_MINS, alarm.snoozeMinutes)
            putExtra(EXTRA_SPEECH_RATE, alarm.speechRate)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class YaduAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(YaduAlarmScheduler.EXTRA_ALARM_ID) ?: return
        val label = intent.getStringExtra(YaduAlarmScheduler.EXTRA_ALARM_LABEL) ?: "YADU Reminder"
        val voiceMsg = intent.getStringExtra(YaduAlarmScheduler.EXTRA_VOICE_MSG) ?: label
        val snoozeMins = intent.getIntExtra(YaduAlarmScheduler.EXTRA_SNOOZE_MINS, 5)
        val speechRate = intent.getFloatExtra(YaduAlarmScheduler.EXTRA_SPEECH_RATE, 1.0f)

        when (intent.action) {
            YaduAlarmScheduler.ACTION_ALARM_TRIGGERED -> {
                val svc = Intent(context, YaduAlarmSpeechService::class.java).apply {
                    putExtra(YaduAlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(YaduAlarmScheduler.EXTRA_ALARM_LABEL, label)
                    putExtra(YaduAlarmScheduler.EXTRA_VOICE_MSG, voiceMsg)
                    putExtra(YaduAlarmScheduler.EXTRA_SNOOZE_MINS, snoozeMins)
                    putExtra(YaduAlarmScheduler.EXTRA_SPEECH_RATE, speechRate)
                }
                runCatching { ContextCompat.startForegroundService(context, svc) }
                // Re-arm recurring alarm for next occurrence
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val alarm = YaduDatabase.getInstance(context).memoryDao().getAlarmById(alarmId)
                        if (alarm != null && alarm.enabled) {
                            YaduAlarmScheduler.scheduleAlarm(context, alarm)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            YaduAlarmScheduler.ACTION_ALARM_SNOOZE -> {
                context.stopService(Intent(context, YaduAlarmSpeechService::class.java))
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(2042)
                YaduAlarmScheduler.scheduleSnooze(context, alarmId, label, voiceMsg, snoozeMins, speechRate)
            }
            YaduAlarmScheduler.ACTION_ALARM_STOP -> {
                context.stopService(Intent(context, YaduAlarmSpeechService::class.java))
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(2042)
            }
        }
    }
}

class YaduBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    YaduAlarmScheduler.rescheduleAllEnabled(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

class YaduAlarmSpeechService : Service(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var pendingMessage: String = ""
    private var speechRate: Float = 1.0f

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getStringExtra(YaduAlarmScheduler.EXTRA_ALARM_ID) ?: "alarm"
        val label = intent?.getStringExtra(YaduAlarmScheduler.EXTRA_ALARM_LABEL) ?: "YADU Alarm"
        val msg = intent?.getStringExtra(YaduAlarmScheduler.EXTRA_VOICE_MSG)?.ifBlank { label } ?: label
        val snoozeMins = intent?.getIntExtra(YaduAlarmScheduler.EXTRA_SNOOZE_MINS, 5) ?: 5
        speechRate = intent?.getFloatExtra(YaduAlarmScheduler.EXTRA_SPEECH_RATE, 1.0f) ?: 1.0f
        pendingMessage = msg

        postAlarmNotification(alarmId, label, msg, snoozeMins, speechRate)

        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply { play() }
        } catch (_: Exception) {
        }

        tts = TextToSpeech(this, this)
        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS && pendingMessage.isNotBlank()) {
            tts?.language = Locale.Builder().setLanguage("en").setRegion("IN").build()
            tts?.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
            tts?.speak(pendingMessage, TextToSpeech.QUEUE_FLUSH, null, "yadu-alarm")
        }
    }

    private fun postAlarmNotification(
        alarmId: String,
        label: String,
        message: String,
        snoozeMins: Int,
        rate: Float
    ) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("yadu_alarm_channel", "YADU Alarms & Routines", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch)
        }
        val baseCode = alarmId.hashCode()
        val snoozeIntent = Intent(this, YaduAlarmReceiver::class.java).apply {
            action = YaduAlarmScheduler.ACTION_ALARM_SNOOZE
            putExtra(YaduAlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(YaduAlarmScheduler.EXTRA_ALARM_LABEL, label)
            putExtra(YaduAlarmScheduler.EXTRA_VOICE_MSG, message)
            putExtra(YaduAlarmScheduler.EXTRA_SNOOZE_MINS, snoozeMins)
            putExtra(YaduAlarmScheduler.EXTRA_SPEECH_RATE, rate)
        }
        val stopIntent = Intent(this, YaduAlarmReceiver::class.java).apply {
            action = YaduAlarmScheduler.ACTION_ALARM_STOP
            putExtra(YaduAlarmScheduler.EXTRA_ALARM_ID, alarmId)
        }
        val snoozePi = PendingIntent.getBroadcast(
            this, baseCode + 101, snoozeIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getBroadcast(
            this, baseCode + 102, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, "yadu_alarm_channel")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, "Snooze ${snoozeMins}m", snoozePi)
            .addAction(0, "Stop", stopPi)
            .build()
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, 2042, notif, fgType)
        } catch (_: Exception) {
            try {
                val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                if (canNotify) {
                    nm?.notify(2042, notif)
                }
            } catch (_: SecurityException) {
            }
        }
    }

    override fun onDestroy() {
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
