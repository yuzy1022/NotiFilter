package com.example.notifilter.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.notifilter.data.DeliveryMode
import com.example.notifilter.data.Prefs
import com.example.notifilter.data.Repo
import com.example.notifilter.data.Rule
import com.example.notifilter.service.ListenerState
import com.example.notifilter.service.Releaser
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    RULES("차단 규칙", Icons.Outlined.Schedule),
    HISTORY("히스토리", Icons.Outlined.History),
    SETTINGS("설정", Icons.Outlined.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(requestedTab: Int, onTabConsumed: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Rule?>(null) }

    LaunchedEffect(requestedTab) {
        if (requestedTab in Tab.entries.indices) {
            tab = requestedTab
            onTabConsumed()
        }
    }

    var listenerOk by remember { mutableStateOf(Perms.listenerEnabled(ctx)) }
    var notifOk by remember { mutableStateOf(Perms.notificationsEnabled(ctx)) }
    var permTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerOk = Perms.listenerEnabled(ctx)
        notifOk = Perms.notificationsEnabled(ctx)
        permTick++
        scope.launch(Dispatchers.IO) { Releaser.releaseDue(ctx.applicationContext) }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifOk = granted && Perms.notificationsEnabled(ctx)
        if (!granted) Perms.openAppNotificationSettings(ctx)
    }
    val askNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Perms.openAppNotificationSettings(ctx)
        }
    }

    val connected by ListenerState.connected.collectAsState()
    val autostartOk = remember(permTick) { Perms.xiaomiAutostartAllowed(ctx) }
    // 권한은 켜져 있는데 연결이 안 되어 있으면 잠시 기다렸다가 자동으로 다시 연결한다
    LaunchedEffect(listenerOk, permTick) {
        if (listenerOk && !ListenerState.connected.value) {
            delay(1500)
            if (!ListenerState.connected.value) Perms.rebindListener(ctx)
        }
    }

    val rules by remember { Repo.rulesFlow() }.collectAsState(initial = emptyList())
    val history by remember { Repo.historyFlow() }.collectAsState(initial = emptyList())
    val mode by Prefs.modeFlow.collectAsState()

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text(Tab.entries[tab].label) }) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { editing = Rule() },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text("규칙 추가") },
                )
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!listenerOk) {
                PermissionBanner(
                    text = "알림을 차단하려면 '알림 접근' 권한이 필요합니다.",
                    button = "권한 켜기",
                    onClick = { Perms.openListenerSettings(ctx) },
                )
            } else if (!connected) {
                PermissionBanner(
                    text = "알림 감시 서비스가 연결되지 않았습니다. 재연결을 눌러도 계속 이 메시지가 보이면 '알림 접근'을 껐다가 다시 켜주세요.",
                    button = "재연결",
                    onClick = { Perms.rebindListener(ctx) },
                )
            } else if (autostartOk == false) {
                PermissionBanner(
                    text = "샤오미 폰은 '자동 시작'을 켜야 앱이 꺼져 있을 때도 알림을 차단할 수 있습니다.",
                    button = "켜러 가기",
                    onClick = { Perms.openAutostartSettings(ctx) },
                )
            } else if (!notifOk && mode == DeliveryMode.BATCH) {
                PermissionBanner(
                    text = "차단 해제 후 알림을 다시 보내려면 알림 표시 권한이 필요합니다.",
                    button = "허용",
                    onClick = askNotifications,
                )
            }
            when (Tab.entries[tab]) {
                Tab.RULES -> RulesScreen(
                    rules = rules,
                    onEdit = { editing = it },
                    onToggle = { r, on ->
                        scope.launch(Dispatchers.IO) {
                            Repo.setRuleEnabled(r.id, on)
                            Releaser.releaseDue(ctx.applicationContext)
                        }
                    },
                )
                Tab.HISTORY -> HistoryScreen(history = history)
                Tab.SETTINGS -> SettingsScreen(
                    permTick = permTick,
                    listenerOk = listenerOk,
                    connected = connected,
                    notifOk = notifOk,
                    onAskNotifications = askNotifications,
                )
            }
        }
    }

    editing?.let { r ->
        RuleEditorDialog(
            initial = r,
            onDismiss = { editing = null },
            onSave = { saved ->
                editing = null
                scope.launch(Dispatchers.IO) {
                    Repo.saveRule(saved)
                    Releaser.releaseDue(ctx.applicationContext)
                }
            },
            onDelete = if (r.id != 0L) {
                {
                    editing = null
                    scope.launch(Dispatchers.IO) {
                        Repo.deleteRule(r.id)
                        Releaser.releaseDue(ctx.applicationContext)
                    }
                }
            } else null,
        )
    }
}

@Composable
private fun PermissionBanner(text: String, button: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text, modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            FilledTonalButton(onClick = onClick, modifier = Modifier.padding(start = 12.dp)) { Text(button) }
        }
    }
}
