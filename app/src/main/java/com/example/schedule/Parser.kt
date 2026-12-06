package com.example.schedule

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Calendar

/**
 * Универсальный разбор расписания: понимает JSON (любой вложенности, ищет объекты-уроки
 * по названиям полей) и HTML-таблицы (по дням списком или в виде сетки "дни в колонках").
 *
 * Если сайт отдаёт данные в другом виде - правьте только этот файл.
 */
object Parser {

    fun parse(body: String): List<Lesson> {
        val t = body.trimStart()
        var result: List<Lesson> = emptyList()
        if (t.startsWith("{") || t.startsWith("[")) {
            try {
                val out = ArrayList<Lesson>()
                walk(JSONTokener(t).nextValue(), null, null, out, 0)
                result = out
            } catch (e: Exception) {
                result = emptyList()
            }
        }
        if (result.isEmpty()) result = parseHtml(body)
        return result.distinct().sortedWith(compareBy({ it.cls }, { it.day }, { it.number }))
    }

    // ---------------------------------------------------------------- JSON

    private val SUBJ = listOf(
        "subject", "subject_name", "subjectname", "discipline", "predmet", "предмет",
        "дисциплина", "lesson_name", "lessonname", "name", "title", "lesson", "урок"
    )
    private val STRICT = setOf(
        "subject", "subject_name", "subjectname", "discipline", "predmet", "предмет",
        "дисциплина", "lesson_name", "lessonname", "lesson", "урок"
    )
    private val ROOM = listOf(
        "room", "cabinet", "cab", "kab", "classroom", "auditorium", "aud", "place",
        "кабинет", "каб", "аудитория"
    )
    private val TEACHER = listOf(
        "teacher", "teachers", "teacher_name", "teachername", "tutor", "prepod", "fio",
        "учитель", "преподаватель"
    )
    private val HW = listOf(
        "homework", "homeworks", "hw", "dz", "home_task", "hometask", "task",
        "дз", "домашнее_задание", "домашка"
    )
    private val NUM = listOf(
        "number", "num", "lessonnumber", "lesson_number", "order", "no", "period", "pair",
        "index", "номер", "lesson"
    )
    private val TIME = listOf("time", "start", "starttime", "begin", "interval", "время")
    private val DAYK = listOf(
        "day", "weekday", "dow", "day_of_week", "dayofweek", "date", "день", "день_недели"
    )
    private val CLS = listOf(
        "class", "grade", "group", "klass", "class_name", "classname", "класс", "группа"
    )

