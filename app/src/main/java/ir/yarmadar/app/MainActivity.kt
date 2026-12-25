package ir.yarmadar.app

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

private val Green=Color(0xFF28745C)
private val Ink=Color(0xFF20352F)
private val Mint=Color(0xFFE5F2EB)
private val Canvas=Color(0xFFF5F7F4)
private val Muted=Color(0xFF77847D)
private val Vazirmatn=FontFamily(
    Font(R.font.vazirmatn_regular,FontWeight.Normal),
    Font(R.font.vazirmatn_medium,FontWeight.Medium),
    Font(R.font.vazirmatn_bold,FontWeight.Bold)
)

class MainActivity:ComponentActivity(){
    private val askNotifications=registerForActivityResult(ActivityResultContracts.RequestPermission()){}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        if(Build.VERSION.SDK_INT>=33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent{YarMadarScreen()}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YarMadarScreen(){
    val context=LocalContext.current
    var tasks by remember{mutableStateOf(TaskStore.load(context).sortedBy{it.time})}
    var showEditor by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf<TaskItem?>(null)}
    var filter by remember{mutableStateOf("همه")}
    var selectedCalendarDate by remember{mutableStateOf<Long?>(null)}
    var updateInfo by remember{mutableStateOf<AppUpdate?>(null)}
    var updateNotice by remember{mutableStateOf<String?>(null)}
    var downloadId by remember{mutableStateOf<Long?>(null)}
    var downloadProgress by remember{mutableStateOf<DownloadProgress?>(null)}
    var showDownloadProgress by remember{mutableStateOf(false)}
    var showSettings by remember{mutableStateOf(false)}
    var darkMode by remember{mutableStateOf(context.getSharedPreferences("yar_madar_ui",0).getBoolean("dark",false))}
    val scope= rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val savedId = UpdateManager.savedDownloadId(context)
        if (savedId != -1L) {
            downloadId = savedId
            showDownloadProgress = true
        }
    }
    LaunchedEffect(downloadId) {
        val id = downloadId ?: return@LaunchedEffect
        while (true) {
            val progress = UpdateManager.getProgress(context, id)
            if (progress == null) {
                delay(1000)
                val retry = UpdateManager.getProgress(context, id)
                if (retry == null) {
                    downloadProgress = null
                    downloadId = null
                    updateNotice = "وضعیت دانلود پیدا نشد. دوباره بررسی و دانلود را انجام بده."
                    break
                }
                downloadProgress = retry
            } else {
                downloadProgress = progress
            }
            when {
                progress?.isSuccessful == true -> {
                    downloadProgress = progress
                    showDownloadProgress = false
                    if (UpdateManager.canInstallPackages(context)) {
                        try {
                            if (!UpdateManager.installDownloaded(context, id)) {
                                updateNotice = "فایل دانلود شد اما برای باز کردن نصب‌کننده پیدا نشد. از اعلان دانلود، فایل را باز کن."
                            }
                        } catch (_: Exception) {
                            updateNotice = "باز کردن نصب‌کننده ناموفق بود. فایل دانلودشده را از اعلان‌ها باز کن."
                        }
                    } else {
                        updateNotice = "دانلود کامل شد. برای نصب، مجوز نصب برنامه را فعال کن و دوباره روی فایل دانلودشده بزن."
                        UpdateManager.openInstallPermission(context)
                    }
                    downloadId = null
                    break
                }
                progress?.isFailed == true -> {
                    UpdateManager.clearDownload(context, id)
                    downloadProgress = null
                    showDownloadProgress = false
                    downloadId = null
                    updateNotice = "دانلود ناموفق بود (کد خطا: \${progress.reason}). اینترنت را بررسی کن و دوباره تلاش کن."
                    break
                }
                else -> delay(500)
            }
        }
    }
    val backupLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null) try{context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(TaskStore.exportJson(context))};Toast.makeText(context,"نسخه پشتیبان ذخیره شد",Toast.LENGTH_SHORT).show()}catch(e:Exception){Toast.makeText(context,"ذخیره پشتیبان ناموفق بود",Toast.LENGTH_LONG).show()}
    }
    val restoreLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) try{
            val json=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}?:throw IOException("empty")
            tasks.forEach{ReminderScheduler.cancel(context,it)}
            val restored=TaskStore.importJson(context,json)
            tasks=restored.sortedBy{it.time}
            ReminderScheduler.rescheduleAll(context)
            Toast.makeText(context,"اطلاعات بازیابی شد",Toast.LENGTH_SHORT).show()
        }catch(e:Exception){Toast.makeText(context,"فایل پشتیبان معتبر نیست",Toast.LENGTH_LONG).show()}
    }
    fun persist(list:List<TaskItem>){tasks=list.sortedBy{it.time};TaskStore.save(context,tasks)}
    val today=Calendar.getInstance()
    val todayTasks=tasks.filter{sameDay(it.time,today)}
    val completed=todayTasks.count{it.done}
    val remaining=todayTasks.size-completed
    val visible=if(selectedCalendarDate!=null) tasks.filter{sameDay(it.time,Calendar.getInstance().apply{timeInMillis=selectedCalendarDate!!})} else when(filter){
        "امروز"->tasks.filter{sameDay(it.time,today)}
        "آینده"->tasks.filter{it.time>endToday(today)&&!it.done}
        "انجام‌شده"->tasks.filter{it.done}
        else->tasks
    }
    MaterialTheme(
        colorScheme=if(darkMode) darkColorScheme(primary=Color(0xFF70C5A0),onPrimary=Color(0xFF09251A),secondary=Color(0xFFDAA66B),background=Color(0xFF101A17),surface=Color(0xFF1C2A25),onSurface=Color(0xFFE5F1EA),onSurfaceVariant=Color(0xFFB0BFB6)) else lightColorScheme(primary=Green,onPrimary=Color.White,secondary=Color(0xFFDAA66B),background=Canvas,surface=Color.White,onSurface=Ink,onSurfaceVariant=Muted),
        shapes=Shapes(extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(18.dp),large=RoundedCornerShape(26.dp),extraLarge=RoundedCornerShape(30.dp))
    ){
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,androidx.compose.material3.LocalTextStyle provides TextStyle(fontFamily=Vazirmatn)){
            Scaffold(containerColor=if(darkMode)Color(0xFF101A17) else Canvas,floatingActionButton={
                ExtendedFloatingActionButton(onClick={editing=null;showEditor=true},containerColor=Green,contentColor=Color.White,shape=RoundedCornerShape(18.dp),icon={Icon(Icons.Default.Add,null)},text={Text("افزودن کار",fontWeight=FontWeight.Bold)})
            }){padding->
                LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(horizontal=18.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
                    item{Header(remaining,completed,todayTasks.size,
                        onSettings={showSettings=true},
                        onUpdate={
                            updateInfo=null
                            updateNotice="در حال بررسی نسخه جدید…"
                            scope.launch {
                                try {
                                    val found=withContext(Dispatchers.IO){UpdateManager.check(context)}
                                    updateInfo=found
                                    updateNotice=when { found==null -> "برنامه شما به‌روز است 🌿"; found.requiresManualInstall -> "برای فعال شدن به‌روزرسانی خودکار، این نسخه را یک‌بار از گیت‌هاب نصب کنید. اگر نسخه قبلی نصب است، نصب مستقیم ممکن است به‌دلیل امضای متفاوت انجام نشود؛ حذف نسخه قبلی هم اطلاعات ذخیره‌شده را پاک می‌کند. پس از نصب این نسخه، به‌روزرسانی‌های بعدی از داخل برنامه انجام می‌شوند."; else -> "نسخه ${found.versionName} آماده نصب است. پس از دانلود، نصب را تأیید کنید." }
                                } catch(e:Exception) {
                                    updateNotice="بررسی به‌روزرسانی انجام نشد. اتصال اینترنت را بررسی کنید."
                                }
                            }
                        }
                    )}
                    item{
                        MonthlyCalendarCard(tasks,selectedCalendarDate,{dayTime->selectedCalendarDate=if(selectedCalendarDate!=null&&sameDay(selectedCalendarDate!!,Calendar.getInstance().apply{timeInMillis=dayTime}))null else dayTime;filter="همه"})
                    }
                    item{
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text("برنامه‌ها",fontSize=21.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface);Text("همه کارهایت را یک‌جا ببین",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                            Surface(color=Mint,shape=RoundedCornerShape(12.dp)){Text("${tasks.size} کار",Modifier.padding(horizontal=12.dp,vertical=7.dp),color=Green,fontSize=12.sp,fontWeight=FontWeight.Bold)}
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf("همه","امروز","آینده","انجام‌شده").forEach{label->
                                FilterChip(selected=filter==label,onClick={filter=label;selectedCalendarDate=null},label={Text(label,fontSize=12.sp)},shape=RoundedCornerShape(12.dp),colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Green,selectedLabelColor=Color.White,containerColor=MaterialTheme.colorScheme.surface))
                            }
                        }
                    }
                    if(visible.isEmpty()) item{EmptyState(filter)}
                    else items(visible,key={it.id}){task->
                        TaskCard(task,
                            onDone={val changed=task.copy(done=!task.done);if(changed.done)ReminderScheduler.cancel(context,task) else ReminderScheduler.schedule(context,changed);persist(tasks.map{if(it.id==task.id)changed else it})},
                            onEdit={editing=task;showEditor=true},
                            onDelete={ReminderScheduler.cancel(context,task);persist(tasks.filterNot{it.id==task.id})})
                    }
                }
            }
            if(showSettings) AlertDialog(
                onDismissRequest={showSettings=false},
                title={Text("تنظیمات یار مادر",fontWeight=FontWeight.Bold)},
                text={Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){Text("حالت تاریک",Modifier.weight(1f));Switch(checked=darkMode,onCheckedChange={darkMode=it;context.getSharedPreferences("yar_madar_ui",0).edit().putBoolean("dark",it).apply()})}
                    Text("پشتیبان‌گیری و بازیابی",fontWeight=FontWeight.Bold)
                    Text("یک فایل از همه کارها و تنظیمات تکرارشان ذخیره کن یا آن را بازیابی کن.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick={backupLauncher.launch("yar-madar-backup.json")},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.SaveAlt,null);Spacer(Modifier.width(8.dp));Text("ساخت نسخه پشتیبان")}
                    OutlinedButton(onClick={restoreLauncher.launch(arrayOf("application/json","text/*"))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Restore,null);Spacer(Modifier.width(8.dp));Text("بازیابی نسخه پشتیبان")}
                    OutlinedButton(onClick={if(Build.VERSION.SDK_INT>=31)context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+context.packageName))) else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Alarm,null);Spacer(Modifier.width(8.dp));Text("مجوز زنگ ساعت")}
                }},
                confirmButton={TextButton(onClick={showSettings=false}){Text("بستن")}}
            )
            if(updateNotice!=null) AlertDialog(
                onDismissRequest={updateNotice=null;updateInfo=null},
                title={Text(if(updateInfo==null)"به‌روزرسانی یار مادر" else "نسخه جدید آماده است",fontWeight=FontWeight.Bold)},
                text={Text(updateNotice!!)},
                confirmButton={TextButton(onClick={
                    val info=updateInfo
                    updateNotice=null;updateInfo=null
                    if(info!=null) {
                        if (!UpdateManager.canInstallPackages(context)) {
                            UpdateManager.openInstallPermission(context)
                            updateNotice="برای نصب به‌روزرسانی، مجوز «نصب برنامه‌های ناشناس» را فعال کن و دوباره دانلود را بزن."
                        } else {
                            try {
                                val id=UpdateManager.startDownload(context,info.apkUrl)
                                downloadId=id
                                downloadProgress=null
                                showDownloadProgress=true
                            } catch(e:Exception) {
                                updateNotice="شروع دانلود ناموفق بود. اتصال اینترنت را بررسی کن و دوباره تلاش کن."
                            }
                        }
                    }
                }){Text(if(updateInfo==null)"باشه" else if(updateInfo?.requiresManualInstall==true)"باز کردن گیت‌هاب" else "دانلود و نصب")}},
                dismissButton={if(updateInfo!=null)TextButton(onClick={updateNotice=null;updateInfo=null}){Text("بعداً")}}
            )
            if(showDownloadProgress && downloadId!=null) AlertDialog(
                onDismissRequest={showDownloadProgress=false},
                title={Text("دریافت به‌روزرسانی",fontWeight=FontWeight.Bold)},
                text={
                    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                        Text("نسخه جدید یار مادر در حال دانلود است. می‌توانی این پنجره را ببندی؛ دانلود ادامه پیدا می‌کند.",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        val p=downloadProgress
                        if(p!=null){
                            LinearProgressIndicator(progress={if(p.total>0)p.percent/100f else 0f},modifier=Modifier.fillMaxWidth())
                            Text("\${p.percent}٪  •  \${android.text.format.Formatter.formatFileSize(context,p.downloaded)} از \${android.text.format.Formatter.formatFileSize(context,p.total)}",fontSize=12.sp)
                        } else {
                            LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
                            Text("در حال آماده‌سازی دانلود…",fontSize=12.sp)
                        }
                    }
                },
                confirmButton={TextButton(onClick={showDownloadProgress=false}){Text("ادامه در پس‌زمینه")}}
            )
            if(showEditor) TaskEditor(editing,{showEditor=false}){title,time,alarm,repeat->
                val old=editing
                val item=TaskItem(old?.id?:System.currentTimeMillis(),title,time,alarm,false,repeat)
                if(old!=null)ReminderScheduler.cancel(context,old)
                persist(if(old==null)tasks+item else tasks.map{if(it.id==old.id)item else it})
                ReminderScheduler.schedule(context,item)
                showEditor=false
            }
        }
    }
}


