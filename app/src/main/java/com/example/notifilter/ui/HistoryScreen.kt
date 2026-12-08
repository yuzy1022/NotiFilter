package com.example.notifilter.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notifilter.data.HistoryItem
import com.example.notifilter.data.HistoryStatus
import com.example.notifilter.data.Repo
import com.example.notifilter.service.Releaser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Filter(val label: String, val status: HistoryStatus?) {
    ALL("전체", null),
    PENDING("보류 중", HistoryStatus.PENDING),
    DELIVERED("전달됨", HistoryStatus.DELIVERED),
    DROPPED("차단됨", HistoryStatus.DROPPED),
}

private val dateFmt = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)
private val timeFmt = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

@Composable
fun HistoryScreen(history: List<HistoryItem>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var appFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val pendingCount = history.count { it.status == HistoryStatus.PENDING }
    val apps = remember(history) {
        history.groupBy { it.packageName }.map { (p, l) -> p to l.first().appLabel }.sortedBy { it.second }
    }
    val shown = history.filter {
        (filter.status == null || it.status == filter.status) && (appFilter == null || it.packageName == appFilter)
    }
    val zone = ZoneId.systemDefault()

    Column(Modifier.fillMaxSize()) {
        if (pendingCount > 0) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "보류 중인 알림 ${pendingCount}개\n차단이 끝나면 한번에 전달됩니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = {
                        scope.launch(Dispatchers.IO) { Releaser.releaseAllNow(ctx.applicationContext) }
                    }) { Text("지금 받기") }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Filter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
            IconButton(onClick = { confirmClear = true }, enabled = history.any { it.status != HistoryStatus.PENDING }) {
                Icon(Icons.Outlined.DeleteSweep, "히스토리 비우기")
            }
        }
        if (apps.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = appFilter == null, onClick = { appFilter = null }, label = { Text("모든 앱") })
                apps.forEach { (p, label) ->
                    FilterChip(
                        selected = appFilter == p,
                        onClick = { appFilter = if (appFilter == p) null else p },
                        label = { Text(label) },
                        leadingIcon = { AppIcon(p, size = 18.dp) },
                    )
                }
            }
        }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Inbox, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(12.dp))
                    Text("차단된 알림이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            val grouped = shown.groupBy { Instant.ofEpochMilli(it.postedAt).atZone(zone).toLocalDate() }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                grouped.forEach { (date, items) ->
                    item(key = "h$date") { DateHeader(date) }
                    items(items, key = { it.id }) { h ->
                        HistoryRow(
                            item = h,
                            expanded = expanded == h.id,
                            zone = zone,
                            onClick = { expanded = if (expanded == h.id) null else h.id },
                            onOpen = {
                                runCatching { Releaser.launchIntent(ctx, h.packageName, h.id.toInt()).send() }
                            },
                            onDelete = { scope.launch(Dispatchers.IO) { Repo.deleteHistory(h.id) } },
                        )
                        HorizontalDivider(Modifier.padding(start = 72.dp))
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("히스토리 비우기") },
            text = { Text("기록을 모두 지울까요? 보류 중인 알림은 남겨둡니다.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch(Dispatchers.IO) { Repo.clearHistory() }
                }) { Text("지우기") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun DateHeader(date: LocalDate) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> "오늘"
        today.minusDays(1) -> "어제"
        else -> date.format(dateFmt)
    }
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun HistoryRow(
    item: HistoryItem,
    expanded: Boolean,
    zone: ZoneId,
    onClick: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).animateContentSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        AppIcon(item.packageName, size = 40.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.appLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    " · " + Instant.ofEpochMilli(item.postedAt).atZone(zone).format(timeFmt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                StatusBadge(item.status)
            }
            if (!item.title.isNullOrEmpty()) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!item.text.isNullOrEmpty()) {
                Text(
                    item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded) {
                item.releasedAt?.let {
                    Text(
                        "전달 시각: " + Instant.ofEpochMilli(it).atZone(zone).format(DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row {
                    TextButton(onClick = onOpen) { Text("앱 열기") }
                    TextButton(onClick = onDelete) { Text("삭제") }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: HistoryStatus) {
    val (label, bg, fg) = when (status) {
        HistoryStatus.PENDING -> Triple("보류 중", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        HistoryStatus.DELIVERED -> Triple("전달됨", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        HistoryStatus.DROPPED -> Triple("차단됨", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            label, color = if (fg == Color.Unspecified) Color.Black else fg,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
