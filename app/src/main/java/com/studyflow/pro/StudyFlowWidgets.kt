package com.studyflow.pro

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun renderStudyFlowWidget(context: Context, manager: AppWidgetManager, ids: IntArray, kind: String) {
    val prefs = context.getSharedPreferences("studyflow", Context.MODE_PRIVATE)
    ids.forEach { id ->
        val views = RemoteViews(context.packageName, R.layout.widget_studyflow)
        val body = when (kind) {
            "tasks" -> {
                val raw = prefs.getString("tasks", "[]") ?: "[]"
                try {
                    val arr = JSONArray(raw)
                    val today = SimpleDateFormat("EEEE", Locale("tr", "TR")).format(Date())
                    val todays = (0 until arr.length()).map { arr.getJSONObject(it) }
                        .filter { it.optString("day").equals(today, ignoreCase = true) || it.optString("day").isBlank() }
                    val lines = todays.take(3).map { item ->
                        (if (item.optBoolean("done")) "✓ " else "○ ") + item.optString("title")
                    }
                    if (todays.isEmpty()) "$today için görev yok. Haftalık planını kontrol et."
                    else lines.joinToString("\\n") + "\\n\\n" + todays.count { it.optBoolean("done") } + "/" + todays.size + " tamamlandı"
                } catch (_: Exception) { "Görevlerin yüklenemedi. Uygulamayı aç." }
            }
            "countdown" -> {
                val date = prefs.getLong("exam_date_millis", 0L)
                if (date <= 0L) "YKS tarihini uygulama içinden ayarladığında kalan gün burada görünecek."
                else {
                    val days = ((date - System.currentTimeMillis()) / 86400000L).coerceAtLeast(0)
                    "YKS'ye\n$days gün kaldı"
                }
            }
            "focus" -> {
                val end = prefs.getLong("focus_end_at", 0L)
                if (end > System.currentTimeMillis()) {
                    val sec = (end - System.currentTimeMillis()) / 1000
                    "Odak seansı sürüyor\n%02d:%02d kaldı".format(sec / 60, sec % 60)
                } else "Yeni bir odak seansı başlatmak için dokun."
            }
            else -> {
                val streak = prefs.getInt("streak_days", 0)
                val raw = prefs.getString("tasks", "[]") ?: "[]"
                val done = try { val a = JSONArray(raw); (0 until a.length()).count { a.getJSONObject(it).optBoolean("done") } } catch (_: Exception) { 0 }
                "🔥 $streak günlük seri\n$done görev tamamlandı\nDüzenli çalışmaya devam et!"
            }
        }
        views.setTextViewText(R.id.widget_title, when(kind) {
            "tasks" -> "BUGÜNÜN PROGRAMI"
            "countdown" -> "YKS GERİ SAYIM"
            "focus" -> "ODAKLANMA"
            else -> "SERİ & İSTATİSTİK"
        })
        views.setTextViewText(R.id.widget_body, body)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra("widget_page", when(kind) {
                "tasks" -> "Plan"; "focus" -> "Odak"; else -> "Ana Sayfa"
            })
            .putExtra("widget_start_focus", kind == "focus")
        val pending = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.widget_action, pending)
        views.setOnClickPendingIntent(R.id.widget_body, pending)
        manager.updateAppWidget(id, views)
    }
}

class TasksWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = renderStudyFlowWidget(c,m,ids,"tasks")
}
class CountdownWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = renderStudyFlowWidget(c,m,ids,"countdown")
}
class FocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = renderStudyFlowWidget(c,m,ids,"focus")
}
class StreakWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = renderStudyFlowWidget(c,m,ids,"streak")
}

fun refreshStudyFlowWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    listOf(
        TasksWidgetProvider::class.java to "tasks",
        CountdownWidgetProvider::class.java to "countdown",
        FocusWidgetProvider::class.java to "focus",
        StreakWidgetProvider::class.java to "streak"
    ).forEach { (clazz, _) ->
        val ids = manager.getAppWidgetIds(android.content.ComponentName(context, clazz))
        if (ids.isNotEmpty()) {
            val intent = Intent(context, clazz).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            context.sendBroadcast(intent)
        }
    }
}