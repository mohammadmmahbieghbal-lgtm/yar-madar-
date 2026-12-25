package ir.yarmadar.app

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { YarMadarScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YarMadarScreen() {
    val context = LocalContext.current
    var tasks by remember { mutableStateOf(TaskStore.load(context).sortedBy { it.time }) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskItem?>(null) }
    fun persist(updated: List<TaskItem>) { tasks = updated.sortedBy { it.time }; TaskStore.save(context, tasks) }

    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF477A68), secondary = androidx.compose.ui.graphics.Color(0xFFE2A66A), background = androidx.compose.ui.graphics.Color(0xFFF7F8F4))) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { TopAppBar(title = { Column {
                Text("یار مادر", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("برنامه‌ریزی ساده برای هر روز", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }, actions = { IconButton(onClick = {
                if (Build.VERSION.SDK_INT >= 31) context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
            }) { Text("🔔", fontSize = 21.sp) } }) },
            floatingActionButton = { FloatingActionButton(onClick = { editing = null; showEditor = true }) { Icon(Icons.Default.Add, contentDescription = "افزودن") } }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(12.dp))
                val today = Calendar.getInstance()
                val todayTasks = tasks.filter { val c = Calendar.getInstance().apply { timeInMillis = it.time }; c.get(Calendar.YEAR) == today.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) }
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("امروز", color = androidx.compose.ui.graphics.Color.White, fontSize = 18.sp)
                        Text(todayTasks.count { !it.done }.toString() + " کار باقی‌مانده", color = androidx.compose.ui.graphics.Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("کارها و یادآوری‌ها", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (tasks.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("هنوز کاری ثبت نشده.\nبرای افزودن کار، دکمه + را بزنید.", fontSize = 17.sp, lineHeight = 28.sp)
                } else LazyColumn(contentPadding = PaddingValues(bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(tasks, key = { it.id }) { task ->
                        TaskCard(task,
                            onDone = { val changed = task.copy(done = !task.done); if (changed.done) ReminderScheduler.cancel(context, task) else ReminderScheduler.schedule(context, changed); persist(tasks.map { if (it.id == task.id) changed else it }) },
                            onEdit = { editing = task; showEditor = true },
                            onDelete = { ReminderScheduler.cancel(context, task); persist(tasks.filterNot { it.id == task.id }) })
                    }
                }
            }
        }
        if (showEditor) TaskEditor(editing, { showEditor = false }) { title, time, alarm ->
            val old = editing
            val item = TaskItem(old?.id ?: System.currentTimeMillis(), title, time, alarm, false)
            if (old != null) ReminderScheduler.cancel(context, old)
            persist(if (old == null) tasks + item else tasks.map { if (it.id == old.id) item else it })
            ReminderScheduler.schedule(context, item)
            showEditor = false
        }
    }
}

@Composable
fun TaskCard(task: TaskItem, onDone: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (task.done) androidx.compose.ui.graphics.Color(0xFFEAF0EB) else MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.Default.Check, contentDescription = "انجام شد", tint = if (task.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
            Column(Modifier.weight(1f)) {
                Text(task.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(formatDate(task.time) + if (task.hasAlarm && !task.done) "  •  زنگ یادآوری" else "", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "ویرایش") }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "حذف") }
        }
    }
}

@Composable
fun TaskEditor(initial: TaskItem?, onDismiss: () -> Unit, onSave: (String, Long, Boolean) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var time by remember { mutableLongStateOf(initial?.time ?: System.currentTimeMillis() + 3600000L) }
    var alarm by remember { mutableStateOf(initial?.hasAlarm ?: true) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "افزودن کار" else "ویرایش کار", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("عنوان کار") }, singleLine = true)
            OutlinedButton(onClick = {
                val c = Calendar.getInstance().apply { timeInMillis = time }
                DatePickerDialog(context, { _, y, m, d ->
                    val next = Calendar.getInstance().apply { timeInMillis = time; set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d) }
                    time = next.timeInMillis
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }, modifier = Modifier.fillMaxWidth()) { Text("📅  " + formatDateOnly(time)) }
            OutlinedButton(onClick = {
                val c = Calendar.getInstance().apply { timeInMillis = time }
                TimePickerDialog(context, { _, h, m ->
                    val next = Calendar.getInstance().apply { timeInMillis = time; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0) }
                    time = next.timeInMillis
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }, modifier = Modifier.fillMaxWidth()) { Text("🕒  " + SimpleDateFormat("HH:mm", Locale("fa")).format(Date(time))) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = alarm, onCheckedChange = { alarm = it })
                Text("زنگ یادآوری فعال باشد", fontSize = 15.sp)
            }
            Text("برای زنگ دقیق، مجوز اعلان و هشدارها را فعال کنید.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { onSave(title.trim(), time, alarm) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } })
}

private fun formatDate(time: Long) = SimpleDateFormat("EEEE d MMMM، HH:mm", Locale("fa")).format(Date(time))
private fun formatDateOnly(time: Long) = SimpleDateFormat("yyyy/MM/dd", Locale("fa")).format(Date(time))
