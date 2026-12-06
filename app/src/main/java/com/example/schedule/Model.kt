package com.example.schedule

import java.util.Calendar

data class Lesson(
    val cls: String,
    val day: Int,            // 1 = понедельник ... 7 = воскресенье
    val number: Int,         // номер урока, 0 если неизвестен
    val subject: String,
    val room: String = "",
    val teacher: String = "",
    val homework: String = "",
    val time: String = ""
) {
    val key: String get() = "$cls|$day|$number|$subject"
}

val DAY_SHORT = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
val DAY_FULL = listOf(
    "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
)

/** Сортировка классов: 5А, 5Б, 10А, 11... */
val classOrder: Comparator<String> = compareBy<String>(
    { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 99 },
    { it }
)

/** День недели для показа по умолчанию: сегодня, а в воскресенье - понедельник. */
fun todayDay(): Int {
    val d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) // вс=1 ... сб=7
    val n = ((d + 5) % 7) + 1                                // пн=1 ... вс=7
    return if (n == 7) 1 else n
}

/** "кабинет - учитель" */
fun subtitle(l: Lesson): String =
    listOf(l.room, l.teacher).filter { it.isNotBlank() }.joinToString(" — ")

fun subjectEmoji(subject: String): String {
    val s = subject.lowercase()
    fun has(vararg parts: String) = parts.any { s.contains(it) }
    return when {
        has("алгебр", "геометр", "матем", "вероятност") -> "➗"
        has("информат", "программир", "икт") -> "💻"
        has("русск", "родной яз") -> "📝"
        has("литератур", "чтени") -> "📖"
        has("англ", "ино", "немец", "франц", "испан", "китайск", "иностран") -> "🌍"
        has("физ-ра", "физкульт", "физическая культура", "физ.культ", "спорт") -> "🏃"
        has("динам") -> "🤸"
        has("физик") -> "⚛️"
        has("хим") -> "🧪"
        has("биолог") -> "🧬"
        has("географ") -> "🗺️"
        has("истор") -> "🏛️"
        has("обществ", "право") -> "⚖️"
        has("экономик") -> "💰"
        has("музык") -> "🎵"
        has("изо", "изобраз", "рисован", "искусств", "мхк") -> "🎨"
        has("труд", "технолог") -> "🔧"
        has("черчен") -> "📐"
        has("окр.мир", "окруж", "природовед") -> "🌳"
        has("обж", "обзр", "безопасн") -> "🦺"
        has("астроном") -> "🔭"
        has("кл.час", "классный", "разговор", "час общ") -> "💬"
        has("проект") -> "🧩"
        has("орксэ", "религ", "духовн") -> "🕊️"
        else -> "📚"
    }
}
