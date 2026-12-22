package com.studyflow.pro

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.media.AudioAttributes
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val Bg = Color(0xFF090711)
private val Panel = Color(0xFF171322)
private val Panel2 = Color(0xFF241B35)
private val Purple = Color(0xFFB69AFF)
private val White = Color(0xFFFAF8FF)
private val Muted = Color(0xFFAAA3BB)
private val Green = Color(0xFF79E0B5)
private val Pink = Color(0xFFFF9ABD)
private val Stroke = Color(0xFF342944)

data class StudyTask(val title: String, val done: Boolean = false)
data class DailyPlanTask(val day: String, val title: String, val done: Boolean = false)
private val planDays = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
private fun currentWeekKey(): String = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString()

data class Lesson(val day: String, val time: String, val subject: String, val endTime: String = "", val teacher: String = "", val room: String = "", val completed: Boolean = false, val priority: Boolean = false)
data class StudyFile(val name: String, val uri: String)
data class StudySession(val date: String, val minutes: Int)

private const val FOCUS_CHANNEL_ID = "studyflow_focus_alarm_v2"
private const val FOCUS_ALARM_REQUEST = 4104

class FocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, FOCUS_CHANNEL_ID)
        } else {
            Notification.Builder(context)
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                .setDefaults(Notification.DEFAULT_SOUND or Notification.DEFAULT_VIBRATE)
                .setPriority(Notification.PRIORITY_MAX)
                .setCategory(Notification.CATEGORY_ALARM)
        }.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Odak süren tamamlandı!")
            .setContentText("Harika iş çıkardın. Bir mola verebilirsin.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setAutoCancel(true)
            .build()
        manager.notify(FOCUS_ALARM_REQUEST, notification)
    }
}

private fun focusAlarmPendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context, FOCUS_ALARM_REQUEST, Intent(context, FocusAlarmReceiver::class.java),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

private fun scheduleFocusAlarm(context: Context, triggerAtMillis: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, focusAlarmPendingIntent(context))
}

private fun cancelFocusAlarm(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarmManager.cancel(focusAlarmPendingIntent(context))
}

private fun createFocusNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(FOCUS_CHANNEL_ID, "Odak sayacı alarmları", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Odak süresi bittiğinde sesli uyarı verir."
            enableVibration(true)
            val alarmAudioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmAudioAttributes)
        }
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createFocusNotificationChannel(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4105)
        }
        setContent { StudyFlowApp(this) }
    }
}

