package com.example.schedule

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                // Пробуем обновить данные; без интернета просто берём сохранённые
                try {
                    val repo = Repository(context)
                    repo.saveCache(repo.download())
                } catch (e: Exception) {
                    // офлайн - не страшно
                }
                render(context, manager, ids)
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
            val all = Repository(context).loadCache()?.lessons ?: emptyList()
            val cls = prefs.getString("class", null)
                ?: all.map { it.cls }.distinct().sortedWith(classOrder).firstOrNull()
            val day = todayDay()
            val list = all.filter { it.cls == cls && it.day == day }.sortedBy { it.number }

            val body = if (list.isEmpty()) {
                "Нет данных или уроков нет"
            } else {
                list.joinToString("\n") { l ->
                    val num = if (l.number > 0) "${l.number}. " else ""
                    val room = if (l.room.isNotBlank()) "  (${l.room})" else ""
                    num + subjectEmoji(l.subject) + " " + l.subject + room
                }
            }
            val title = (cls ?: "—") + " · " + DAY_FULL[day - 1]

            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val click = PendingIntent.getActivity(
                context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget)
                views.setTextViewText(R.id.title, title)
                views.setTextViewText(R.id.body, body)
                views.setOnClickPendingIntent(R.id.root, click)
                manager.updateAppWidget(id, views)
            }
        }
    }
}