@Composable
private fun MonthlyCalendarCard(tasks:List<TaskItem>,selected:Long?,onSelect:(Long)->Unit){
    var monthTime by remember{mutableLongStateOf(jalaliMonthShift(System.currentTimeMillis(),0))}
    val cells=jalaliMonthGrid(monthTime)
    Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(1.dp)){
        Column(Modifier.fillMaxWidth().padding(14.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text("تقویم شمسی",fontSize=16.sp,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurface,modifier=Modifier.weight(1f))
                IconButton(onClick={monthTime=jalaliMonthShift(monthTime,-1)}){Icon(Icons.Default.ChevronRight,"ماه قبل",tint=Green)}
                Text(jalaliMonthTitle(monthTime),fontSize=13.sp,fontWeight=FontWeight.Bold,color=Green)
                IconButton(onClick={monthTime=jalaliMonthShift(monthTime,1)}){Icon(Icons.Default.ChevronLeft,"ماه بعد",tint=Green)}
            }
            Row(Modifier.fillMaxWidth()){
                listOf("ش","ی","د","س","چ","پ","ج").forEach{day->Box(Modifier.weight(1f).height(28.dp),contentAlignment=Alignment.Center){Text(day,fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,fontWeight=FontWeight.Bold)}}
            }
            cells.chunked(7).forEach{week->
                Row(Modifier.fillMaxWidth()){
                    week.forEach{day->
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp),contentAlignment=Alignment.Center){
                            if(day!=null){
                                val stamp=jalaliDayTimestamp(monthTime,day)
                                val isSelected=selected!=null&&sameDay(selected,Calendar.getInstance().apply{timeInMillis=stamp})
                                val hasTasks=tasks.any{sameDay(it.time,Calendar.getInstance().apply{timeInMillis=stamp})}
                                Surface(onClick={onSelect(stamp)},shape=CircleShape,color=if(isSelected)Green else Color.Transparent){
                                    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                                        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                                            Text(persianDigits(day.toString()),fontSize=12.sp,color=if(isSelected)Color.White else Ink,fontWeight=if(isSelected)FontWeight.Bold else FontWeight.Normal)
                                            if(hasTasks&&!isSelected)Box(Modifier.padding(top=2.dp).size(4.dp).clip(CircleShape).background(Green))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if(selected!=null){Text("برای لغو فیلتر، دوباره همان روز را انتخاب کنید.",fontSize=10.sp,color=Muted,modifier=Modifier.padding(top=5.dp))}
        }
    }
}

@Composable
private fun Header(remaining:Int,completed:Int,total:Int,onSettings:()->Unit,onUpdate:()->Unit){
    val date=persianDateText(System.currentTimeMillis(),true,false)
    Card(shape=RoundedCornerShape(28.dp),elevation=CardDefaults.cardElevation(5.dp),colors=CardDefaults.cardColors(containerColor=Green)){
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF1D5947),Color(0xFF34866A),Color(0xFF63A486))))){
            Column(Modifier.padding(22.dp).fillMaxWidth()){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text("یار مادر",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold);Text(date,color=Color(0xFFDCEFE4),fontSize=13.sp)}
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Surface(onClick=onUpdate,color=Color(0x33FFFFFF),shape=CircleShape){Box(Modifier.size(44.dp),contentAlignment=Alignment.Center){Icon(Icons.Default.SystemUpdateAlt,"بررسی به‌روزرسانی",tint=Color.White)}}
                        Surface(onClick=onSettings,color=Color(0x33FFFFFF),shape=CircleShape){Box(Modifier.size(44.dp),contentAlignment=Alignment.Center){Icon(Icons.Default.NotificationsActive,"تنظیم یادآورها",tint=Color.White)}}
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(if(remaining==0)"امروز وقتِ نفس کشیدنه 🌿" else "امروز رو با آرامش پیش ببر",color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment=Alignment.Bottom){
                    Text(remaining.toString(),color=Color.White,fontSize=42.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.width(8.dp));Text("کار باقی‌مانده",color=Color(0xFFE4F2E9),fontSize=14.sp,modifier=Modifier.padding(bottom=7.dp))
                    Spacer(Modifier.weight(1f));Text("$completed از $total انجام‌شده",color=Color(0xFFE4F2E9),fontSize=12.sp)
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress={if(total==0)0f else completed.toFloat()/total},modifier=Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),color=Color.White,trackColor=Color(0x44FFFFFF))
            }
        }
    }
}

