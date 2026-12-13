package com.example.domain

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PocketDatabase
import com.example.data.ProfileManager
import com.example.data.ReminderEntity
import com.example.widget.WidgetContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

object PocketNotificationManager {
    const val CHANNEL_REMINDERS = "pocket_reminders_alerts"
    const val CHANNEL_DETECTED_SMS = "pocket_detected_sms"

    const val ACTION_TRIGGER_REMINDER = "com.example.pocketmanager.ACTION_TRIGGER_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_REMINDER_TITLE = "extra_reminder_title"
    const val EXTRA_REMINDER_DESC = "extra_reminder_desc"
    const val EXTRA_REMINDER_TIME_LABEL = "extra_reminder_time_label"
    const val EXTRA_REMINDER_WORKSPACE = "extra_reminder_workspace"
    const val EXTRA_REMINDER_ADVANCE_MIN = "extra_reminder_advance_min"

    private const val PREFS_NAME = "pocket_notif_prefs"
    private const val KEY_PERMISSION_PROMPTED = "post_notif_prompted_once"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val remindersChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Reminders & Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled personal reminders, due alerts, and early warning notifications"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 220L, 120L, 220L)
            enableLights(true)
            lightColor = Color.parseColor("#52E0A1")
            setSound(defaultSound, null)
        }

        val smsChannel = NotificationChannel(
            CHANNEL_DETECTED_SMS,
            "Detected Bank SMS",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when a new bank or card SMS is queued for 4-step review"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 100L, 180L)
            enableLights(true)
            lightColor = Color.parseColor("#52E0A1")
            setSound(defaultSound, null)
        }

        nm.createNotificationChannel(remindersChannel)
        nm.createNotificationChannel(smsChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val appCtx = context.applicationContext
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(appCtx).areNotificationsEnabled()
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return am.canScheduleExactAlarms()
    }

    fun shouldAutoPromptNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (hasNotificationPermission(context)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_PERMISSION_PROMPTED, false)
    }

    fun markNotificationPermissionPrompted(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_PERMISSION_PROMPTED, true).apply()
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun parseReminderTriggerMillis(remindAt: String, advanceMinutes: Int): Long? {
        val clean = remindAt.trim()
        if (clean.length < 16) return null
        val scheduledMs = runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
                isLenient = false
            }.parse(clean.take(16))?.time
        }.getOrNull() ?: return null
        val offsetMs = advanceMinutes.coerceAtLeast(0) * 60_000L
        return scheduledMs - offsetMs
    }

    private fun reminderRequestCode(reminderId: Int, workspaceName: String): Int {
        val wsHash = (workspaceName.hashCode() and 0xFF)
        return 40_000 + (wsHash * 1000) + (reminderId and 0x3FF)
    }

    fun scheduleReminder(
        context: Context,
        reminder: ReminderEntity,
        workspaceName: String = "Personal"
    ) {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)

        if (reminder.isDone) {
            cancelReminder(appCtx, reminder.id, workspaceName)
            return
        }

        val triggerAtMs = parseReminderTriggerMillis(reminder.remindAt, reminder.advanceMinutes) ?: return
        val now = System.currentTimeMillis()
        // Skip alarms whose trigger time has already passed by more than 60 seconds
        if (triggerAtMs < now - 60_000L) return
        val effectiveTriggerMs = maxOf(triggerAtMs, now + 1_500L)

        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val timePart = if (reminder.remindAt.length >= 16) reminder.remindAt.substring(11, 16) else "09:00"
        val datePart = reminder.remindAt.take(10)
        val displayWhen = "${FormatUtils.shortDate(datePart)} · $timePart"

        val alarmIntent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_REMINDER_TITLE, reminder.title)
            putExtra(EXTRA_REMINDER_DESC, reminder.description.orEmpty())
            putExtra(EXTRA_REMINDER_TIME_LABEL, displayWhen)
            putExtra(EXTRA_REMINDER_WORKSPACE, workspaceName)
            putExtra(EXTRA_REMINDER_ADVANCE_MIN, reminder.advanceMinutes)
        }

        val reqCode = reminderRequestCode(reminder.id, workspaceName)
        val pi = PendingIntent.getBroadcast(
            appCtx,
            reqCode,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMs, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMs, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMs, pi)
            }
        } catch (_: SecurityException) {
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, effectiveTriggerMs, pi)
            }
        } catch (_: Exception) {
        }
    }

    fun cancelReminder(
        context: Context,
        reminderId: Int,
        workspaceName: String = "Personal"
    ) {
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appCtx, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            appCtx,
            reminderRequestCode(reminderId, workspaceName),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.cancel(pi) }
        runCatching { NotificationManagerCompat.from(appCtx).cancel(50_000 + reminderId) }
    }

    fun rescheduleAllActiveRemindersAsync(context: Context, onFinished: (() -> Unit)? = null) {
        val appCtx = context.applicationContext
        scope.launch {
            try {
                rescheduleAllActiveRemindersSuspend(appCtx)
            } finally {
                onFinished?.invoke()
            }
        }
    }

    suspend fun rescheduleAllActiveRemindersSuspend(context: Context) {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)
        val profiles = ProfileManager.getInstance(appCtx).getProfiles()
        for (profile in profiles) {
            runCatching {
                val dao = PocketDatabase.getDatabase(appCtx, profile.dbName).pocketDao()
                val activeReminders = dao.getRemindersList().filter { !it.isDone }
                for (rem in activeReminders) {
                    scheduleReminder(appCtx, rem, profile.name)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun showReminderNotification(
        context: Context,
        reminderId: Int,
        title: String,
        description: String,
        timeLabel: String,
        workspaceName: String,
        advanceMinutes: Int
    ) {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)
        if (!hasNotificationPermission(appCtx)) return

        val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = "com.example.pocketmanager.NOTIF_REMINDER_$reminderId"
            putExtra(WidgetContract.EXTRA_WIDGET_ACTION, WidgetContract.ACTION_OPEN_REMINDERS)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val tapPi = PendingIntent.getActivity(
            appCtx,
            51_000 + (reminderId and 0x3FF),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val leadNote = when {
            advanceMinutes >= 1440 -> "Starts in ${advanceMinutes / 1440} day(s)"
            advanceMinutes >= 60 -> "Starts in ${advanceMinutes / 60} hr"
            advanceMinutes > 0 -> "Starts in $advanceMinutes min"
            else -> "Scheduled now"
        }
        val bodyText = buildString {
            append("$workspaceName · $timeLabel ($leadNote)")
            if (description.isNotBlank()) {
                append("\n")
                append(description)
            }
        }

        val notif = NotificationCompat.Builder(appCtx, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_pocket_notify)
            .setColor(Color.parseColor("#0B6B54"))
            .setContentTitle(title.ifBlank { "Pocket Manager Reminder" })
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(tapPi)
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(50_000 + reminderId, notif)
        }
    }

    @SuppressLint("MissingPermission")
    fun showDetectedSmsNotification(
        context: Context,
        detectedId: Int,
        senderOrApp: String,
        partyOrMerchant: String,
        amountPaise: Long,
        detectedType: String,
        rawMessage: String
    ) {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)
        if (!hasNotificationPermission(appCtx)) return
        if (amountPaise <= 0L) return

        val amountStr = MemberExpenseReportEngine.formatMinorUnits(amountPaise)
        val kindLabel = if (detectedType.equals("income", ignoreCase = true)) "Credit" else "Debit"
        val title = "New Bank SMS Detected ($amountStr)"
        val summaryLine = buildString {
            append(senderOrApp.ifBlank { "Bank / Card SMS" })
            if (partyOrMerchant.isNotBlank() && !partyOrMerchant.equals(senderOrApp, ignoreCase = true)) {
                append(" · ")
                append(partyOrMerchant)
            }
            append(" ($kindLabel) — Tap to review & save")
        }

        val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = "com.example.pocketmanager.NOTIF_SMS_$detectedId"
            putExtra(WidgetContract.EXTRA_WIDGET_ACTION, WidgetContract.ACTION_OPEN_SMS_REVIEW)
            putExtra(WidgetContract.EXTRA_SMS_DETECTED_ID, detectedId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val tapPi = PendingIntent.getActivity(
            appCtx,
            61_000 + (detectedId and 0x3FF),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(appCtx, CHANNEL_DETECTED_SMS)
            .setSmallIcon(R.drawable.ic_stat_pocket_notify)
            .setColor(Color.parseColor("#0B6B54"))
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$summaryLine\n\"${rawMessage.take(140)}\""
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(tapPi)
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(60_000 + (detectedId and 0x3FF), notif)
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != PocketNotificationManager.ACTION_TRIGGER_REMINDER) return

        val reminderId = intent.getIntExtra(PocketNotificationManager.EXTRA_REMINDER_ID, 0)
        val title = intent.getStringExtra(PocketNotificationManager.EXTRA_REMINDER_TITLE).orEmpty()
        val desc = intent.getStringExtra(PocketNotificationManager.EXTRA_REMINDER_DESC).orEmpty()
        val timeLabel = intent.getStringExtra(PocketNotificationManager.EXTRA_REMINDER_TIME_LABEL).orEmpty()
        val workspace = intent.getStringExtra(PocketNotificationManager.EXTRA_REMINDER_WORKSPACE) ?: "Personal"
        val advanceMin = intent.getIntExtra(PocketNotificationManager.EXTRA_REMINDER_ADVANCE_MIN, 0)

        PocketNotificationManager.showReminderNotification(
            context = context.applicationContext,
            reminderId = reminderId,
            title = title,
            description = desc,
            timeLabel = timeLabel,
            workspaceName = workspace,
            advanceMinutes = advanceMin
        )
    }
}

class PocketBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        if (!relevant) return

        val pendingResult = goAsync()
        PocketNotificationManager.rescheduleAllActiveRemindersAsync(context.applicationContext) {
            runCatching { pendingResult.finish() }
        }
    }
}
