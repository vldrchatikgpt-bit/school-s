package com.example.schedule

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScheduleViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = Repository(app)
    private val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val notes = mutableStateMapOf<String, String>() // ДЗ, записанное вручную

    var lessons by mutableStateOf<List<Lesson>>(emptyList())
        private set
    var updated by mutableStateOf(0L)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var selectedClass by mutableStateOf<String?>(prefs.getString("class", null))
        private set
    var day by mutableStateOf(todayDay())

    val classes: List<String>
        get() = lessons.map { it.cls }.distinct().sortedWith(classOrder)

    init {
        for ((k, v) in prefs.all) {
            if (k.startsWith("hw_") && v is String) notes[k.removePrefix("hw_")] = v
        }
        repo.loadCache()?.let {
            lessons = it.lessons
            updated = it.updated
            ensureClass()
        }
        refresh()
    }

    private fun ensureClass() {
        val list = classes
        if (list.isNotEmpty() && selectedClass !in list) selectClass(list.first())
    }

    fun refresh() {
        if (loading) return
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val fresh = withContext(Dispatchers.IO) {
                    repo.download().also { repo.saveCache(it) }
                }
                lessons = fresh
                updated = System.currentTimeMillis()
                ensureClass()
                ScheduleWidget.refreshAll(getApplication<Application>())
            } catch (e: Exception) {
                error = if (lessons.isEmpty()) "Не удалось загрузить расписание: нет сети или сайт недоступен"
                else "Нет подключения — показано сохранённое расписание"
            } finally {
                loading = false
            }
        }
    }

    fun selectClass(c: String) {
        selectedClass = c
        prefs.edit().putString("class", c).apply()
        ScheduleWidget.refreshAll(getApplication<Application>())
    }

    fun homeworkFor(l: Lesson): String = notes[l.key] ?: l.homework

    fun setNote(l: Lesson, text: String) {
        if (text.isBlank()) {
            notes.remove(l.key)
            prefs.edit().remove("hw_" + l.key).apply()
        } else {
            notes[l.key] = text.trim()
            prefs.edit().putString("hw_" + l.key, text.trim()).apply()
        }
    }
}
