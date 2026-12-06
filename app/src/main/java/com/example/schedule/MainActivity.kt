@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.schedule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ScheduleApp()
            }
        }
    }
}

@Composable
fun ScheduleApp(vm: ScheduleViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Lesson?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (tab == 0) ClassPicker(vm) else Text("Все классы") },
                actions = {
                    TextButton(onClick = { vm.refresh() }, enabled = !vm.loading) {
                        Text(if (vm.loading) "Загрузка…" else "Обновить")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Text("📚", fontSize = 20.sp) }, label = { Text("Мой класс") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Text("🏫", fontSize = 20.sp) }, label = { Text("Весь день") }
                )
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            DayRow(vm)
            StatusBar(vm)
            val dayLessons = vm.lessons.filter { it.day == vm.day }
            LazyColumn(Modifier.fillMaxSize()) {
                if (tab == 0) {
                    val mine = dayLessons.filter { it.cls == vm.selectedClass }.sortedBy { it.number }
                    if (mine.isEmpty()) item { EmptyText(vm) }
                    items(mine) { l -> LessonRow(l, vm.homeworkFor(l)) { editing = l } }
                } else {
                    val groups = dayLessons.groupBy { it.cls }.toSortedMap(classOrder)
                    if (groups.isEmpty()) item { EmptyText(vm) }
                    for ((cls, list) in groups) {
                        item {
                            Text(
                                cls,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp)
                            )
                        }
                        items(list.sortedBy { it.number }) { l ->
                            LessonRow(l, vm.homeworkFor(l)) { editing = l }
                        }
                    }
                }
            }
        }
    }

    editing?.let { l ->
        var text by remember(l) { mutableStateOf(vm.homeworkFor(l)) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${subjectEmoji(l.subject)} ${l.subject}") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Домашнее задание") }
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.setNote(l, text); editing = null }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
fun ClassPicker(vm: ScheduleViewModel) {
    var open by remember { mutableStateOf(false) }
    Column {
        TextButton(onClick = { open = true }) {
            Text(
                (vm.selectedClass ?: "Класс") + " ▾",
                style = MaterialTheme.typography.titleLarge
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (c in vm.classes) {
                DropdownMenuItem(
                    text = { Text(c) },
                    onClick = { vm.selectClass(c); open = false }
                )
            }
        }
    }
}

@Composable
fun DayRow(vm: ScheduleViewModel) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        DAY_SHORT.forEachIndexed { i, name ->
            FilterChip(
                selected = vm.day == i + 1,
                onClick = { vm.day = i + 1 },
                label = { Text(name) },
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}

@Composable
fun StatusBar(vm: ScheduleViewModel) {
    val fmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale("ru")) }
    vm.error?.let {
        Text(
            it,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(8.dp)
        )
    }
    if (vm.updated > 0) {
        Text(
            "Обновлено: " + fmt.format(Date(vm.updated)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun EmptyText(vm: ScheduleViewModel) {
    Text(
        if (vm.lessons.isEmpty()) "Данных пока нет. Подключитесь к интернету и нажмите «Обновить»."
        else "В этот день уроков нет 🎉",
        modifier = Modifier.padding(24.dp)
    )
}

@Composable
fun LessonRow(l: Lesson, homework: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(subjectEmoji(l.subject), fontSize = 32.sp, modifier = Modifier.width(52.dp))
        Column(Modifier.weight(1f)) {
            Text(l.subject, style = MaterialTheme.typography.titleMedium)
            val sub = subtitle(l)
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (homework.isNotBlank()) {
                Text(
                    "📝 ДЗ: $homework",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (l.number > 0) Text("${l.number}", style = MaterialTheme.typography.titleMedium)
            if (l.time.isNotBlank()) {
                Text(
                    l.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