    private fun lowerMap(o: JSONObject): Map<String, Any?> {
        val m = HashMap<String, Any?>()
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            m[k.lowercase()] = o.opt(k)
        }
        return m
    }

    private fun text(v: Any?): String? {
        if (v == null || v == JSONObject.NULL) return null
        return when (v) {
            is String -> v.trim().ifEmpty { null }
            is Number, is Boolean -> v.toString()
            is JSONObject -> text(v.opt("name") ?: v.opt("fio") ?: v.opt("title") ?: v.opt("short"))
            is JSONArray -> {
                val parts = ArrayList<String>()
                for (i in 0 until v.length()) text(v.opt(i))?.let { parts.add(it) }
                parts.joinToString(", ").ifEmpty { null }
            }
            else -> null
        }
    }

    private fun pick(m: Map<String, Any?>, keys: List<String>): String? {
        for (k in keys) {
            val v = text(m[k])
            if (v != null) return v
        }
        return null
    }

    private fun isLesson(m: Map<String, Any?>): Boolean {
        if (STRICT.any { m.containsKey(it) && text(m[it]) != null }) return true
        val hasName = m.containsKey("name") || m.containsKey("title")
        val hasMeta = ROOM.any { m.containsKey(it) } || TEACHER.any { m.containsKey(it) }
        return hasName && hasMeta
    }

    private fun walk(node: Any?, cls: String?, day: Int?, out: MutableList<Lesson>, depth: Int) {
        if (depth > 12 || node == null) return
        if (node is JSONArray) {
            for (i in 0 until node.length()) walk(node.opt(i), cls, day, out, depth + 1)
            return
        }
        if (node !is JSONObject) return
        val m = lowerMap(node)
        if (isLesson(m)) {
            val subject = pick(m, SUBJ) ?: return
            val d = pick(m, DAYK)?.let { parseDay(it, true) } ?: day ?: 1
            val c = pick(m, CLS) ?: cls ?: "Все"
            val n = pick(m, NUM)?.let { digits(it) } ?: 0
            out.add(
                Lesson(
                    cls = c, day = d, number = n, subject = subject,
                    room = pick(m, ROOM) ?: "",
                    teacher = pick(m, TEACHER) ?: "",
                    homework = pick(m, HW) ?: "",
                    time = pick(m, TIME) ?: ""
                )
            )
            return
        }
        val c = pick(m, CLS)?.takeIf { it.length <= 12 } ?: cls
        val d = pick(m, DAYK)?.let { parseDay(it, true) } ?: day
        val it = node.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = node.opt(k)
            if (v is JSONObject || v is JSONArray) {
                val kd = parseDay(k, false)
                val kc = if (looksLikeClass(k)) k.trim() else null
                walk(v, kc ?: c, kd ?: d, out, depth + 1)
            }
        }
    }

    private fun looksLikeClass(k: String): Boolean =
        Regex("^\\d{1,2}\\s?[А-Яа-яA-Za-z]$").matches(k.trim())

    // ---------------------------------------------------------------- дни недели

    fun parseDay(raw: String, numeric: Boolean): Int? {
        val t = raw.trim().lowercase().trim('.', ',', ':', ' ')
        if (t.isEmpty()) return null
        Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(t)?.let { m ->
            val cal = Calendar.getInstance()
            cal.set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt())
            val d = cal.get(Calendar.DAY_OF_WEEK)
            return ((d + 5) % 7) + 1
        }
        if (numeric) {
            val n = t.toIntOrNull()
            if (n != null) return if (n in 1..7) n else if (n == 0) 7 else null
        }
        val stems = listOf(
            "понедел" to 1, "вторник" to 2, "сред" to 3, "четверг" to 4, "пятниц" to 5,
            "суббот" to 6, "воскресен" to 7,
            "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5,
            "saturday" to 6, "sunday" to 7
        )
        for ((stem, d) in stems) if (t.startsWith(stem)) return d
        val shorts = mapOf(
            "пн" to 1, "вт" to 2, "ср" to 3, "чт" to 4, "пт" to 5, "сб" to 6, "вс" to 7,
            "mon" to 1, "tue" to 2, "wed" to 3, "thu" to 4, "fri" to 5, "sat" to 6, "sun" to 7
        )
        return shorts[t]
    }

    private fun digits(s: String): Int? = Regex("\\d+").find(s)?.value?.toIntOrNull()

    // ---------------------------------------------------------------- HTML

    private fun plain(h: String): String {
        val s = h.replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?s)<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return s.lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun findDay(text: String): Int? {
        val words = Regex("[А-Яа-яA-Za-z]{5,}").findAll(text).toList().asReversed()
        for (w in words) {
            val d = parseDay(w.value, false)
            if (d != null) return d
        }
        return null
    }

    private fun findClass(text: String): String? {
        val m = Regex("(?<![\\dА-Яа-яA-Za-z])(\\d{1,2})\\s?([А-ЯA-Z])(?![А-Яа-яA-Za-z])")
            .findAll(text).lastOrNull() ?: return null
        return m.groupValues[1] + m.groupValues[2]
    }

    private class Cols(
        var num: Int = 0, var subj: Int = 1, var room: Int = 2,
        var teacher: Int = 3, var hw: Int = 4, var time: Int = -1
    )

    private fun parseHtml(html: String): List<Lesson> {
        val src = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
        val out = ArrayList<Lesson>()
        var last = 0
        var pageCls: String? = null
        for (t in Regex("(?is)<table.*?</table>").findAll(src)) {
            val ctx = plain(src.substring(last, t.range.first))
            last = t.range.last + 1
            findClass(ctx)?.let { pageCls = it }
            val ctxDay = findDay(ctx)
            val rows = ArrayList<List<String>>()
            for (r in Regex("(?is)<tr.*?</tr>").findAll(t.value)) {
                val cells = Regex("(?is)<t[dh][ >].*?</t[dh]>").findAll(r.value)
                    .map { plain(it.value) }.toList()
                if (cells.isNotEmpty()) rows.add(cells)
            }
            parseRows(rows, pageCls, ctxDay, out)
        }
        return out
    }

    private fun parseRows(rows: List<List<String>>, cls0: String?, day0: Int?, out: MutableList<Lesson>) {
        var cls = cls0
        var day = day0

        // Сетка: в шапке дни недели, слева номера уроков
        val hdrIdx = rows.indexOfFirst { r -> r.count { parseDay(it, false) != null } >= 3 }
        if (hdrIdx >= 0) {
            val hdr = rows[hdrIdx]
            for (r in rows.drop(hdrIdx + 1)) {
                val num = digits(r.firstOrNull() ?: "") ?: 0
                for (ci in 1 until minOf(r.size, hdr.size)) {
                    val d = parseDay(hdr[ci], false) ?: continue
                    val txt = r[ci]
                    if (txt.isBlank() || txt == "-" || txt == "—") continue
                    out.add(cellLesson(cls ?: "Все", d, num, txt))
                }
            }
            return
        }

        // Список: строки-уроки, возможно с заголовками дней
        var cols: Cols? = null
        for (r in rows) {
            if (r.size == 1) {
                parseDay(r[0], false)?.let { day = it }
                findClass(r[0])?.let { cls = it }
                continue
            }
            val low = r.map { it.lowercase() }
            val isHeader = low.any { it.contains("предмет") || it.contains("дисцип") } ||
                (low.size >= 3 && low.any { it == "урок" } && low.any { it.contains("каб") })
            if (isHeader) {
                cols = headerCols(low)
                continue
            }
            val c = cols ?: Cols()
            fun cell(i: Int) = if (i in r.indices) r[i] else ""
            val subj = cell(c.subj).replace("\n", " ")
            if (subj.isBlank() || subj.length > 80) continue
            val num = digits(cell(c.num)) ?: 0
            if (cols == null && num == 0) continue
            out.add(
                Lesson(
                    cls = cls ?: "Все", day = day ?: 1, number = num, subject = subj,
                    room = cell(c.room).replace("\n", " "),
                    teacher = cell(c.teacher).replace("\n", " "),
                    homework = cell(c.hw).replace("\n", " "),
                    time = cell(c.time).replace("\n", " ")
                )
            )
        }
    }

    private fun headerCols(low: List<String>): Cols {
        val c = Cols(num = -1, subj = -1, room = -1, teacher = -1, hw = -1, time = -1)
        var lessonCol = -1
        low.forEachIndexed { i, h ->
            when {
                h.contains("предмет") || h.contains("дисцип") -> c.subj = i
                h.contains("каб") || h.contains("ауд") -> c.room = i
                h.contains("учител") || h.contains("препод") || h.contains("педагог") -> c.teacher = i
                h.contains("дз") || h.contains("домаш") || h.contains("задани") -> c.hw = i
                h.contains("врем") || h.contains("звон") -> c.time = i
                h == "№" || h == "#" || h.contains("номер") -> c.num = i
                h == "урок" -> lessonCol = i
            }
        }
        if (lessonCol >= 0) {
            if (c.subj < 0) c.subj = lessonCol else if (c.num < 0) c.num = lessonCol
        }
        return c
    }

    private fun cellLesson(cls: String, day: Int, num: Int, txt: String): Lesson {
        val lines = txt.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val roomRe = Regex("^(каб\\.?\\s*)?\\d{1,3}[а-яa-z]?$", RegexOption.IGNORE_CASE)
        var room = ""
        var teacher = ""
        for (l in lines.drop(1)) {
            if (room.isEmpty() && roomRe.matches(l)) room = l else teacher = l
        }
        return Lesson(cls, day, num, lines.firstOrNull() ?: txt, room, teacher)
    }
}
