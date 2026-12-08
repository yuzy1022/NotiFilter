package com.example.notifilter.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.notifilter.data.Rule
import com.example.notifilter.data.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorDialog(
    initial: Rule,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var packages by remember { mutableStateOf(initial.packages) }
    var start by remember { mutableIntStateOf(initial.startMinute) }
    var end by remember { mutableIntStateOf(initial.endMinute) }
    var days by remember { mutableIntStateOf(initial.days) }
    var picking by remember { mutableStateOf<String?>(null) } // "start" | "end"
    var showAppPicker by remember { mutableStateOf(initial.packages.isEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val canSave = packages.isNotEmpty() && days != 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (initial.id == 0L) "새 규칙" else "규칙 편집") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "닫기") }
                    },
                    actions = {
                        if (onDelete != null) {
                            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "삭제") }
                        }
                        TextButton(
                            enabled = canSave,
                            onClick = {
                                onSave(
                                    initial.copy(
                                        name = name.trim(), packages = packages,
                                        startMinute = start, endMinute = end, days = days,
                                    )
                                )
                            },
                        ) { Text("저장") }
                    },
                )
            },
        ) { pad ->
            Column(
                Modifier.padding(pad).fillMaxSize().imePadding()
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 앱
                Section("차단할 앱") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        packages.sortedBy { AppInfo.label(ctx, it) }.forEach { p ->
                            InputChip(
                                selected = false,
                                onClick = { packages = packages - p },
                                label = { Text(AppInfo.label(ctx, p), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                avatar = { AppIcon(p, size = 20.dp) },
                                trailingIcon = { Icon(Icons.Outlined.Close, "제거", Modifier.width(16.dp)) },
                            )
                        }
                        AssistChip(
                            onClick = { showAppPicker = true },
                            label = { Text(if (packages.isEmpty()) "앱 선택" else "앱 추가/변경") },
                            leadingIcon = { Icon(Icons.Outlined.Add, null) },
                        )
                    }
                }

                // 시간
                Section("차단 시간") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { picking = "start" }, modifier = Modifier.weight(1f)) {
                            Text("시작  ${Schedule.formatMinute(start)}")
                        }
                        OutlinedButton(onClick = { picking = "end" }, modifier = Modifier.weight(1f)) {
                            Text("종료  ${Schedule.formatMinute(end)}")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        Schedule.formatRange(Rule(startMinute = start, endMinute = end)) +
                            "\n종료가 시작보다 이르면 다음날까지, 같으면 24시간 차단합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 요일
                Section("요일") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Schedule.DAY_NAMES.forEachIndexed { i, d ->
                            val bit = 1 shl i
                            FilterChip(
                                selected = days and bit != 0,
                                onClick = { days = days xor bit },
                                label = { Text(d) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { days = Rule.ALL_DAYS }) { Text("매일") }
                        TextButton(onClick = { days = Rule.WEEKDAYS }) { Text("평일") }
                        TextButton(onClick = { days = Rule.WEEKEND }) { Text("주말") }
                    }
                    if (end <= start) {
                        Text(
                            "자정을 넘는 규칙은 시작하는 요일을 기준으로 합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Section("이름 (선택)") {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        placeholder = { Text("예: 수면 시간, 업무 집중") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }

                Button(onClick = {
                    onSave(initial.copy(name = name.trim(), packages = packages, startMinute = start, endMinute = end, days = days))
                }, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text("저장") }
            }
        }
    }

    picking?.let { which ->
        TimePickDialog(
            title = if (which == "start") "시작 시각" else "종료 시각",
            minute = if (which == "start") start else end,
            onDismiss = { picking = null },
            onPick = {
                if (which == "start") start = it else end = it
                picking = null
            },
        )
    }

    if (showAppPicker) {
        AppPickerDialog(
            selected = packages,
            onDismiss = { showAppPicker = false },
            onDone = {
                packages = it
                showAppPicker = false
            },
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("규칙 삭제") },
            text = { Text("이 규칙을 삭제할까요? 보류 중인 알림은 바로 전달됩니다.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("삭제") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(title: String, minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = state) } },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerDialog(selected: Set<String>, onDismiss: () -> Unit, onDone: (Set<String>) -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<LaunchableApp>?>(null) {
        value = withContext(Dispatchers.IO) { AppInfo.launchableApps(ctx) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("앱 선택 (${chosen.size})") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "닫기") }
                    },
                    actions = { TextButton(onClick = { onDone(chosen) }) { Text("완료") } },
                )
            },
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text("앱 이름 검색") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                val list = apps
                if (list == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val q = query.trim()
                    val filtered = if (q.isEmpty()) list else list.filter {
                        it.label.contains(q, ignoreCase = true) || it.pkg.contains(q, ignoreCase = true)
                    }
                    // 선택된 앱을 위로
                    val ordered = filtered.sortedByDescending { it.pkg in selected }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(ordered, key = { it.pkg }) { app ->
                            val checked = app.pkg in chosen
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { chosen = if (checked) chosen - app.pkg else chosen + app.pkg }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppIcon(app.pkg, size = 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        app.pkg, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Checkbox(checked = checked, onCheckedChange = null)
                            }
                            HorizontalDivider(Modifier.padding(start = 70.dp))
                        }
                    }
                }
            }
        }
    }
}
