package com.studyflow.pro

import android.os.Bundle
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val Bg = Color(0xFF0B0912)
private val Panel = Color(0xFF191423)
private val Purple = Color(0xFF9B72FF)
private val White = Color(0xFFF8F5FF)
private val Muted = Color(0xFFAAA2B9)
private val Green = Color(0xFF70D6AE)

data class Task(val title: String, val done: Boolean = false)
data class StudyTopic(val subject: String, val title: String, val status: String = "Başlanmadı")
data class ExamResult(val name: String, val type: String, val date: String, val turkish: Double, val social: Double, val math: Double, val science: Double) {
    val total: Double get() = turkish + social + math + science
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudyFlow(this) }
    }
}

@Composable
fun StudyFlow(context: Context) {
    val prefs = remember {
        context.getSharedPreferences("studyflow", Context.MODE_PRIVATE)
    }

    var page by remember { mutableStateOf((context as? MainActivity)?.intent?.getStringExtra("widget_page") ?: "Ana Sayfa") }
    var xp by remember { mutableIntStateOf(prefs.getInt("xp", 120)) }
    var tasks by remember { mutableStateOf(loadTasks(prefs)) }
    var topics by remember { mutableStateOf(loadTopics(prefs)) }
    var exams by remember { mutableStateOf(loadExams(prefs)) }
    var showAddExam by remember { mutableStateOf(false) }
    var examName by remember { mutableStateOf("") }
    var examType by remember { mutableStateOf("TYT") }
    var examTurkish by remember { mutableStateOf("") }
    var examSocial by remember { mutableStateOf("") }
    var examMath by remember { mutableStateOf("") }
    var examScience by remember { mutableStateOf("") }
    var showAddTopic by remember { mutableStateOf(false) }
    var newTopicSubject by remember { mutableStateOf("") }
    var newTopicTitle by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var newTask by remember { mutableStateOf("") }
    var durationInput by remember { mutableStateOf(prefs.getInt("focus_duration_minutes", 25).toString()) }
    var seconds by remember { mutableIntStateOf(prefs.getInt("focus_duration_minutes", 25) * 60) }
    var running by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf("Odaklanma") }
    val alarmTone = remember { ToneGenerator(AudioManager.STREAM_ALARM, 100) }
    DisposableEffect(Unit) { onDispose { alarmTone.release() } }

    LaunchedEffect(running) {
        while (running && seconds > 0) {
            delay(1000)
            seconds--
            if (seconds % 60 == 0) refreshStudyFlowWidgets(context)
        }
        if (seconds == 0) {
            running = false
            prefs.edit().remove("focus_end_at").apply()
            alarmTone.startTone(ToneGenerator.TONE_PROP_ACK, 3500)
            refreshStudyFlowWidgets(context)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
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
                        listOf(Color(0xFF211632), Bg)
                    )
                )
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(43.dp)
                        .background(Purple, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = White, fontSize = 25.sp,
                        fontWeight = FontWeight.Black)
                }

                Spacer(Modifier.width(12.dp))

                Column(Modifier.weight(1f)) {
                    Text("STUDYFLOW PRO", color = White,
                        fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("VERSION 3.0", color = Muted, fontSize = 10.sp)
                }

                Text("✦ $xp XP", color = Purple,
                    fontWeight = FontWeight.Bold)
            }

            when (page) {
                "Ana Sayfa" -> {
                    Home(tasks, xp, Modifier.weight(1f)) {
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
                            itemsIndexed(tasks) { index, task ->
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
                                            if (!wasDone) xp += 10

                                            prefs.edit()
                                                .putInt("xp", xp)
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

                                    if (task.done) {
                                        Text("+10 XP", color = Green,
                                            fontSize = 11.sp)
                                    }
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
                                        mode = it
                                        running = false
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
                                Text(mode.uppercase(), color = Purple)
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
                                    running = false
                                    prefs.edit().remove("focus_end_at").apply()
                                } else {
                                    running = true
                                    prefs.edit().putLong("focus_end_at", System.currentTimeMillis() + seconds * 1000L).apply()
                                }
                                refreshStudyFlowWidgets(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (running) "Duraklat" else "Başlat")
                        }

                        TextButton(onClick = {
                            running = false
                            seconds = if (mode == "Mola") 300 else prefs.getInt("focus_duration_minutes", 25) * 60
                        }) {
                            Text("Sıfırla", color = Muted)
                        }
                    }
                }

                "Plan" -> {
                    Column(Modifier.weight(1f).padding(20.dp)) {
                        Heading("Ders programı", "Haftanı düzenle")
                        CardBox {
                            Text("Haftalık planın", color = White,
                                fontSize = 18.sp)
                            Text("Ders programı alanı", color = Muted)
                        }
                    }
                }


                "Denemeler" -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Heading("Deneme analizi", "Sonuçlarını kaydet, gelişimini gör")
                        val average = if (exams.isEmpty()) 0.0 else exams.map { it.total }.average()
                        val best = exams.maxOfOrNull { it.total } ?: 0.0
                        val latest = exams.lastOrNull()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardBox(Modifier.weight(1f)) {
                                Text("DENEME", color = Purple, fontSize = 10.sp)
                                Text("${exams.size}", color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("Kayıt", color = Muted, fontSize = 11.sp)
                            }
                            CardBox(Modifier.weight(1f)) {
                                Text("ORTALAMA NET", color = Purple, fontSize = 10.sp)
                                Text("%.2f".format(java.util.Locale("tr", "TR"), average), color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text("Tüm denemeler", color = Muted, fontSize = 11.sp)
                            }
                            CardBox(Modifier.weight(1f)) {
                                Text("EN İYİ NET", color = Purple, fontSize = 10.sp)
                                Text("%.2f".format(java.util.Locale("tr", "TR"), best), color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text("Rekorun", color = Muted, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { showAddExam = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Deneme sonucu ekle") }
                        Spacer(Modifier.height(10.dp))
                        if (latest != null) {
                            CardBox {
                                Text("SON DENEME", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(latest.name, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text("${latest.type} • ${latest.date}", color = Muted, fontSize = 12.sp)
                                Text("%.2f net".format(java.util.Locale("tr", "TR"), latest.total), color = Green, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Deneme geçmişi", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        if (exams.isEmpty()) {
                            CardBox { Text("Henüz deneme kaydı yok. İlk sonucunu ekleyerek gelişimini takip etmeye başla.", color = Muted) }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(exams.reversed()) { reverseIndex, exam ->
                                    val index = exams.lastIndex - reverseIndex
                                    CardBox {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(exam.name, color = White, fontWeight = FontWeight.SemiBold)
                                                Text("${exam.type} • ${exam.date}", color = Muted, fontSize = 11.sp)
                                            }
                                            Text("%.2f net".format(java.util.Locale("tr", "TR"), exam.total), color = Green, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text("Türkçe ${exam.turkish}  •  Sosyal ${exam.social}  •  Matematik ${exam.math}  •  Fen ${exam.science}", color = Muted, fontSize = 11.sp)
                                        TextButton(onClick = {
                                            exams = exams.toMutableList().also { it.removeAt(index) }
                                            prefs.edit().putString("exam_results", saveExams(exams)).apply()
                                        }) { Text("Kaydı sil", color = Muted) }
                                    }
                                }
                            }
                        }
                    }
                }

                "Konular" -> {
                    Column(Modifier.weight(1f).padding(18.dp)) {
                        Heading("Konu takibi", "YKS hazırlığını adım adım takip et")
                        val completed = topics.count { it.status == "Tamamlandı" }
                        val progress = if (topics.isEmpty()) 0f else completed.toFloat() / topics.size
                        CardBox {
                            Text("GENEL İLERLEME", color = Purple, fontSize = 11.sp)
                            Text("$completed / ${topics.size} konu tamamlandı", color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Purple)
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
                                        Text(topic.subject.uppercase(), color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
                            Text("Çalışma istatistikleri", color = White, fontSize = 20.sp)
                            Text("🔥 ${prefs.getInt("streak_days", 0)} günlük seri", color = Purple)
                            Text("${tasks.count { it.done }} görev tamamlandı", color = Muted)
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

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF100D18))
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf(
                    "Ana Sayfa", "Plan", "Görevler",
                    "Odak", "Konular", "Denemeler", "Profil"
                ).forEach {
                    Column(
                        Modifier
                            .clickable { page = it }
                            .padding(horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            when (it) {
                                "Ana Sayfa" -> "⌂"
                                "Plan" -> "▦"
                                "Görevler" -> "✓"
                                "Odak" -> "◷"
                                "Konular" -> "▤"
                                "Denemeler" -> "▥"
                                else -> "◎"
                            },
                            color = if (page == it) Purple else Muted,
                            fontSize = 20.sp
                        )
                        Text(
                            it,
                            color = if (page == it) Purple else Muted,
                            fontSize = 9.sp
                        )
                    }
                }
            }
        }


        if (showAddExam) {
            AlertDialog(
                onDismissRequest = { showAddExam = false },
                title = { Text("Deneme sonucu ekle") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("TYT", "AYT").forEach { type ->
                                FilterChip(selected = examType == type, onClick = { examType = type }, label = { Text(type) })
                            }
                        }
                        OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("Deneme adı") }, singleLine = true)
                        Text("Netler", color = Purple, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = examTurkish, onValueChange = { examTurkish = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.') }, label = { Text(if (examType == "TYT") "Türkçe neti" else "Edebiyat / 1. alan neti") }, singleLine = true)
                        OutlinedTextField(value = examSocial, onValueChange = { examSocial = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.') }, label = { Text(if (examType == "TYT") "Sosyal neti" else "Sosyal bilimler neti") }, singleLine = true)
                        OutlinedTextField(value = examMath, onValueChange = { examMath = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.') }, label = { Text("Matematik neti") }, singleLine = true)
                        OutlinedTextField(value = examScience, onValueChange = { examScience = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.') }, label = { Text(if (examType == "TYT") "Fen neti" else "Fen bilimleri neti") }, singleLine = true)
                        Text("Tarih: ${java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale("tr", "TR")).format(java.util.Date())}", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val values = listOf(examTurkish, examSocial, examMath, examScience).map { it.toDoubleOrNull() ?: 0.0 }
                        if (examName.isNotBlank()) {
                            exams = exams + ExamResult(examName.trim(), examType,
                                java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale("tr", "TR")).format(java.util.Date()),
                                values[0], values[1], values[2], values[3])
                            prefs.edit().putString("exam_results", saveExams(exams)).apply()
                        }
                        examName = ""; examTurkish = ""; examSocial = ""; examMath = ""; examScience = ""
                        showAddExam = false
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
fun Home(
    tasks: List<Task>,
    xp: Int,
    modifier: Modifier = Modifier,
    navigate: (String) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Text(
                "Hoş geldin 👋",
                color = White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Bugün hedeflerine bir adım daha yaklaş.",
                color = Muted
            )
        }

        item {
            CardBox {
                Text("BUGÜNÜN HEDEFİ", color = Purple, fontSize = 11.sp)
                Text(
                    "Ritmini yakala.",
                    color = White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${tasks.count { it.done }} / ${tasks.size} görev tamamlandı",
                    color = Muted
                )
                LinearProgressIndicator(
                    progress = {
                        if (tasks.isEmpty()) 0f
                        else tasks.count { it.done }.toFloat() / tasks.size
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = Purple
                )
            }
        }

        item {
            Text(
                "Hızlı erişim",
                color = White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        items(listOf("Görevler", "Odak", "Plan", "Konular")) {
            CardBox {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { navigate(it) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        it,
                        color = White,
                        modifier = Modifier.weight(1f),
                        fontSize = 17.sp
                    )
                    Text("›", color = Purple, fontSize = 25.sp)
                }
            }
        }

        item {
            CardBox {
                Text("✦ $xp XP", color = Purple, fontSize = 20.sp)
                Text("Her gün biraz daha ileri!", color = Muted)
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
fun CardBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(19.dp)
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
                obj.getBoolean("done")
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

fun saveExams(exams: List<ExamResult>): String {
    val array = JSONArray()
    exams.forEach { exam ->
        array.put(JSONObject().put("name", exam.name).put("type", exam.type).put("date", exam.date)
            .put("turkish", exam.turkish).put("social", exam.social).put("math", exam.math).put("science", exam.science))
    }
    return array.toString()
}

fun loadExams(prefs: android.content.SharedPreferences): List<ExamResult> {
    val raw = prefs.getString("exam_results", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            ExamResult(obj.optString("name"), obj.optString("type", "TYT"), obj.optString("date"),
                obj.optDouble("turkish"), obj.optDouble("social"), obj.optDouble("math"), obj.optDouble("science"))
        }
    } catch (_: Exception) { emptyList() }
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
