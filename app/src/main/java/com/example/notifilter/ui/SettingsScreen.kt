package com.example.notifilter.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.notifilter.data.DeliveryMode
import com.example.notifilter.data.Prefs
import com.example.notifilter.service.ListenerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    permTick: Int,
    listenerOk: Boolean,
    connected: Boolean,
    notifOk: Boolean,
    onAskNotifications: () -> Unit,
) {
    val ctx = LocalContext.current
    val mode by Prefs.modeFlow.collectAsState()
    val retention by Prefs.retentionFlow.collectAsState()
    val exactOk = remember(permTick) { Perms.exactAlarmAllowed(ctx) }
    val batteryOk = remember(permTick) { Perms.batteryUnrestricted(ctx) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        SectionTitle("차단된 알림 처리")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
                ModeOption(
                    selected = mode == DeliveryMode.BATCH,
                    title = "차단이 풀리면 한번에 받기",
                    desc = "차단 시간 동안 쌓인 알림을 차단이 끝나는 순간 앱별로 모아서 다시 보내줍니다.",
                    onClick = { Prefs.deliveryMode = DeliveryMode.BATCH },
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ModeOption(
                    selected = mode == DeliveryMode.DROP,
                    title = "아예 받지 않기",
                    desc = "차단된 알림은 다시 오지 않습니다. 앱 안의 히스토리에서만 확인할 수 있습니다.",
                    onClick = { Prefs.deliveryMode = DeliveryMode.DROP },
                )
            }
        }
        Text(
            "설정을 바꾸면 이후에 차단되는 알림부터 적용됩니다. 이미 보류 중인 알림은 그대로 전달됩니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )

        SectionTitle("히스토리 보관 기간")
        val options = listOf(7 to "7일", 30 to "30일", 90 to "90일", 0 to "무제한")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (days, label) ->
                SegmentedButton(
                    selected = retention == days,
                    onClick = { Prefs.retentionDays = days },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                ) { Text(label) }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("권한")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                PermRow("알림 접근", "다른 앱의 알림을 읽고 지우기 위해 필요합니다. (필수)", listenerOk) {
                    Perms.openListenerSettings(ctx)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                PermRow("알림 표시", "차단 해제 후 쌓인 알림을 다시 보내기 위해 필요합니다.", notifOk, onFix = onAskNotifications)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    PermRow("알람 및 리마인더", "차단이 끝나는 정확한 시각에 알림을 전달합니다. 없으면 몇 분 늦을 수 있습니다.", exactOk) {
                        Perms.openExactAlarmSettings(ctx)
                    }
                }
                if (Perms.isXiaomi) {
                    val autostart = remember(permTick) { Perms.xiaomiAutostartAllowed(ctx) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    PermRow(
                        "자동 시작 (샤오미)",
                        "꺼져 있으면 앱이 백그라운드에서 종료됐을 때 시스템이 알림 감시를 다시 연결하지 않아 차단이 멈춥니다. (필수)" +
                            if (autostart == null) " 상태를 확인할 수 없으니 직접 켜져 있는지 확인해 주세요." else "",
                        autostart == true,
                    ) { Perms.openAutostartSettings(ctx) }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                PermRow("배터리 최적화 제외", "일부 기기에서 백그라운드 종료를 막아 차단이 끊기지 않게 합니다. (권장)", batteryOk) {
                    Perms.openBatterySettings(ctx)
                }
            }
        }
        Text(
            "직접 설치(APK)한 경우 Android 13 이상에서는 '알림 접근'이 회색으로 막혀 있을 수 있습니다. " +
                "앱 정보 → 오른쪽 위 메뉴 → '제한된 설정 허용'을 먼저 눌러주세요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        TextButton(onClick = { Perms.openAppDetails(ctx) }) { Text("앱 정보 열기") }

        Spacer(Modifier.height(8.dp))
        SectionTitle("진단")
        val last by ListenerState.lastEvent.collectAsState()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                PermRow(
                    "알림 감시 서비스",
                    if (connected) "연결됨 — 들어오는 알림을 확인하고 있습니다."
                    else "연결 안 됨 — 알림을 받지 못하고 있습니다. '재연결'을 누르거나 알림 접근을 껐다 켜주세요.",
                    connected,
                    fixLabel = "재연결",
                ) { Perms.rebindListener(ctx) }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("마지막으로 받은 알림", style = MaterialTheme.typography.bodyLarge)
                    val e = last
                    Text(
                        if (e == null) "앱을 연 뒤로 받은 알림이 없습니다."
                        else "${e.label} (${e.pkg})\n" +
                            SimpleDateFormat("M월 d일 a h:mm:ss", Locale.KOREAN).format(Date(e.time)) +
                            " · ${e.result}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        SectionTitle("참고")
        Text(
            "• 진행 중 알림(음악, 통화, 내비게이션 등)은 차단하지 않습니다.\n" +
                "• 안드로이드 구조상 알림이 게시된 직후에 지우기 때문에, 기기에 따라 아주 짧게 소리·진동이 날 수 있습니다. " +
                "완전히 무음으로 만들려면 해당 앱의 알림 채널을 무음으로 두고 이 앱으로 차단하세요.\n" +
                "• 다시 보낸 알림을 누르면 원래 앱이 열립니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp, top = 8.dp),
    )
}

@Composable
private fun ModeOption(selected: Boolean, title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp, end = 12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermRow(title: String, desc: String, ok: Boolean, fixLabel: String = "설정", onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(end = 12.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!ok) TextButton(onClick = onFix) { Text(fixLabel) }
    }
}