@Composable
private fun TaskCard(task:TaskItem,onDone:()->Unit,onEdit:()->Unit,onDelete:()->Unit){
    Card(shape=RoundedCornerShape(21.dp),colors=CardDefaults.cardColors(containerColor=if(task.done)MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(1.dp)){
        Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
            Surface(onClick=onDone,shape=RoundedCornerShape(13.dp),color=if(task.done)Green else Mint){Box(Modifier.size(43.dp),contentAlignment=Alignment.Center){Icon(if(task.done)Icons.Default.CheckCircle else Icons.Default.Check,null,tint=if(task.done)Color.White else Green)}}
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)){
                Text(task.title,fontSize=16.sp,fontWeight=FontWeight.Bold,color=if(task.done)Muted else Ink)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment=Alignment.CenterVertically){
                    Icon(Icons.Default.CalendarMonth,null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(14.dp));Spacer(Modifier.width(4.dp));Text(persianDateText(task.time,false,true),fontSize=11.sp,color=Muted)
                    if(task.hasAlarm&&!task.done){Spacer(Modifier.width(8.dp));Icon(Icons.Default.Alarm,null,tint=Color(0xFFB47A36),modifier=Modifier.size(14.dp));Spacer(Modifier.width(3.dp));Text("زنگ",fontSize=11.sp,color=Color(0xFF9A692E))};if(task.repeat!="هرگز"){Spacer(Modifier.width(7.dp));Text(task.repeat,fontSize=10.sp,color=Green)}
                }
            }
            IconButton(onClick=onEdit){Icon(Icons.Default.Edit,"ویرایش",tint=Muted,modifier=Modifier.size(19.dp))}
            IconButton(onClick=onDelete){Icon(Icons.Default.Delete,"حذف",tint=Color(0xFFB66B68),modifier=Modifier.size(19.dp))}
        }
    }
}

