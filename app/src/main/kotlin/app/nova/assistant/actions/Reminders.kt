package app.nova.assistant.actions

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.nova.assistant.NovaApp
import app.nova.assistant.R
import app.nova.assistant.data.Reminder
import app.nova.core.Times
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import app.nova.assistant.nova
import app.nova.assistant.ui.MainActivity

object Reminders {
    fun schedule(context: Context, reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val fire = pending(context, reminder)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.at, fire)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.at, fire)
        }
    }

    fun cancel(context: Context, reminder: Reminder) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, reminder))
        context.nova.store.removeReminder(reminder.id)
    }

    /** Android forgets alarms on restart, so set them all again. */
    fun rescheduleAll(context: Context) = context.nova.store.reminders.value.forEach { schedule(context, it) }

    private fun pending(context: Context, reminder: Reminder): PendingIntent = PendingIntent.getBroadcast(
        context, reminder.id.toInt(),
        Intent(context, ReminderReceiver::class.java).putExtra("id", reminder.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = context.nova.store
        val reminder = store.reminders.value.firstOrNull { it.id == intent.getLongExtra("id", -1) } ?: return
        if (reminder.days.isEmpty()) store.removeReminder(reminder.id) else {
            val zone = ZoneId.systemDefault()
            val time = Instant.ofEpochMilli(reminder.at).atZone(zone).toLocalTime()
            val next = Times.nextOn(time, reminder.days, LocalDateTime.now()).atZone(zone).toInstant().toEpochMilli()
            store.moveReminder(reminder.id, next)
            Reminders.schedule(context, reminder.copy(at = next))
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, NovaApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_nova)
            .setContentTitle(reminder.text)
            .setContentText(context.getString(R.string.reminder_from_nova))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(1000 + reminder.id.toInt(), notification)
    }
}
