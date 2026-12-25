package ir.yarmadar.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject

data class TaskItem(val id: Long, val title: String, val time: Long, val hasAlarm: Boolean, val done: Boolean = false)

object TaskStore {
    private const val PREFS = "yar_madar"
    private const val KEY = "tasks"
    fun load(context: Context): MutableList<TaskItem> {
        val array = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]")
        return MutableList(array.length()) { i ->
            val o = array.getJSONObject(i)
            TaskItem(o.getLong("id"), o.getString("title"), o.getLong("time"), o.optBoolean("alarm"), o.optBoolean("done"))
        }
    }
    fun save(context: Context, tasks: List<TaskItem>) {
        val array = JSONArray()
        tasks.forEach { t -> array.put(JSONObject().put("id", t.id).put("title", t.title).put("time", t.time).put("alarm", t.hasAlarm).put("done", t.done)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}

object ReminderScheduler {
    fun schedule(context: Context, task: TaskItem) {
        if (!task.hasAlarm || task.done || task.time <= System.currentTimeMillis()) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms()) return
        val intent = Intent(context, ReminderReceiver::class.java).putExtra("id", task.id).putExtra("title", task.title)
        val pending = PendingIntent.getBroadcast(context, task.id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, task.time, pending)
    }
    fun cancel(context: Context, task: TaskItem) {
        val pending = PendingIntent.getBroadcast(context, task.id.toInt(), Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
    }
    fun rescheduleAll(context: Context) { TaskStore.load(context).forEach { schedule(context, it) } }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "yar_madar_reminders"
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channel, "یادآوری‌ها", NotificationManager.IMPORTANCE_HIGH))
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("یار مادر")
            .setContentText(intent.getStringExtra("title") ?: "یادآوری کار")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        manager.notify(intent.getLongExtra("id", 1L).toInt(), notification)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) ReminderScheduler.rescheduleAll(context)
    }
}
