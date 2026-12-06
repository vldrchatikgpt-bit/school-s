package com.example.schedule

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Config {
    /** Адрес, откуда берётся расписание. Если у сайта есть отдельный API (JSON) - впишите его сюда. */
    const val SITE_URL = "https://sch.nkenv.net/"
}

class Repository(ctx: Context) {

    data class Cache(val updated: Long, val lessons: List<Lesson>)

    private val file = File(ctx.filesDir, "schedule_cache.json")

    /** Сохранённое расписание (работает без интернета). */
    fun loadCache(): Cache? {
        return try {
            if (!file.exists()) return null
            val root = JSONObject(file.readText())
            val arr = root.getJSONArray("lessons")
            val list = ArrayList<Lesson>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Lesson(
                        cls = o.optString("cls"),
                        day = o.optInt("day", 1),
                        number = o.optInt("number", 0),
                        subject = o.optString("subject"),
                        room = o.optString("room"),
                        teacher = o.optString("teacher"),
                        homework = o.optString("homework"),
                        time = o.optString("time")
                    )
                )
            }
            Cache(root.optLong("updated", 0L), list)
        } catch (e: Exception) {
            null
        }
    }

    fun saveCache(lessons: List<Lesson>) {
        val arr = JSONArray()
        for (l in lessons) {
            arr.put(
                JSONObject()
                    .put("cls", l.cls).put("day", l.day).put("number", l.number)
                    .put("subject", l.subject).put("room", l.room).put("teacher", l.teacher)
                    .put("homework", l.homework).put("time", l.time)
            )
        }
        val root = JSONObject().put("updated", System.currentTimeMillis()).put("lessons", arr)
        file.writeText(root.toString())
    }

    /** Скачать и разобрать расписание. Бросает исключение, если нет сети или данные не распознаны. */
    fun download(): List<Lesson> {
        val conn = URL(Config.SITE_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SchoolSchedule")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val lessons = Parser.parse(body)
            if (lessons.isEmpty()) throw IOException("Не удалось разобрать расписание")
            return lessons
        } finally {
            conn.disconnect()
        }
    }
}