@Composable
private fun StudyFlowApp(context: Context) {
    val prefs = remember { context.getSharedPreferences("studyflow_v4", Context.MODE_PRIVATE) }
    var page by remember { mutableStateOf("Ana Sayfa") }
    var tasks by remember { mutableStateOf(readTasks(prefs)) }
    var lessons by remember { mutableStateOf(readLessons(prefs)) }
    var planHistory by remember { mutableStateOf(readPlanHistory(prefs)) }
    var selectedWeek by remember { mutableStateOf(currentWeekKey()) }
    val dailyPlan = planHistory[selectedWeek] ?: emptyList()
    var files by remember { mutableStateOf(readFiles(prefs)) }
    var sessions by remember { mutableStateOf(readSessions(prefs)) }
    var profileName by remember { mutableStateOf(prefs.getString("profile_name", "") ?: "") }
    var targetMinutes by remember { mutableIntStateOf(prefs.getInt("target_minutes", 120)) }
    var timerMinutes by remember { mutableStateOf(prefs.getInt("timer_minutes", 25).toString()) }
    var endAtMillis by remember { mutableLongStateOf(prefs.getLong("timer_end_at", 0L)) }
    var secondsLeft by remember { mutableIntStateOf(if (endAtMillis > System.currentTimeMillis()) ((endAtMillis - System.currentTimeMillis() + 999) / 1000).toInt() else prefs.getInt("timer_minutes", 25) * 60) }
    var running by remember { mutableStateOf(endAtMillis > System.currentTimeMillis()) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var showLessonDialog by remember { mutableStateOf(false) }
    var newTask by remember { mutableStateOf("") }
    var lessonSubject by remember { mutableStateOf("") }
    var lessonTime by remember { mutableStateOf("09:00") }
    var lessonEndTime by remember { mutableStateOf("09:40") }
    var lessonTeacher by remember { mutableStateOf("") }
    var lessonRoom by remember { mutableStateOf("") }
    var lessonPriority by remember { mutableStateOf(false) }
    var lessonDay by remember { mutableStateOf("Pazartesi") }
    var editingLessonIndex by remember { mutableStateOf<Int?>(null) }
    var selectedFile by remember { mutableStateOf<StudyFile?>(null) }

    fun persistTasks(value: List<StudyTask>) {
        tasks = value
        prefs.edit().putString("tasks", writeTasks(value)).apply()
    }
    fun persistPlanHistory(value: Map<String, List<DailyPlanTask>>) { planHistory = value; prefs.edit().putString("plan_history", writePlanHistory(value)).apply() }
    fun persistLessons(value: List<Lesson>) {
        lessons = value
        prefs.edit().putString("lessons", writeLessons(value)).apply()
    }
    fun persistFiles(value: List<StudyFile>) {
        files = value
        prefs.edit().putString("files", writeFiles(value)).apply()
    }
    fun persistSessions(value: List<StudySession>) {
        sessions = value
        prefs.edit().putString("sessions", writeSessions(value)).apply()
    }

    var importMessage by remember { mutableStateOf<String?>(null) }
    val excelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val imported = readExcelPlan(context, uri)
                if (imported.isEmpty()) importMessage = "Excel dosyasında görev bulunamadı."
                else {
                    val key = currentWeekKey()
                    val old = planHistory[key].orEmpty().associateBy { it.day to it.title }
                    val merged = imported.map { it.copy(done = old[it.day to it.title]?.done ?: false) }
                    persistPlanHistory(planHistory + (key to merged))
                    selectedWeek = key
                    importMessage = "${merged.size} görev bu haftaya aktarıldı."
                }
            } catch (_: Exception) { importMessage = "Excel okunamadı. .xlsx biçimini ve Pazartesi–Pazar başlıklarını kontrol et." }
        }
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val name = queryDisplayName(context, uri) ?: "PDF belgesi"
            if (files.none { it.uri == uri.toString() }) persistFiles(files + StudyFile(name, uri.toString()))
        }
    }

    LaunchedEffect(running, endAtMillis) {
        while (running) {
            val remaining = ((endAtMillis - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(0L).toInt()
            secondsLeft = remaining
            if (remaining == 0) {
                running = false
                prefs.edit().remove("timer_end_at").apply()
                val completedMinutes = prefs.getInt("timer_minutes", timerMinutes.toIntOrNull() ?: 25)
                persistSessions(sessions + StudySession(LocalDate.now().toString(), completedMinutes))
                break
            }
            delay(1000)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Purple, secondary = Pink, background = Bg, surface = Panel,
        onSurface = White, onBackground = White
    )) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF211632), Color(0xFF100D19), Bg)))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp).background(Brush.linearGradient(listOf(Color(0xFFD1B8FF), Color(0xFF7045C7))), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = Color(0xFF211532), fontSize = 26.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("studyflow", color = White, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, letterSpacing = (-0.6).sp)
                    Text("YOUR PERSONAL STUDY SPACE", color = Muted, fontSize = 8.sp, letterSpacing = 1.25.sp)
                }
                Column(
                    Modifier.background(Color(0xFF281D37), RoundedCornerShape(14.dp)).border(1.dp, Color(0xFF49345F), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("🔥 ${currentStreak(sessions)} gün", color = Pink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("çalışma serisi", color = Muted, fontSize = 9.sp)
                }
            }

            when (page) {
                "Ana Sayfa" -> HomeScreen(profileName, tasks, sessions, targetMinutes, Modifier.weight(1f)) { page = it }
                "Günlük Program" -> DailyProgramScreen(dailyPlan, selectedWeek, planHistory.keys.sortedDescending(), { selectedWeek = it }, { index, done -> val changed = dailyPlan.toMutableList(); changed[index] = changed[index].copy(done = done); persistPlanHistory(planHistory + (selectedWeek to changed)) }, { excelPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream")) }, Modifier.weight(1f))
                "Görevler" -> TasksScreen(tasks, { showTaskDialog = true }, { index, checked ->
                    val changed = tasks.toMutableList()
                    changed[index] = changed[index].copy(done = checked)
                    persistTasks(changed)
                }, { index -> persistTasks(tasks.filterIndexed { i, _ -> i != index }) }, Modifier.weight(1f))
                "Odak" -> FocusScreen(timerMinutes, { value -> timerMinutes = value.filter(Char::isDigit).take(3); secondsLeft = ((value.toIntOrNull() ?: 25).coerceIn(1, 180)) * 60 }, secondsLeft, running,
                    { if (!running) { val mins = (timerMinutes.toIntOrNull() ?: 25).coerceIn(1, 180); timerMinutes = mins.toString(); val duration = if (secondsLeft > 0) secondsLeft else mins * 60; endAtMillis = System.currentTimeMillis() + duration * 1000L; prefs.edit().putInt("timer_minutes", mins).putLong("timer_end_at", endAtMillis).apply(); scheduleFocusAlarm(context, endAtMillis); running = true } },
                    { if (running) { secondsLeft = ((endAtMillis - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(0L).toInt(); running = false; cancelFocusAlarm(context); prefs.edit().remove("timer_end_at").apply() } },
                    { running = false; cancelFocusAlarm(context); endAtMillis = 0L; secondsLeft = ((timerMinutes.toIntOrNull() ?: 25).coerceIn(1, 180)) * 60; prefs.edit().remove("timer_end_at").apply() }, Modifier.weight(1f))
                "Plan" -> ScheduleScreen(lessons, { lesson ->
                    val index = lessons.indexOf(lesson); editingLessonIndex = index
                    lessonSubject = lesson.subject; lessonTime = lesson.time
                    lessonEndTime = lesson.endTime.ifBlank { "09:40" }; lessonTeacher = lesson.teacher
                    lessonRoom = lesson.room; lessonPriority = lesson.priority; lessonDay = lesson.day; showLessonDialog = true
                }, { index, done ->
                    val changed = lessons.toMutableList(); changed[index] = changed[index].copy(completed = done); persistLessons(changed)
                }, { index, priority ->
                    val changed = lessons.toMutableList(); changed[index] = changed[index].copy(priority = priority); persistLessons(changed)
                }, {
                    editingLessonIndex = null; lessonSubject = ""; lessonTime = "09:00"; lessonEndTime = "09:40"
                    lessonTeacher = ""; lessonRoom = ""; lessonPriority = false; lessonDay = "Pazartesi"; showLessonDialog = true
                }, { index -> persistLessons(lessons.filterIndexed { i, _ -> i != index }) }, Modifier.weight(1f))
                "Kütüphane" -> LibraryScreen(files, { pdfPicker.launch(arrayOf("application/pdf")) }, { selectedFile = it }, { file -> persistFiles(files.filterNot { it.uri == file.uri }) }, Modifier.weight(1f))
                "İstatistik" -> StatsScreen(sessions, targetMinutes, { targetMinutes = it; prefs.edit().putInt("target_minutes", it).apply() }, Modifier.weight(1f))
                else -> ProfileScreen(profileName, { profileName = it }, { prefs.edit().putString("profile_name", profileName).apply() }, currentStreak(sessions), sessions.sumOf { it.minutes }, tasks.count { it.done }, Modifier.weight(1f))
            }

            NavigationBar(page) { page = it }
        }

        importMessage?.let { message ->
            AlertDialog(onDismissRequest = { importMessage = null }, title = { Text("Excel aktarımı") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = { importMessage = null }) { Text("Tamam") } })
        }

        if (showTaskDialog) {
            AlertDialog(
                onDismissRequest = { showTaskDialog = false },
                title = { Text("Yeni görev") },
                text = { OutlinedTextField(value = newTask, onValueChange = { newTask = it }, label = { Text("Görev adı") }, singleLine = true) },
                confirmButton = { TextButton(onClick = { if (newTask.isNotBlank()) persistTasks(tasks + StudyTask(newTask.trim())); newTask = ""; showTaskDialog = false }) { Text("Ekle") } },
                dismissButton = { TextButton(onClick = { showTaskDialog = false }) { Text("Vazgeç") } }
            )
        }
        if (showLessonDialog) {
            AlertDialog(
                onDismissRequest = { showLessonDialog = false },
                title = { Text(if (editingLessonIndex == null) "Programa ders ekle" else "Dersi düzenle") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = lessonSubject, onValueChange = { lessonSubject = it }, label = { Text("Ders / etkinlik") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = lessonTime, onValueChange = { lessonTime = it }, label = { Text("Başlangıç") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = lessonEndTime, onValueChange = { lessonEndTime = it }, label = { Text("Bitiş") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(value = lessonTeacher, onValueChange = { lessonTeacher = it }, label = { Text("Öğretmen (isteğe bağlı)") }, singleLine = true)
                        OutlinedTextField(value = lessonRoom, onValueChange = { lessonRoom = it }, label = { Text("Sınıf / konum (isteğe bağlı)") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = lessonPriority, onCheckedChange = { lessonPriority = it })
                            Text("Bu dersi öncelikli olarak işaretle", color = White, fontSize = 13.sp)
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar").forEach {
                                FilterChip(selected = lessonDay == it, onClick = { lessonDay = it }, label = { Text(it.take(3)) })
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = {
                    val validTime = Regex("(?:[01]\\d|2[0-3]):[0-5]\\d")
                    val start = lessonTime.padStart(5, '0'); val end = lessonEndTime.padStart(5, '0')
                    if (lessonSubject.isNotBlank() && validTime.matches(start) && validTime.matches(end) && end > start) {
                        val updated = lessons.toMutableList()
                        val old = editingLessonIndex?.let { updated.getOrNull(it) }
                        val item = Lesson(lessonDay, start, lessonSubject.trim(), end, lessonTeacher.trim(), lessonRoom.trim(), old?.completed ?: false, lessonPriority)
                        val index = editingLessonIndex
                        if (index == null) updated.add(item) else if (index in updated.indices) updated[index] = item
                        persistLessons(updated); showLessonDialog = false; editingLessonIndex = null
                    }
                }) { Text("Kaydet") } },
                dismissButton = { TextButton(onClick = { showLessonDialog = false }) { Text("İptal") } }
            )
        }
        selectedFile?.let { file ->
            AlertDialog(onDismissRequest = { selectedFile = null }, title = { Text(file.name) },
                text = { Text("PDF dosyası kütüphanene eklendi. Açmak için aşağıdaki düğmeye dokun.") },
                confirmButton = { TextButton(onClick = { openPdf(context, file); selectedFile = null }) { Text("PDF'yi aç") } },
                dismissButton = { TextButton(onClick = { selectedFile = null }) { Text("Kapat") } })
        }
    }
}

@Composable
private fun HomeScreen(name: String, tasks: List<StudyTask>, sessions: List<StudySession>, target: Int, modifier: Modifier, navigate: (String) -> Unit) {
    val today = LocalDate.now().toString()
    val todayMinutes = sessions.filter { it.date == today }.sumOf { it.minutes }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item {
            Text("İYİ ÇALIŞMALAR", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Text(if (name.isBlank()) "Bugün ne başaracaksın? ✨" else "Merhaba, $name ✨", color = White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
            Text("Hedeflerine ulaşmak için güzel bir gün.", color = Muted, fontSize = 13.sp)
        }
        item {
            CardBox {
                Text("BUGÜNÜN İLERLEMESİ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("${todayMinutes} dk", color = White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text("Günlük hedef: $target dakika", color = Muted, fontSize = 12.sp)
                LinearProgressIndicator(progress = (todayMinutes.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth().height(7.dp), color = Purple, trackColor = Panel2)
                Text("${tasks.count { it.done }} / ${tasks.size} görev tamamlandı", color = Muted, fontSize = 12.sp)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("🔥", "${currentStreak(sessions)} gün", "Günlük seri", Modifier.weight(1f))
                MetricCard("⏱", "${sessions.sumOf { it.minutes }} dk", "Toplam odak", Modifier.weight(1f))
            }
        }
        item { Text("Hızlı erişim", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        items(listOf("Odak", "Günlük Program", "Görevler", "Plan", "Kütüphane", "İstatistik")) { destination ->
            CardBox {
                Row(Modifier.fillMaxWidth().clickable { navigate(destination) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(when (destination) { "Odak" -> "◷"; "Görevler" -> "✓"; "Plan" -> "▦"; "Kütüphane" -> "▤"; else -> "▥" }, color = Purple, fontSize = 22.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(destination, color = White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("›", color = Muted, fontSize = 24.sp)
                }
            }
        }
    }
}

@Composable
private fun DailyProgramScreen(items: List<DailyPlanTask>, selectedWeek: String, weeks: List<String>, selectWeek: (String) -> Unit, toggle: (Int, Boolean) -> Unit, importExcel: () -> Unit, modifier: Modifier) {
    var selectedDay by remember { mutableStateOf(planDays[LocalDate.now().dayOfWeek.value - 1]) }
    var historyExpanded by remember { mutableStateOf(false) }
    val dayItems = items.withIndex().filter { it.value.day == selectedDay }
    val doneCount = dayItems.count { it.value.done }
    Column(modifier.padding(20.dp)) {
        ScreenHeading("YKS günlük programım", "Excel planını içe aktar, haftalık ilerlemeni takip et")
        CardBox {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HAFTALIK HEDEF", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("$doneCount / ${dayItems.size} tamamlandı", color = White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(if (items.isEmpty()) "0%" else "${items.count { it.done } * 100 / items.size}%", color = Green, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            LinearProgressIndicator(progress = if (dayItems.isEmpty()) 0f else doneCount.toFloat() / dayItems.size, modifier = Modifier.fillMaxWidth().height(7.dp), color = Green, trackColor = Panel2)
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = importExcel, modifier = Modifier.fillMaxWidth()) { Text("＋ Excel haftalık programı içe aktar") }
        Box {
            OutlinedButton(onClick = { historyExpanded = true }, modifier = Modifier.fillMaxWidth()) { Text("Hafta arşivi • $selectedWeek") }
            DropdownMenu(expanded = historyExpanded, onDismissRequest = { historyExpanded = false }) {
                weeks.forEach { week -> DropdownMenuItem(text = { Text(week) }, onClick = { selectWeek(week); historyExpanded = false }) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            planDays.forEach { day -> FilterChip(selected = selectedDay == day, onClick = { selectedDay = day }, label = { Text(day.take(3)) }) }
        }
        Text(selectedDay, color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (items.isEmpty()) EmptyState("Bu hafta için program yok", "Excel dosyanı seçerek günlük görevleri otomatik aktar.")
        else if (dayItems.isEmpty()) EmptyState("Bu gün için görev yok", "Excel dosyasında bu güne ait dolu hücre bulunmuyor.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(dayItems.size) { position ->
                val entry = dayItems[position]
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = entry.value.done, onCheckedChange = { toggle(entry.index, it) })
                        Text(entry.value.title, color = if (entry.value.done) Muted else White, modifier = Modifier.weight(1f), fontSize = 13.sp, textDecoration = if (entry.value.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksScreen(tasks: List<StudyTask>, add: () -> Unit, toggle: (Int, Boolean) -> Unit, delete: (Int) -> Unit, modifier: Modifier) {
    val orderedTasks = tasks.withIndex().sortedBy { it.value.done }
    val pendingCount = tasks.count { !it.done }
    Column(modifier.padding(20.dp)) {
        ScreenHeading("Görevler", "Önce önemli olanları bitir, ritmini koru")
        CardBox {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TAMAMLANMAYI BEKLEYEN", color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("${pendingCount} görev", color = White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("${tasks.size - pendingCount}/${tasks.size}", color = Green, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = add, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("+ Yeni görev ekle") }
        Spacer(Modifier.height(12.dp))
        if (tasks.isEmpty()) EmptyState("Henüz görev yok", "Yeni görev ekleyerek başlayabilirsin.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(orderedTasks.size) { position ->
                val index = orderedTasks[position].index
                val task = orderedTasks[position].value
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = task.done, onCheckedChange = { toggle(index, it) })
                        Text(task.title, modifier = Modifier.weight(1f), color = if (task.done) Muted else White, textDecoration = if (task.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                        TextButton(onClick = { delete(index) }) { Text("Sil", color = Pink) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusScreen(minutes: String, onMinutes: (String) -> Unit, seconds: Int, running: Boolean, start: () -> Unit, pause: () -> Unit, reset: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeading("Odak modu", "Süreni belirle, dikkatini topla")
        OutlinedTextField(value = minutes, onValueChange = onMinutes, label = { Text("Odak süresi (dakika)") }, singleLine = true, enabled = !running)
        Spacer(Modifier.height(28.dp))
        Box(Modifier.size(250.dp).background(Brush.radialGradient(listOf(Panel2, Panel)), CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("ODAKLANMA", color = Purple, fontSize = 11.sp, letterSpacing = 2.sp)
                Text("%02d:%02d".format(seconds / 60, seconds % 60), color = White, fontSize = 48.sp, fontWeight = FontWeight.Light)
                Text(if (running) "Seans devam ediyor" else "Hazır olduğunda başla", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(25.dp))
        Button(onClick = if (running) pause else start, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(if (running) "Duraklat" else "Başlat") }
        TextButton(onClick = reset) { Text("Sıfırla", color = Muted) }
        Text("1–180 dakika arasında özel süre seçebilirsin.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ScheduleScreen(lessons: List<Lesson>, edit: (Lesson) -> Unit, toggleDone: (Int, Boolean) -> Unit, togglePriority: (Int, Boolean) -> Unit, add: () -> Unit, delete: (Int) -> Unit, modifier: Modifier) {
    val days = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    var selectedDay by remember { mutableStateOf(days[LocalDate.now().dayOfWeek.value - 1]) }
    val dayLessons = lessons.filter { it.day == selectedDay }.sortedWith(compareBy<Lesson> { it.completed }.thenByDescending { it.priority }.thenBy { it.time })
    val completedCount = dayLessons.count { it.completed }
    val progress = if (dayLessons.isEmpty()) 0f else completedCount.toFloat() / dayLessons.size
    val conflicts = dayLessons.sortedBy { it.time }.zipWithNext().filter { (a, b) -> a.endTime.isNotBlank() && a.endTime > b.time }
    Column(modifier.padding(20.dp)) {
        ScreenHeading("Ders programım", "Haftanı planla, derslerini kolayca yönet")
        CardBox {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HAFTALIK DERS PLANI", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("${lessons.size} planlı ders", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Derslerini ekle, düzenle ve takip et.", color = Muted, fontSize = 11.sp)
                }
                Button(onClick = add, shape = RoundedCornerShape(13.dp)) { Text("+ Ders") }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEach { day -> FilterChip(selected = selectedDay == day, onClick = { selectedDay = day }, label = { Text(day.take(3)) }) }
        }
        Spacer(Modifier.height(10.dp))
        CardBox {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("$completedCount / ${dayLessons.size} tamamlandı", color = White, fontWeight = FontWeight.Bold)
                    Text("Günlük ilerleme", color = Muted, fontSize = 11.sp)
                }
                Text("${(progress * 100).toInt()}%", color = Green, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(9.dp))
            LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth().height(7.dp), color = Green, trackColor = Panel2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(selectedDay, color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("${dayLessons.size} ders", color = Muted, fontSize = 12.sp)
        }
        if (conflicts.isNotEmpty()) CardBox { Text("⚠ Saat çakışması var. Ders saatlerini kontrol et.", color = Pink, fontSize = 12.sp) }
        if (dayLessons.isEmpty()) CardBox {
            Text("Bugün için ders yok", color = White, fontWeight = FontWeight.Bold)
            Text("Bu güne ders ekleyerek haftalık programını oluştur.", color = Muted, fontSize = 12.sp)
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(dayLessons) { lesson ->
                val originalIndex = lessons.indexOf(lesson)
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = lesson.completed, onCheckedChange = { toggleDone(originalIndex, it) })
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(58.dp)) {
                            Text(lesson.time, color = Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(lesson.endTime, color = Muted, fontSize = 10.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(lesson.subject, color = if (lesson.completed) Muted else White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            val details = listOf(lesson.teacher, lesson.room).filter { it.isNotBlank() }.joinToString(" • ")
                            if (details.isNotBlank()) Text(details, color = Muted, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (lesson.priority && !lesson.completed) Text("★ ÖNCELİKLİ", color = Pink, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                if (lesson.completed) Text("✓ TAMAMLANDI", color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = lesson.priority, onClick = { togglePriority(originalIndex, !lesson.priority) }, label = { Text(if (lesson.priority) "★ Öncelik" else "☆ Öncelik") })
                        TextButton(onClick = { edit(lesson) }) { Text("Düzenle") }
                        TextButton(onClick = { delete(originalIndex) }) { Text("Sil", color = Pink) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(files: List<StudyFile>, add: () -> Unit, open: (StudyFile) -> Unit, delete: (StudyFile) -> Unit, modifier: Modifier) {
    Column(modifier.padding(20.dp)) {
        ScreenHeading("Kütüphanem", "PDF kaynaklarını tek yerde tut")
        Button(onClick = add, modifier = Modifier.fillMaxWidth()) { Text("+ PDF içe aktar") }
        Spacer(Modifier.height(12.dp))
        if (files.isEmpty()) EmptyState("Kütüphanen boş", "Cihazından PDF dosyası ekleyebilirsin.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(files) { file ->
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PDF", color = Pink, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(12.dp))
                        Text(file.name, color = White, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { open(file) }) { Text("Aç") }
                        TextButton(onClick = { delete(file) }) { Text("Sil", color = Pink) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsScreen(sessions: List<StudySession>, target: Int, setTarget: (Int) -> Unit, modifier: Modifier) {
    val today = LocalDate.now().toString()
    val todayMinutes = sessions.filter { it.date == today }.sumOf { it.minutes }
    val week = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
    Column(modifier.padding(20.dp)) {
        ScreenHeading("İstatistikler", "Gerçek odak seanslarından hesaplanır")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("⏱", "${sessions.sumOf { it.minutes }} dk", "Toplam çalışma", Modifier.weight(1f))
            MetricCard("✓", "${sessions.size}", "Tamamlanan seans", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        CardBox {
            Text("Son 7 gün", color = White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                week.forEach { day ->
                    val mins = sessions.filter { it.date == day.toString() }.sumOf { it.minutes }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(if (mins > 0) mins.toString() else "·", color = Muted, fontSize = 9.sp)
                        Box(Modifier.padding(vertical = 4.dp).width(17.dp).height((mins.coerceAtMost(240) / 4 + 4).dp).background(Purple, RoundedCornerShape(5.dp)))
                        Text(day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("tr")), color = Muted, fontSize = 9.sp)
                    }
                }
            }
        }
        CardBox {
            Text("Bugünkü hedef", color = White, fontWeight = FontWeight.Bold)
            Text("$todayMinutes / $target dakika", color = Purple, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = (todayMinutes.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth(), color = Green)
            var targetText by remember(target) { mutableStateOf(target.toString()) }
            OutlinedTextField(value = targetText, onValueChange = { targetText = it.filter(Char::isDigit).take(4) }, label = { Text("Günlük hedef (dk)") }, singleLine = true)
            TextButton(onClick = { setTarget((targetText.toIntOrNull() ?: target).coerceIn(1, 1440)) }) { Text("Hedefi kaydet") }
        }
        Text("Günlük seri: ${currentStreak(sessions)} gün", color = Pink, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProfileScreen(name: String, onName: (String) -> Unit, save: () -> Unit, streak: Int, totalMinutes: Int, completedTasks: Int, modifier: Modifier) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeading("Profilim", "Kişisel çalışma alanın")
        CardBox {
            Box(Modifier.size(70.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) { Text(if (name.isBlank()) "✦" else name.take(1).uppercase(), color = Purple, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            Text("Görünen adın", color = Muted, fontSize = 12.sp)
            OutlinedTextField(value = name, onValueChange = onName, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Adını yaz") }, singleLine = true)
            Button(onClick = save, modifier = Modifier.fillMaxWidth()) { Text("Profili kaydet") }
        }
        MetricCard("🔥", "$streak gün", "Günlük çalışma serisi", Modifier.fillMaxWidth())
        MetricCard("⏱", "$totalMinutes dk", "Toplam odak süresi", Modifier.fillMaxWidth())
        MetricCard("✓", "$completedTasks", "Tamamlanan görev", Modifier.fillMaxWidth())
        Text("Verilerin bu cihazda saklanır.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun NavigationBar(selected: String, onSelect: (String) -> Unit) {
    val destinations = listOf("Ana Sayfa", "Günlük Program", "Plan", "Görevler", "Odak", "Kütüphane", "İstatistik", "Profil")
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF100D18)).horizontalScroll(rememberScrollState()).padding(horizontal = 9.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        destinations.forEach { item ->
            val active = selected == item
            Column(
                Modifier.background(if (active) Panel2 else Color.Transparent, RoundedCornerShape(15.dp))
                    .then(if (active) Modifier.border(1.dp, Color(0xFF574171), RoundedCornerShape(15.dp)) else Modifier)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    when (item) { "Ana Sayfa" -> "⌂"; "Günlük Program" -> "☷"; "Plan" -> "▦"; "Görevler" -> "✓"; "Odak" -> "◷"; "Kütüphane" -> "▤"; "İstatistik" -> "▥"; else -> "◎" },
                    color = if (active) Purple else Muted, fontSize = 19.sp, fontWeight = FontWeight.SemiBold
                )
                Text(item, color = if (active) White else Muted, fontSize = 9.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ScreenHeading(title: String, subtitle: String) {
    Column(Modifier.padding(bottom = 18.dp, top = 4.dp)) {
        Text(title, color = White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
        Spacer(Modifier.height(3.dp))
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Stroke),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}

@Composable
private fun MetricCard(icon: String, value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Stroke)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(icon, fontSize = 19.sp)
            Text(value, color = White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text(label, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    CardBox {
        Text(title, color = White, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

private fun currentStreak(sessions: List<StudySession>): Int {
    val dates = sessions.map { it.date }.toSet()
    var cursor = LocalDate.now()
    if (cursor.toString() !in dates) cursor = cursor.minusDays(1)
    var count = 0
    while (cursor.toString() in dates) { count++; cursor = cursor.minusDays(1) }
    return count
}

private fun readExcelPlan(context: Context, uri: Uri): List<DailyPlanTask> {
    val entries = mutableMapOf<String, String>()
    java.util.zip.ZipInputStream(context.contentResolver.openInputStream(uri) ?: error("Dosya açılamadı")).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (entry.name == "xl/sharedStrings.xml" || entry.name == "xl/worksheets/sheet1.xml") entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            zip.closeEntry(); entry = zip.nextEntry
        }
    }
    val sheet = entries["xl/worksheets/sheet1.xml"] ?: error("Sayfa bulunamadı")
    val shared = Regex("<si(?:\\s[^>]*)?>(.*?)</si>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(entries["xl/sharedStrings.xml"].orEmpty()).map { si ->
        Regex("<t(?:\\s[^>]*)?>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(si.groupValues[1]).joinToString("") { xmlDecode(it.groupValues[1]) }
    }.toList()
    fun col(ref: String): Int { var n=0; ref.takeWhile { it.isLetter() }.uppercase().forEach { n=n*26+(it-'A'+1) }; return n-1 }
    val rows = Regex("<row(?:\\s[^>]*)?>(.*?)</row>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(sheet).map { rm ->
        val map=mutableMapOf<Int,String>()
        Regex("<c\\b([^>]*)>(.*?)</c>|<c\\b([^>]*)/>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(rm.groupValues[1]).forEach { cell ->
            val attrs=cell.groupValues[1].ifBlank { cell.groupValues[3] }; val body=cell.groupValues[2]
            val ref=Regex("""r="([A-Z]+)\d+"""").find(attrs)?.groupValues?.get(1) ?: return@forEach
            val type=Regex("""t="([^"]+)"""").find(attrs)?.groupValues?.get(1).orEmpty()
            val raw=Regex("<v(?:\\s[^>]*)?>(.*?)</v>", setOf(RegexOption.DOT_MATCHES_ALL)).find(body)?.groupValues?.get(1)
                ?: Regex("<t(?:\\s[^>]*)?>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL)).find(body)?.groupValues?.get(1).orEmpty()
            map[col(ref)]=if(type=="s") shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else xmlDecode(raw)
        }; map
    }.toList()
    if(rows.isEmpty()) error("Boş çalışma sayfası")
    val dayCols=rows.first().mapNotNull { (index,header) -> planDays.firstOrNull { it.equals(header.trim(), ignoreCase=true) }?.let { index to it } }.toMap()
    if(dayCols.isEmpty()) error("Gün başlıkları bulunamadı")
    return rows.drop(1).flatMap { row -> dayCols.mapNotNull { (index,day) -> row[index]?.trim()?.takeIf { it.isNotEmpty() }?.let { DailyPlanTask(day,it) } } }
}
private fun xmlDecode(value: String) = value.replace("&amp;","&").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&apos;","'")

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) { null }
}

private fun openPdf(context: Context, file: StudyFile) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(file.uri), "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: Exception) { }
}

private fun writeTasks(items: List<StudyTask>) = JSONArray().apply { items.forEach { put(JSONObject().put("title", it.title).put("done", it.done)) } }.toString()
private fun readTasks(prefs: android.content.SharedPreferences): List<StudyTask> = readArray(prefs, "tasks") { StudyTask(it.getString("title") ?: "", it.optBoolean("done")) }
private fun writePlanHistory(history: Map<String, List<DailyPlanTask>>) = JSONObject().apply {
    history.forEach { (week, items) -> put(week, JSONArray().apply { items.forEach { put(JSONObject().put("day", it.day).put("title", it.title).put("done", it.done)) } }) }
}.toString()
private fun readPlanHistory(prefs: android.content.SharedPreferences): Map<String, List<DailyPlanTask>> {
    val raw = prefs.getString("plan_history", null) ?: return emptyMap()
    return try {
        val root = JSONObject(raw)
        root.keys().asSequence().associateWith { week ->
            val arr = root.getJSONArray(week)
            (0 until arr.length()).map { i -> val item = arr.getJSONObject(i); DailyPlanTask(item.optString("day", "Pazartesi"), item.optString("title", ""), item.optBoolean("done", false)) }
        }
    } catch (_: Exception) { emptyMap() }
}
private fun writeLessons(items: List<Lesson>) = JSONArray().apply { items.forEach { put(JSONObject().put("day", it.day).put("time", it.time).put("subject", it.subject).put("endTime", it.endTime).put("teacher", it.teacher).put("room", it.room).put("completed", it.completed).put("priority", it.priority)) } }.toString()
private fun readLessons(prefs: android.content.SharedPreferences): List<Lesson> = readArray(prefs, "lessons") { Lesson(it.getString("day") ?: "Pazartesi", it.getString("time") ?: "09:00", it.getString("subject") ?: "", it.optString("endTime", ""), it.optString("teacher", ""), it.optString("room", ""), it.optBoolean("completed", false), it.optBoolean("priority", false)) }
private fun writeFiles(items: List<StudyFile>) = JSONArray().apply { items.forEach { put(JSONObject().put("name", it.name).put("uri", it.uri)) } }.toString()
private fun readFiles(prefs: android.content.SharedPreferences): List<StudyFile> = readArray(prefs, "files") { StudyFile(it.getString("name") ?: "PDF", it.getString("uri") ?: "") }
private fun writeSessions(items: List<StudySession>) = JSONArray().apply { items.forEach { put(JSONObject().put("date", it.date).put("minutes", it.minutes)) } }.toString()
private fun readSessions(prefs: android.content.SharedPreferences): List<StudySession> = readArray(prefs, "sessions") { StudySession(it.getString("date") ?: "", it.optInt("minutes")) }

private inline fun <T> readArray(prefs: android.content.SharedPreferences, key: String, map: (JSONObject) -> T): List<T> {
    val raw = prefs.getString(key, null) ?: return emptyList()
    return try { val array = JSONArray(raw); (0 until array.length()).map { map(array.getJSONObject(it)) } } catch (_: Exception) { emptyList() }
}
