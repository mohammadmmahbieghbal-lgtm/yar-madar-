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

data class TaskItem(val id: Long, val title: String, val time: Long, val hasAlarm: Boolean, val done: Boolean = false, val repeat: String = "هرگز")
object TaskStore {
 private const val PREFS="yar_madar"; private const val KEY="tasks"
 fun load(context:Context):MutableList<TaskItem>{ val a=JSONArray(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"[]")?:"[]"); return MutableList(a.length()){i->val o=a.getJSONObject(i);TaskItem(o.getLong("id"),o.getString("title"),o.getLong("time"),o.optBoolean("alarm"),o.optBoolean("done"), o.optString("repeat", "هرگز"))} }
 fun save(context:Context,tasks:List<TaskItem>){val a=JSONArray();tasks.forEach{t->a.put(JSONObject().put("id",t.id).put("title",t.title).put("time",t.time).put("alarm",t.hasAlarm).put("done",t.done).put("repeat",t.repeat))};context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString(KEY,a.toString()).apply()}
 fun exportJson(context:Context):String=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"[]")?:"[]"
 fun importJson(context:Context,json:String):MutableList<TaskItem>{
  val a=JSONArray(json)
  val imported=MutableList(a.length()){i->val o=a.getJSONObject(i);TaskItem(o.getLong("id"),o.getString("title"),o.getLong("time"),o.optBoolean("alarm"),o.optBoolean("done"),o.optString("repeat","هرگز"))}
  save(context,imported)
  return imported
 }
}
object ReminderScheduler {
 fun schedule(context:Context,task:TaskItem){
  if(!task.hasAlarm||task.done||task.time<=System.currentTimeMillis())return
  val manager=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  if(Build.VERSION.SDK_INT>=31&&!manager.canScheduleExactAlarms())return
  val i=Intent(context,ReminderReceiver::class.java).putExtra("id",task.id).putExtra("title",task.title)
  val p=PendingIntent.getBroadcast(context,task.id.toInt(),i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val show=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  manager.setAlarmClock(AlarmManager.AlarmClockInfo(task.time,show),p)
 }
 fun scheduleSnooze(context:Context,task:TaskItem){
  val manager=context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  if(Build.VERSION.SDK_INT>=31&&!manager.canScheduleExactAlarms())return
  val i=Intent(context,ReminderReceiver::class.java).putExtra("id",task.id).putExtra("title",task.title).putExtra("snooze",true)
  val p=PendingIntent.getBroadcast(context,task.id.toInt() xor Int.MIN_VALUE,i,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val show=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  manager.setAlarmClock(AlarmManager.AlarmClockInfo(task.time,show),p)
 }
 fun cancel(context:Context,task:TaskItem){val p=PendingIntent.getBroadcast(context,task.id.toInt(),Intent(context,ReminderReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(p);(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(task.id.toInt())}
 fun rescheduleAll(context:Context){TaskStore.load(context).forEach{schedule(context,it)}}
}
class ReminderReceiver:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){
  val id=intent.getLongExtra("id",1L);val title=intent.getStringExtra("title")?:"زمان انجام کار رسیده"
  val tasks=TaskStore.load(context)
  val task=tasks.firstOrNull{it.id==id}
  if(!intent.getBooleanExtra("snooze",false) && task!=null && task.repeat!="هرگز" && !task.done){
   val calendar=java.util.Calendar.getInstance().apply{timeInMillis=task.time}
   when(task.repeat){"روزانه"->calendar.add(java.util.Calendar.DAY_OF_YEAR,1);"هفتگی"->calendar.add(java.util.Calendar.WEEK_OF_YEAR,1);"ماهانه"->calendar.add(java.util.Calendar.MONTH,1)}
   val next=task.copy(time=calendar.timeInMillis)
   TaskStore.save(context,tasks.map{if(it.id==id)next else it})
   ReminderScheduler.schedule(context,next)
  }
  val alarm=Intent(context,AlarmActivity::class.java).putExtra("id",id).putExtra("title",title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
  val full=PendingIntent.getActivity(context,id.toInt(),alarm,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager;val channel="yar_madar_alarm"
  if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel(channel,"زنگ ساعت",NotificationManager.IMPORTANCE_HIGH))
  val n=NotificationCompat.Builder(context,channel).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("⏰ یار مادر").setContentText(title).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setFullScreenIntent(full,true).setContentIntent(full).setOngoing(true).setAutoCancel(false).build()
  manager.notify(id.toInt(),n)
 }
}
class BootReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent?){if(intent?.action==Intent.ACTION_BOOT_COMPLETED)ReminderScheduler.rescheduleAll(context)}}
