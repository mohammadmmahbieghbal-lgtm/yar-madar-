package ir.yarmadar.app
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
class AlarmActivity:ComponentActivity(){
 private var ringtone:Ringtone?=null
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true)}else{@Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)}
  window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  val id=intent.getLongExtra("id",1L);val title=intent.getStringExtra("title")?:"زمان انجام کار رسیده"
  startAlarmSound()
  setContent{MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFF28745C))){Column(Modifier.fillMaxSize().background(Color(0xFF183D32)).padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
   Icon(Icons.Default.Alarm,null,tint=Color.White,modifier=Modifier.size(76.dp));Spacer(Modifier.height(24.dp))
   Text("وقت انجام کاره!",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(16.dp));Text(title,color=Color.White,fontSize=20.sp);Spacer(Modifier.height(42.dp))
   Button(onClick={stopAlarm();ReminderScheduler.scheduleSnooze(this@AlarmActivity,TaskItem(id,title,System.currentTimeMillis()+300000L,true));finish()},modifier=Modifier.fillMaxWidth().height(56.dp),shape=RoundedCornerShape(18.dp)){Text("چرت ۵ دقیقه‌ای",fontSize=17.sp)}
   Spacer(Modifier.height(14.dp));OutlinedButton(onClick={stopAlarm();finish()},modifier=Modifier.fillMaxWidth().height(56.dp),shape=RoundedCornerShape(18.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Color.White)){Text("خاموش کردن زنگ",fontSize=17.sp)}
  }}}
 }
 private fun startAlarmSound(){val uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?:RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);ringtone=RingtoneManager.getRingtone(this,uri)?.apply{audioAttributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();if(Build.VERSION.SDK_INT>=28)isLooping=true;play()}}
 private fun stopAlarm(){ringtone?.stop();ringtone=null;(getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(intent.getLongExtra("id",1L).toInt())}
 override fun onDestroy(){stopAlarm();super.onDestroy()}
}