@Composable
private fun EmptyState(filter:String){
    Card(shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.fillMaxWidth().padding(28.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Surface(color=Mint,shape=CircleShape){Box(Modifier.size(70.dp),contentAlignment=Alignment.Center){Icon(Icons.Default.EventAvailable,null,tint=Green,modifier=Modifier.size(34.dp))}}
            Spacer(Modifier.height(15.dp));Text(if(filter=="همه")"هنوز کاری ثبت نشده" else "موردی برای نمایش نیست",fontSize=17.sp,fontWeight=FontWeight.Bold,color=Ink)
            Spacer(Modifier.height(7.dp));Text("با زدن دکمه افزودن کار، برنامه‌ات را مرتب کن.",fontSize=12.sp,color=Muted)
        }
    }
}

@Composable
private fun TaskEditor(initial:TaskItem?,onDismiss:()->Unit,onSave:(String,Long,Boolean,String)->Unit){
    val context=LocalContext.current
    var title by remember{mutableStateOf(initial?.title?:"")}
    var time by remember{mutableLongStateOf(initial?.time?:System.currentTimeMillis()+3600000L)}
    var alarm by remember{mutableStateOf(initial?.hasAlarm?:true)}
    var repeat by remember{mutableStateOf(initial?.repeat?:"هرگز")}
    var repeatExpanded by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=onDismiss,shape=RoundedCornerShape(26.dp),title={Text(if(initial==null)"کار تازه" else "ویرایش کار",fontWeight=FontWeight.Bold,fontSize=20.sp)},
        text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
            OutlinedTextField(value=title,onValueChange={title=it},label={Text("عنوان کار")},placeholder={Text("مثلاً تماس با پزشک")},singleLine=true,shape=RoundedCornerShape(15.dp),modifier=Modifier.fillMaxWidth())
            OutlinedButton(onClick={
                val c=Calendar.getInstance().apply{timeInMillis=time}
                showPersianDatePicker(context,time){selected->time=selected}
            },modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){Icon(Icons.Default.CalendarMonth,null);Spacer(Modifier.width(8.dp));Text(persianDateText(time,false,false))}
            OutlinedButton(onClick={
                val c=Calendar.getInstance().apply{timeInMillis=time}
                TimePickerDialog(context,{_,h,m->time=Calendar.getInstance().apply{timeInMillis=time;set(Calendar.HOUR_OF_DAY,h);set(Calendar.MINUTE,m);set(Calendar.SECOND,0)}.timeInMillis},c.get(Calendar.HOUR_OF_DAY),c.get(Calendar.MINUTE),true).show()
            },modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){Icon(Icons.Default.Alarm,null);Spacer(Modifier.width(8.dp));Text(persianTime(time))}
            Surface(color=Mint,shape=RoundedCornerShape(15.dp)){Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.NotificationsActive,null,tint=Green);Spacer(Modifier.width(8.dp));Text("زنگ ساعت",Modifier.weight(1f),fontSize=14.sp);Switch(checked=alarm,onCheckedChange={alarm=it})}}
            Text("در زمان تعیین‌شده، زنگ مثل ساعت پخش می‌شود.",fontSize=11.sp,color=Muted)
            Box {
                OutlinedButton(onClick={repeatExpanded=true},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){
                    Icon(Icons.Default.Repeat,null);Spacer(Modifier.width(8.dp));Text("تکرار: $repeat")
                }
                DropdownMenu(expanded=repeatExpanded,onDismissRequest={repeatExpanded=false}){
                    listOf("هرگز","روزانه","هفتگی","ماهانه").forEach{choice->
                        DropdownMenuItem(text={Text(choice)},onClick={repeat=choice;repeatExpanded=false})
                    }
                }
            }
        }},
        confirmButton={Button(enabled=title.isNotBlank(),onClick={onSave(title.trim(),time,alarm,repeat)},shape=RoundedCornerShape(13.dp)){Text("ذخیره کار")}},
        dismissButton={TextButton(onClick=onDismiss){Text("انصراف")}}
    )
}

private fun sameDay(time:Long,day:Calendar):Boolean{val c=Calendar.getInstance().apply{timeInMillis=time};return c.get(Calendar.YEAR)==day.get(Calendar.YEAR)&&c.get(Calendar.DAY_OF_YEAR)==day.get(Calendar.DAY_OF_YEAR)}
private fun endToday(day:Calendar)=Calendar.getInstance().apply{timeInMillis=day.timeInMillis;set(Calendar.HOUR_OF_DAY,23);set(Calendar.MINUTE,59);set(Calendar.SECOND,59);set(Calendar.MILLISECOND,999)}.timeInMillis
