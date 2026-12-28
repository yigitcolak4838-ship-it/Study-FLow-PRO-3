package com.studyflow.pro

import android.os.Bundle
import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

private val Bg = Color(0xFF08111F)
private val Panel = Color(0xFF142238)
private val Blue = Color(0xFF69B7FF)
private val White = Color(0xFFF4F8FF)
private val Muted = Color(0xFF9FB3C8)
private val Green = Color(0xFF72E0B8)

data class Task(val title: String, val done: Boolean = false, val day: String = "")
data class StudyTopic(val subject: String, val title: String, val status: String = "Başlanmadı")
data class MockExam(val name: String, val date: String, val tyt: Float, val ayt: Float)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9001)
        }
        setContent { StudyFlow(this) }
    }
}

@Composable
fun StudyFlow(context: Context) {
    val prefs = remember {
        context.getSharedPreferences("studyflow", Context.MODE_PRIVATE)
    }

    var page by remember { mutableStateOf((context as? MainActivity)?.intent?.getStringExtra("widget_page") ?: "Ana Sayfa") }
    var tasks by remember { mutableStateOf(loadTasks(prefs)) }
    var profileName by remember { mutableStateOf(prefs.getString("profile_name", "Öğrenci") ?: "Öğrenci") }
    var importMessage by remember { mutableStateOf("") }
    val excelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val imported = parseWeeklyExcel(context, uri)
            if (imported.isNotEmpty()) {
                tasks = imported
                prefs.edit().putString("tasks", saveTasks(tasks)).putString("weekly_import_name", "Excel programı").apply()
                importMessage = "${imported.size} görev içe aktarıldı."
                refreshStudyFlowWidgets(context)
            } else {
                importMessage = "Dosyada okunabilir görev bulunamadı. .xlsx dosyasını kontrol et."
            }
        }
    }
    var topics by remember {
        mutableStateOf(loadTopics(prefs).let { existing ->
            if (!prefs.getBoolean("tyt_catalog_seeded", false)) {
                (existing + TopicCatalog.defaultTopics()).distinctBy { "${it.subject}|${it.title}" }.also { seeded ->
                    prefs.edit().putString("study_topics", saveTopics(seeded)).putBoolean("tyt_catalog_seeded", true).apply()
                }
            } else existing
        })
    }
    var exams by remember { mutableStateOf(loadMockExams(prefs)) }
    var showAddExam by remember { mutableStateOf(false) }
    var examName by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf(java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale("tr")).format(java.util.Date())) }
    var examTyt by remember { mutableStateOf("") }
    var examAyt by remember { mutableStateOf("") }
    var showAddTopic by remember { mutableStateOf(false) }
    var newTopicSubject by remember { mutableStateOf("") }
    var newTopicTitle by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var newTask by remember { mutableStateOf("") }
    val launchIntent = (context as? MainActivity)?.intent
    val startFocusFromWidget = launchIntent?.getBooleanExtra("widget_start_focus", false) == true
    var durationInput by remember { mutableStateOf(prefs.getInt("focus_duration_minutes", 25).toString()) }
    var seconds by remember { mutableIntStateOf(if (startFocusFromWidget) ((prefs.getLong("focus_end_at", 0L) - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0).takeIf { it > 0 } ?: prefs.getInt("focus_duration_minutes", 25) * 60 else prefs.getInt("focus_duration_minutes", 25) * 60) }
    var running by remember { mutableStateOf(startFocusFromWidget) }
    var mode by remember { mutableStateOf("Odaklanma") }
    val alarmTone = remember { ToneGenerator(AudioManager.STREAM_ALARM, 100) }
    DisposableEffect(Unit) { onDispose { alarmTone.release() } }

    LaunchedEffect(running) {
        if (running && prefs.getLong("focus_end_at", 0L) <= System.currentTimeMillis()) {
            val endAt = System.currentTimeMillis() + seconds * 1000L
            val edit = prefs.edit().putLong("focus_end_at", endAt)
            if (mode == "Odaklanma" && prefs.getLong("focus_started_at", 0L) <= 0L) edit.putLong("focus_started_at", System.currentTimeMillis())
            edit.apply()
            scheduleFocusAlarm(context, endAt)
        }
        while (running && seconds > 0) {
            delay(1000)
            seconds--
            if (seconds % 60 == 0) refreshStudyFlowWidgets(context)
        }
        if (seconds == 0) {
            running = false
            recordFocusTime(prefs)
            prefs.edit().remove("focus_end_at").apply()
            alarmTone.startTone(ToneGenerator.TONE_PROP_ACK, 3500)
            refreshStudyFlowWidgets(context)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            background = Bg,
            surface = Panel,
            onSurface = White
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF101E32), Bg)
                    )
                )
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_studyflow),
                    contentDescription = "StudyFlow PRO",
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text("STUDYFLOW", color = White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 1.1.sp)
                    Text("KİŞİSEL ÇALIŞMA ALANIN", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
                }
                Row(
                    Modifier.background(Color(0xFF1B2B43), RoundedCornerShape(30.dp)).padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔥", fontSize = 15.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("${prefs.getInt("streak_days", 0)} gün", color = Color(0xFFA8D8FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            when (page) {
                "Ana Sayfa" -> {
                    Home(tasks, prefs.getInt("streak_days", 0), profileName, Modifier.weight(1f)) {
                        page = it
                    }
                }

                "Görevler" -> {
                    Column(
                        Modifier.weight(1f).padding(18.dp)
                    ) {
                        Heading("Görevler", "Planla ve başarıya ulaş")

                        Button(
                            onClick = { showAdd = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("+ Yeni görev")
                        }

                        Spacer(Modifier.height(12.dp))

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            itemsIndexed(tasks.withIndex().sortedBy { it.value.done }) { _, indexedTask ->
                                val index = indexedTask.index
                                val task = indexedTask.value
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Panel,
                                            RoundedCornerShape(15.dp)
                                        )
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = task.done,
                                        onCheckedChange = {
                                            val wasDone = tasks[index].done
                                            tasks = tasks.toMutableList().also {
                                                it[index] = task.copy(done = !wasDone)
                                            }
                                            prefs.edit()
                                                .putString("tasks", saveTasks(tasks))
                                                .apply()
                                            if (!wasDone) recordStudyDay(prefs)
                                            refreshStudyFlowWidgets(context)
                                        }
                                    )

                                    Text(
                                        task.title,
                                        Modifier.weight(1f),
                                        color = if (task.done) Muted else White
                                    )


                                }
                            }
                        }
                    }
                }

                "Odak" -> {
                    Column(
                        Modifier.weight(1f).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Heading("Odak modu", "Dikkatini çalışmalarına ver")

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Odaklanma", "Mola").forEach {
                                FilterChip(
                                    selected = mode == it,
                                    onClick = {
                                        if (running && mode == "Odaklanma") recordFocusTime(prefs)
                                        running = false
                                        prefs.edit().remove("focus_end_at").apply()
                                        cancelFocusAlarm(context)
                                        mode = it
                                        seconds = if (it == "Mola") 300 else prefs.getInt("focus_duration_minutes", 25) * 60
                                    },
                                    label = { Text(it) }
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        if (mode == "Odaklanma") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = durationInput,
                                    onValueChange = { durationInput = it.filter(Char::isDigit).take(3) },
                                    label = { Text("Süre (dakika)") },
                                    singleLine = true,
                                    enabled = !running,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    enabled = !running && (durationInput.toIntOrNull() ?: 0) in 1..180,
                                    onClick = {
                                        val minutes = durationInput.toInt()
                                        prefs.edit().putInt("focus_duration_minutes", minutes).apply()
                                        seconds = minutes * 60
                                    }
                                ) { Text("Uygula") }
                            }
                            Text("1–180 dakika arasında seçim yapabilirsin.", color = Muted, fontSize = 11.sp)
                        }

                        Spacer(Modifier.height(24.dp))

                        Box(
                            Modifier
                                .size(240.dp)
                                .background(Panel, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(mode.uppercase(), color = Blue)
                                Text(
                                    "%02d:%02d".format(seconds / 60, seconds % 60),
                                    color = White,
                                    fontSize = 48.sp
                                )
                                Text(
                                    if (running) "Seans devam ediyor"
                                    else "Başlamaya hazır",
                                    color = Muted
                                )
                            }
                        }

                        Spacer(Modifier.height(30.dp))

                        Button(
                            onClick = {
                                if (running) {
                                    if (mode == "Odaklanma") recordFocusTime(prefs)
                                    running = false
                                    prefs.edit().remove("focus_end_at").apply()
                                    cancelFocusAlarm(context)
                                } else {
                                    running = true
                                    val now = System.currentTimeMillis()
                                    val endAt = now + seconds * 1000L
                                    val edit = prefs.edit().putLong("focus_end_at", endAt)
                                    if (mode == "Odaklanma") edit.putLong("focus_started_at", now)
                                    edit.apply()
                                    scheduleFocusAlarm(context, endAt)
                                }
                                refreshStudyFlowWidgets(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (running) "Duraklat" else "Başlat")
                        }

                        TextButton(onClick = {
                            if (running && mode == "Odaklanma") recordFocusTime(prefs)
                            running = false
                            prefs.edit().remove("focus_end_at").apply()
                            cancelFocusAlarm(context)
                            seconds = if (mode == "Mola") 300 else prefs.getInt("focus_duration_minutes", 25) * 60
                        }) {
                            Text("Sıfırla", color = Muted)
                        }
                    }
                }

                "Plan" -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Heading("Ders programı", "Haftalık Excel planını içe aktar ve takip et")
                        Button(onClick = { excelPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) }, modifier = Modifier.fillMaxWidth()) { Text("Excel programı yükle (.xlsx)") }
                        Text(importMessage.ifBlank { "Yeni haftanın Excel dosyasını seç. İçe aktarma mevcut haftalık görev listesinin yerini alır." }, color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Programa görev ekle") }
                        Spacer(Modifier.height(10.dp))
                        if (tasks.isEmpty()) {
                            CardBox { Text("Henüz haftalık görev yok. Excel dosyanı yükleyerek başlayabilirsin.", color = Muted) }
                        } else {
                            val dayOrder = listOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar", "Diğer")
                            val grouped = tasks.withIndex().groupBy { (_, task) ->
                                task.day.ifBlank { "Diğer" }
                            }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                dayOrder.filter { grouped.containsKey(it) }.forEach { day ->
                                    item(key = "day-$day") {
                                        Column(
                                            Modifier.fillMaxWidth().background(Color(0xFF172941), RoundedCornerShape(18.dp)).padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(day.uppercase(java.util.Locale("tr")), color = Blue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                                                Spacer(Modifier.weight(1f))
                                                Text("${grouped[day]?.count { it.value.done } ?: 0}/${grouped[day]?.size ?: 0}", color = Muted, fontSize = 11.sp)
                                            }
                                            grouped[day].orEmpty().sortedBy { it.value.done }.forEach { indexed ->
                                                val index = indexed.index
                                                val task = indexed.value
                                                Row(
                                                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(checked = task.done, onCheckedChange = { checked ->
                                                        tasks = tasks.toMutableList().also { it[index] = task.copy(done = checked) }
                                                        prefs.edit().putString("tasks", saveTasks(tasks)).apply()
                                                        if (checked && !task.done) recordStudyDay(prefs)
                                                        refreshStudyFlowWidgets(context)
                                                    })
                                                    Text(task.title, color = if (task.done) Muted else White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }



                "Denemeler" -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Heading("Deneme takibi", "Netlerini tarihe göre karşılaştır")
                        Button(onClick = { showAddExam = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Deneme ekle") }
                        Spacer(Modifier.height(12.dp))
                        if (exams.isEmpty()) {
                            CardBox { Text("Henüz deneme eklenmedi. İlk denemeni eklediğinde TYT ve AYT netlerin tarihli grafikte görünecek.", color = Muted) }
                        } else {
                            val ordered = exams.sortedBy { examDateKey(it.date) }
                            CardBox {
                                Text("NET GELİŞİM GRAFİĞİ", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("● TYT", color = Blue, fontSize = 12.sp)
                                    Text("● AYT", color = Green, fontSize = 12.sp)
                                }
                                MockExamChart(ordered)
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ordered.forEach { exam -> Text(exam.date, color = Muted, fontSize = 10.sp) }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("DENEME GEÇMİŞİ", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(exams.sortedByDescending { examDateKey(it.date) }) { _, exam ->
                                    CardBox {
                                        Text(exam.name, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Text(exam.date, color = Muted, fontSize = 11.sp)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("TYT: %.2f net".format(exam.tyt), color = Blue)
                                            Text("AYT: %.2f net".format(exam.ayt), color = Green)
                                        }
                                        TextButton(onClick = {
                                            exams = exams.filterNot { it == exam }
                                            prefs.edit().putString("mock_exams", saveMockExams(exams)).apply()
                                        }) { Text("Sil", color = Muted) }
                                    }
                                }
                            }
                        }
                    }
                }

                "Konular" -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Heading("TYT konu takibi", "Maarif Modeli 9. ve 10. sınıf kazanımlarını takip et")
                        val completed = topics.count { it.status == "Tamamlandı" }
                        val progress = if (topics.isEmpty()) 0f else completed.toFloat() / topics.size
                        CardBox {
                            Text("GENEL İLERLEME", color = Blue, fontSize = 11.sp)
                            Text("$completed / ${topics.size} konu tamamlandı", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Blue)
                            Text("Tekrar bekleyen: ${topics.count { it.status == "Tekrar" }}", color = Muted, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { showAddTopic = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Yeni konu ekle") }
                        Spacer(Modifier.height(10.dp))
                        if (topics.isEmpty()) {
                            CardBox { Text("Henüz konu eklenmedi. Ders ve konu ekleyerek takibini başlatabilirsin.", color = Muted) }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                itemsIndexed(topics) { index, topic ->
                                    CardBox {
                                        Text(topic.subject.uppercase(), color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(topic.title, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.height(8.dp))
                                        Text("Durum: ${topic.status}", color = Muted, fontSize = 12.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            listOf("Başlanmadı", "Çalışılıyor", "Tekrar", "Tamamlandı").forEach { status ->
                                                FilterChip(selected = topic.status == status, onClick = {
                                                    topics = topics.toMutableList().also { it[index] = topic.copy(status = status) }
                                                    prefs.edit().putString("study_topics", saveTopics(topics)).apply()
                                                }, label = { Text(when(status) { "Başlanmadı" -> "Yeni"; "Çalışılıyor" -> "Çalış"; "Tekrar" -> "Tekrar"; else -> "Bitti" }, fontSize = 10.sp) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(Modifier.weight(1f).padding(20.dp)) {
                        Heading("Profilim", "Gelişimini takip et")
                        CardBox {
                            Text("Profil bilgileri", color = White, fontSize = 20.sp)
                            OutlinedTextField(value = profileName, onValueChange = { profileName = it }, label = { Text("Adın") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(onClick = {
                                profileName = profileName.trim().ifBlank { "Öğrenci" }
                                prefs.edit().putString("profile_name", profileName).apply()
                            }) { Text("Profili kaydet") }
                            Text("Çalışma istatistikleri", color = White, fontSize = 20.sp)
                            Text("🔥 ${prefs.getInt("streak_days", 0)} günlük seri", color = Blue)
                            Text("${tasks.count { it.done }} görev tamamlandı", color = Muted)
                            Text("${tasks.size} haftalık görev", color = Muted)
                            val totalFocusMinutes = prefs.getLong("total_focus_seconds", 0L) / 60L
                            Text("Toplam odak süresi: ${totalFocusMinutes / 60} sa ${totalFocusMinutes % 60} dk", color = Muted)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = {
                                val cal = java.util.Calendar.getInstance()
                                val current = prefs.getLong("exam_date_millis", 0L)
                                if (current > 0L) cal.timeInMillis = current
                                android.app.DatePickerDialog(context, { _, year, month, day ->
                                    val selected = java.util.Calendar.getInstance()
                                    selected.set(year, month, day, 23, 59, 0)
                                    prefs.edit().putLong("exam_date_millis", selected.timeInMillis).apply()
                                    refreshStudyFlowWidgets(context)
                                }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
                            }) { Text("YKS tarihini ayarla") }
                        }
                    }
                }
            }

            NavigationBar(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFF08111F),
                contentColor = White,
                tonalElevation = 10.dp
            ) {
                listOf(
                    "Ana Sayfa", "Plan", "Görevler",
                    "Odak", "Konular", "Denemeler", "Profil"
                ).forEach { destination ->
                    NavigationBarItem(
                        selected = page == destination,
                        onClick = { page = destination },
                        icon = {
                            Text(
                                when (destination) {
                                    "Ana Sayfa" -> "⌂"
                                    "Plan" -> "▦"
                                    "Görevler" -> "✓"
                                    "Odak" -> "◷"
                                    "Konular" -> "▤"
                                    "Denemeler" -> "▥"
                                    else -> "◎"
                                },
                                fontSize = 19.sp
                            )
                        },
                        label = { Text(destination, fontSize = 9.sp, maxLines = 1) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = White,
                            selectedTextColor = Color(0xFFB8E2FF),
                            indicatorColor = Color(0xFF244C70),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }



        if (showAddExam) {
            AlertDialog(
                onDismissRequest = { showAddExam = false },
                title = { Text("Deneme ekle") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("Deneme adı") }, singleLine = true)
                        OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("Tarih (gg.aa.yyyy)") }, singleLine = true)
                        OutlinedTextField(value = examTyt, onValueChange = { examTyt = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("TYT toplam net") }, singleLine = true)
                        OutlinedTextField(value = examAyt, onValueChange = { examAyt = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("AYT toplam net") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val tyt = examTyt.replace(',', '.').toFloatOrNull()
                        val ayt = examAyt.replace(',', '.').toFloatOrNull()
                        if (examName.isNotBlank() && examDate.matches(Regex("\\d{2}\\.\\d{2}\\.\\d{4}")) && tyt != null && ayt != null) {
                            exams = exams + MockExam(examName.trim(), examDate, tyt, ayt)
                            prefs.edit().putString("mock_exams", saveMockExams(exams)).apply()
                            examName = ""; examTyt = ""; examAyt = ""
                            showAddExam = false
                        }
                    }) { Text("Kaydet") }
                },
                dismissButton = { TextButton(onClick = { showAddExam = false }) { Text("Vazgeç") } }
            )
        }

        if (showAddTopic) {
            AlertDialog(
                onDismissRequest = { showAddTopic = false },
                title = { Text("Yeni konu ekle") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = newTopicSubject, onValueChange = { newTopicSubject = it }, label = { Text("Ders (ör. Matematik)") }, singleLine = true)
                        OutlinedTextField(value = newTopicTitle, onValueChange = { newTopicTitle = it }, label = { Text("Konu adı") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newTopicSubject.isNotBlank() && newTopicTitle.isNotBlank()) {
                            topics = topics + StudyTopic(newTopicSubject.trim(), newTopicTitle.trim())
                            prefs.edit().putString("study_topics", saveTopics(topics)).apply()
                        }
                        newTopicSubject = ""
                        newTopicTitle = ""
                        showAddTopic = false
                    }) { Text("Ekle") }
                },
                dismissButton = { TextButton(onClick = { showAddTopic = false }) { Text("Vazgeç") } }
            )
        }

        if (showAdd) {
            AlertDialog(
                onDismissRequest = { showAdd = false },
                title = { Text("Yeni görev") },
                text = {
                    OutlinedTextField(
                        value = newTask,
                        onValueChange = { newTask = it },
                        label = { Text("Görev adı") }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newTask.isNotBlank()) {
                            tasks = tasks + Task(newTask.trim())
                            prefs.edit()
                                .putString("tasks", saveTasks(tasks))
                                .apply()
                        }
                        newTask = ""
                        showAdd = false
                    }) {
                        Text("Ekle")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showAdd = false
                    }) {
                        Text("Vazgeç")
                    }
                }
            )
        }
    }
}


@Composable
fun MockExamChart(exams: List<MockExam>) {
    val maxValue = (exams.maxOfOrNull { maxOf(it.tyt, it.ayt) } ?: 10f).coerceAtLeast(10f) * 1.15f
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        val left = 12f; val right = size.width - 12f; val top = 12f; val bottom = size.height - 12f
        fun point(index: Int, value: Float): Offset {
            val x = if (exams.size == 1) (left + right) / 2f else left + (right-left) * index / (exams.size-1)
            return Offset(x, bottom - (value / maxValue) * (bottom-top))
        }
        for (grid in 0..4) {
            val y = top + (bottom-top) * grid / 4f
            drawLine(Color(0xFF344B63), Offset(left,y), Offset(right,y), 1f)
        }
        val tytPoints = exams.mapIndexed { i,e -> point(i,e.tyt) }
        val aytPoints = exams.mapIndexed { i,e -> point(i,e.ayt) }
        for (i in 0 until exams.size-1) {
            drawLine(Blue, tytPoints[i], tytPoints[i+1], 4f)
            drawLine(Green, aytPoints[i], aytPoints[i+1], 4f)
        }
        tytPoints.forEach { drawCircle(Blue, 5f, it) }
        aytPoints.forEach { drawCircle(Green, 5f, it) }
    }
}

fun examDateKey(value: String): String {
    return try {
        val p = value.split(".")
        "${p[2]}${p[1].padStart(2,'0')}${p[0].padStart(2,'0')}"
    } catch (_: Exception) { value }
}

fun saveMockExams(exams: List<MockExam>): String {
    val array = JSONArray()
    exams.forEach { array.put(JSONObject().put("name",it.name).put("date",it.date).put("tyt",it.tyt.toDouble()).put("ayt",it.ayt.toDouble())) }
    return array.toString()
}

fun loadMockExams(prefs: android.content.SharedPreferences): List<MockExam> {
    val raw = prefs.getString("mock_exams", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            MockExam(o.getString("name"),o.getString("date"),o.getDouble("tyt").toFloat(),o.getDouble("ayt").toFloat())
        }
    } catch (_: Exception) { emptyList() }
}

@Composable
fun Home(
    tasks: List<Task>,
    streak: Int,
    profileName: String,
    modifier: Modifier = Modifier,
    navigate: (String) -> Unit
) {
    val completed = tasks.count { it.done }
    val progress = if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("MERHABA, $profileName", color = Color(0xFF9DD4FF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Bugün senin günün. ✨", color = White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text("Hedeflerine küçük adımlarla yaklaş.", color = Muted, fontSize = 13.sp)
            }
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(
                    Modifier.background(Brush.linearGradient(listOf(Color(0xFF254D78), Color(0xFF192D46), Color(0xFF142238)))).padding(21.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("GÜNLÜK İLERLEME", color = Color(0xFFC5E7FF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Text("Ritmini koru.", color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.size(58.dp).background(Color(0x33FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                            Text("${(progress * 100).toInt()}%", color = White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(0xFF9DD4FF),
                        trackColor = Color(0xFF365A7A)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$completed / ${tasks.size} görev tamamlandı", color = Color(0xFFDCEBFA), fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("🔥 $streak günlük seri", color = Color(0xFFFFD58A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Tamamlanan" to "$completed", "Kalan" to "${(tasks.size - completed).coerceAtLeast(0)}", "Seri" to "$streak gün").forEach { stat ->
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stat.first, color = Muted, fontSize = 10.sp)
                            Text(stat.second, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Çalışma alanın", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("HIZLI ERİŞİM", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
            }
        }
        items(listOf("Plan", "Görevler", "Odak", "Konular", "Denemeler")) { destination ->
            val icon = when(destination) { "Plan" -> "▦"; "Görevler" -> "✓"; "Odak" -> "◷"; "Konular" -> "▤"; else -> "▥" }
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp))
                    .clickable { navigate(destination) }.padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).background(Color(0xFF1B304A), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text(icon, color = Color(0xFFA8D8FF), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(destination, color = White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(when(destination) { "Plan" -> "Haftalık programını düzenle"; "Görevler" -> "Yapılacaklarını tamamla"; "Odak" -> "Dikkatini tek noktaya topla"; "Konular" -> "Konu ilerlemeni takip et"; else -> "Deneme sonuçlarını karşılaştır" }, color = Muted, fontSize = 11.sp)
                }
                Text("›", color = Blue, fontSize = 26.sp)
            }
        }
    }
}

@Composable
fun Heading(title: String, subtitle: String) {
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(
            title,
            color = White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            Modifier.padding(18.dp),
            content = content
        )
    }
}

fun saveTasks(tasks: List<Task>): String {
    val array = JSONArray()
    tasks.forEach {
        array.put(
            JSONObject()
                .put("title", it.title)
                .put("done", it.done)
                .put("day", it.day)
        )
    }
    return array.toString()
}

fun loadTasks(prefs: android.content.SharedPreferences): List<Task> {
    val raw = prefs.getString("tasks", null)

    if (raw == null) {
        return listOf(
            Task("Bugünün hedefini belirle"),
            Task("Matematik tekrarı yap"),
            Task("20 dakika kitap oku")
        )
    }

    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map {
            val obj = array.getJSONObject(it)
            Task(
                obj.getString("title"),
                obj.getBoolean("done"),
                obj.optString("day", "")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}


private fun recordStudyDay(prefs: android.content.SharedPreferences) {
    val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date()).toInt()
    val previous = prefs.getInt("last_study_day", 0)
    if (previous == today) return
    val yesterday = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(System.currentTimeMillis() - 86400000L)).toInt()
    val streak = if (previous == yesterday) prefs.getInt("streak_days", 0) + 1 else 1
    prefs.edit().putInt("last_study_day", today).putInt("streak_days", streak).apply()
}

fun saveTopics(topics: List<StudyTopic>): String {
    val array = JSONArray()
    topics.forEach { topic ->
        array.put(JSONObject().put("subject", topic.subject).put("title", topic.title).put("status", topic.status))
    }
    return array.toString()
}

fun loadTopics(prefs: android.content.SharedPreferences): List<StudyTopic> {
    val raw = prefs.getString("study_topics", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            StudyTopic(obj.getString("subject"), obj.getString("title"), obj.optString("status", "Başlanmadı"))
        }
    } catch (_: Exception) { emptyList() }
}


private fun dayName(value: String): String = when (value.lowercase(java.util.Locale("tr")).trim().trimEnd(':')) {
    "pazartesi" -> "Pazartesi"
    "salı", "sali" -> "Salı"
    "çarşamba", "carsamba" -> "Çarşamba"
    "perşembe", "persembe" -> "Perşembe"
    "cuma" -> "Cuma"
    "cumartesi" -> "Cumartesi"
    "pazar" -> "Pazar"
    else -> value.trim()
}

fun parseWeeklyExcel(context: Context, uri: android.net.Uri): List<Task> {
    return try {
        val entries = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
                    entry = zip.nextEntry
                }
            }
        } ?: return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        fun document(path: String) = entries[path]?.let { factory.newDocumentBuilder().parse(it.inputStream()) }
        val shared = mutableListOf<String>()
        document("xl/sharedStrings.xml")?.getElementsByTagNameNS("*", "si")?.let { nodes ->
            for (i in 0 until nodes.length) {
                val si = nodes.item(i) as org.w3c.dom.Element
                val texts = si.getElementsByTagNameNS("*", "t")
                shared += (0 until texts.length).joinToString("") { texts.item(it).textContent }
            }
        }
        val sheet = document("xl/worksheets/sheet1.xml") ?: return emptyList()
        val rows = sheet.getElementsByTagNameNS("*", "row")
        val dayNames = setOf("pazartesi", "salı", "sali", "çarşamba", "carsamba", "perşembe", "persembe", "cuma", "cumartesi", "pazar")
        fun columnIndex(reference: String): Int {
            val letters = reference.takeWhile { it.isLetter() }.uppercase(java.util.Locale.US)
            return letters.fold(0) { acc, ch -> acc * 26 + (ch - 'A' + 1) } - 1
        }
        fun cellText(cell: org.w3c.dom.Element): String {
            val type = cell.getAttribute("t")
            return when (type) {
                "s" -> cell.getElementsByTagNameNS("*", "v").item(0)?.textContent?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                "inlineStr" -> cell.getElementsByTagNameNS("*", "t").let { ts -> (0 until ts.length).joinToString("") { ts.item(it).textContent } }
                else -> cell.getElementsByTagNameNS("*", "v").item(0)?.textContent.orEmpty()
            }.trim()
        }
        val dayByColumn = mutableMapOf<Int, String>()
        val result = mutableListOf<Task>()
        for (r in 0 until rows.length) {
            val cells = (rows.item(r) as org.w3c.dom.Element).getElementsByTagNameNS("*", "c")
            val rowValues = (0 until cells.length).mapNotNull { index ->
                val cell = cells.item(index) as org.w3c.dom.Element
                val value = cellText(cell)
                if (value.isBlank()) null else columnIndex(cell.getAttribute("r")) to value
            }
            if (rowValues.isEmpty()) continue
            if (dayByColumn.isEmpty()) {
                rowValues.forEach { (column, value) ->
                    val normalized = value.lowercase(java.util.Locale("tr")).trim().trimEnd(':')
                    if (normalized in dayNames) dayByColumn[column] = value.trim().trimEnd(':')
                }
                if (dayByColumn.isNotEmpty()) continue
            }
            rowValues.forEach { (column, value) ->
                val day = dayByColumn[column] ?: return@forEach
                val timeOnly = value.length in 4..5 && value.count { it == ':' || it == '.' } == 1
                if (value.lowercase(java.util.Locale("tr")).trim().trimEnd(':') !in dayNames && !timeOnly) {
                    result += Task(value, false, dayName(day))
                }
            }
        }
        result.distinctBy { "${it.day}|${it.title.lowercase(java.util.Locale("tr"))}" }
    } catch (_: Exception) {
        emptyList()
    }
}

private const val FOCUS_ALARM_REQUEST_CODE = 4401
private const val FOCUS_NOTIFICATION_CHANNEL = "studyflow_focus_alarm"

private fun scheduleFocusAlarm(context: Context, triggerAtMillis: Long) {
    val intent = Intent(context, FocusAlarmReceiver::class.java)
    val pending = PendingIntent.getBroadcast(context, FOCUS_ALARM_REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        // Alarm-clock alarms remain exact on modern Android and are exempt from
        // the ordinary exact-alarm special-access requirement.
        val showIntent = PendingIntent.getActivity(
            context, FOCUS_ALARM_REQUEST_CODE + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pending)
    } else {
        alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
    }
}

private fun cancelFocusAlarm(context: Context) {
    val intent = Intent(context, FocusAlarmReceiver::class.java)
    val pending = PendingIntent.getBroadcast(context, FOCUS_ALARM_REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
}

class FocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        recordFocusTime(context.getSharedPreferences("studyflow", Context.MODE_PRIVATE))
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val channel = NotificationChannel(FOCUS_NOTIFICATION_CHANNEL, "Odak süresi alarmları", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Odak seansı bittiğinde sesli uyarı verir"
                enableVibration(true)
                setSound(sound, attributes)
            }
            manager.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, FOCUS_NOTIFICATION_CHANNEL)
        } else {
            Notification.Builder(context).setPriority(Notification.PRIORITY_MAX).setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        }
        val notification = builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Odak süren tamamlandı!")
            .setContentText("Kısa bir mola verebilirsin.")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            manager.notify(FOCUS_ALARM_REQUEST_CODE, notification)
        }
    }
}

private fun recordFocusTime(prefs: android.content.SharedPreferences) {
    synchronized(prefs) {
        val startedAt = prefs.getLong("focus_started_at", 0L)
        if (startedAt <= 0L) return
        val scheduledEnd = prefs.getLong("focus_end_at", 0L)
        val stoppedAt = if (scheduledEnd > 0L) minOf(System.currentTimeMillis(), scheduledEnd) else System.currentTimeMillis()
        val elapsedSeconds = (stoppedAt - startedAt).coerceAtLeast(0L)
        val totalSeconds = prefs.getLong("total_focus_seconds", 0L)
        prefs.edit().putLong("total_focus_seconds", totalSeconds + elapsedSeconds).remove("focus_started_at").commit()
    }
}