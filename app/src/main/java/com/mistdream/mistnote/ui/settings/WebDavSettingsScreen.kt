package com.mistdream.mistnote.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.WebDavGlobalSettings
import com.mistdream.mistnote.data.webdav.WebDavOpResult
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDavSettingsScreen(
    configs: List<WebDavConfig>,
    settings: WebDavGlobalSettings,
    hasGlobalBackground: Boolean,
    syncManager: WebDavSyncManager,
    onUpsertConfig: (WebDavConfig) -> Unit,
    onDeleteConfig: (String) -> Unit,
    onUpdateSettings: (WebDavGlobalSettings) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var editingConfig by remember { mutableStateOf<WebDavConfig?>(null) }
    var creatingConfig by remember { mutableStateOf(false) }
    var deletingConfig by remember { mutableStateOf<WebDavConfig?>(null) }
    var testingConfigId by remember { mutableStateOf<String?>(null) }
    var testResults by remember { mutableStateOf<Map<String, WebDavOpResult>>(emptyMap()) }
    var syncingAll by remember { mutableStateOf(false) }
    var syncAllMessage by remember { mutableStateOf<String?>(null) }

    val scrollScrimProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 96f).coerceIn(0f, 1f)
            }
        }
    }
    val restingMaskAlpha = if (hasGlobalBackground) 0.24f else 0f
    val animatedTopMaskAlpha by animateFloatAsState(
        targetValue = restingMaskAlpha + (0.95f - restingMaskAlpha) * scrollScrimProgress,
        animationSpec = MistMotion.snappySpring(),
        label = "webDavTopMaskAlpha"
    )

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text("WebDAV 云同步管理", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MistIcons.ArrowBack, contentDescription = "返回设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creatingConfig = true },
                icon = { Icon(MistIcons.Add, contentDescription = null) },
                text = { Text("添加账号") },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 92.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Global WebDAV Sync Policy Card
                item(key = "webdav_policy_card") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(MistIcons.Cloud, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("同步与省流策略", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("仅在 Wi-Fi 网络下同步", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        "移动网络下暂停自动与手动上传，避免消耗流量",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.wifiOnly,
                                    onCheckedChange = { onUpdateSettings(settings.copy(wifiOnly = it)) }
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("高级块级冲突合并（Diff3）", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        "开启后点击冲突笔记进入全屏逐块对比合并页；关闭则使用简易三选一弹窗",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.advancedBlockMergeEnabled,
                                    onCheckedChange = { onUpdateSettings(settings.copy(advancedBlockMergeEnabled = it)) }
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "超大附件跳过阈值",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            val sizePresets = listOf(5 to "5 MB", 10 to "10 MB", 20 to "20 MB", 50 to "50 MB", 0 to "不限制")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sizePresets.forEach { (mb, label) ->
                                    FilterChip(
                                        selected = settings.maxAttachmentSizeMb == mb,
                                        onClick = { onUpdateSettings(settings.copy(maxAttachmentSizeMb = mb)) },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    enabled = !syncingAll && configs.any { it.enabled },
                                    shape = CircleShape,
                                    onClick = {
                                        syncingAll = true
                                        syncAllMessage = null
                                        scope.launch {
                                            val summary = syncManager.syncAllConfiguredNotebooks(isManual = true)
                                            syncingAll = false
                                            syncAllMessage = summary.toUserSummary("暂无已绑定 WebDAV 的分册")
                                        }
                                    }
                                ) {
                                    if (syncingAll) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(MistIcons.Sync, null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (syncingAll) "正在同步…" else "立即全部同步")
                                }
                            }
                            if (syncAllMessage != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = syncAllMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (configs.isEmpty()) {
                    item(key = "empty_webdav") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp)
                            ) {
                                Icon(
                                    MistIcons.Cloud,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text("尚未添加 WebDAV 账号", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "支持添加坚果云、Nextcloud、Alist 等多个 WebDAV 配置，测试通过后自动创建 MistNote 同步根目录。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(configs, key = { it.id }) { cfg ->
                    val testRes = testResults[cfg.id]
                    val isTesting = testingConfigId == cfg.id
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cfg.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cfg.serverUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "账号：${cfg.username.ifBlank { "未填写" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = cfg.enabled,
                                    onCheckedChange = { onUpsertConfig(cfg.copy(enabled = it)) }
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    enabled = !isTesting,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    onClick = {
                                        testingConfigId = cfg.id
                                        scope.launch {
                                            val res = syncManager.testConnection(cfg)
                                            testResults = testResults + (cfg.id to res)
                                            testingConfigId = null
                                        }
                                    }
                                ) {
                                    if (isTesting) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text("校验中…", fontSize = 12.sp)
                                    } else {
                                        Text("测试连接", fontSize = 12.sp)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { editingConfig = cfg }) {
                                    Icon(MistIcons.Edit, contentDescription = "编辑配置", modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { deletingConfig = cfg }) {
                                    Icon(MistIcons.Delete, contentDescription = "删除配置", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                                }
                            }

                            if (testRes != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = testRes.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (testRes.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Matching feathered top mask
            if (animatedTopMaskAlpha > 0.01f) {
                val maskColor = lerp(
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.surfaceContainer,
                    0.75f
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(innerPadding.calculateTopPadding() + 26.dp)
                        .background(
                            Brush.verticalGradient(
                                0.00f to maskColor.copy(alpha = animatedTopMaskAlpha),
                                0.70f to maskColor.copy(alpha = animatedTopMaskAlpha * 0.94f),
                                0.88f to maskColor.copy(alpha = animatedTopMaskAlpha * 0.45f),
                                1.00f to Color.Transparent
                            )
                        )
                )
            }
        }
    }

    if (creatingConfig || editingConfig != null) {
        WebDavConfigEditorDialog(
            initial = editingConfig,
            syncManager = syncManager,
            onDismiss = {
                creatingConfig = false
                editingConfig = null
            },
            onSave = { saved ->
                onUpsertConfig(saved)
                creatingConfig = false
                editingConfig = null
            }
        )
    }

    deletingConfig?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingConfig = null },
            title = { Text("删除 WebDAV 配置「${target.name}」？") },
            text = { Text("删除后绑定到该账号的分册将自动切换为「不上传」，本地笔记文件不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteConfig(target.id)
                    deletingConfig = null
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingConfig = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun WebDavConfigEditorDialog(
    initial: WebDavConfig?,
    syncManager: WebDavSyncManager,
    onDismiss: () -> Unit,
    onSave: (WebDavConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var serverUrl by remember(initial) { mutableStateOf(initial?.serverUrl ?: "https://dav.jianguoyun.com/dav/") }
    var username by remember(initial) { mutableStateOf(initial?.username ?: "") }
    var password by remember(initial) { mutableStateOf(initial?.password ?: "") }
    var enabled by remember(initial) { mutableStateOf(initial?.enabled ?: true) }
    var showPassword by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<WebDavOpResult?>(null) }

    fun buildCandidate(): WebDavConfig = WebDavConfig(
        id = initial?.id ?: java.util.UUID.randomUUID().toString(),
        name = name.trim().ifBlank { "我的 WebDAV" },
        serverUrl = serverUrl.trim(),
        username = username.trim(),
        password = password,
        enabled = enabled,
        createdAt = initial?.createdAt ?: System.currentTimeMillis()
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加 WebDAV 账号" else "编辑 WebDAV 账号") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "注意：同步时云端会自动生成 .mistnote-repo.json（及 .mistnote-cover/）等云同步版本控制文件，请勿自行修改或删除这些文件；日常 .md 笔记正文仍可在电脑端正常编辑。",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("配置名称 / 备注") },
                    placeholder = { Text("例如：坚果云个人网盘") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("服务器地址 URL") },
                    placeholder = { Text("https://dav.jianguoyun.com/dav/") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("用户名 / 邮箱") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码 / 应用专用密码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(if (showPassword) "隐藏" else "显示", fontSize = 12.sp)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用此配置", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !testing && serverUrl.isNotBlank() && username.isNotBlank(),
                        shape = CircleShape,
                        onClick = {
                            testing = true
                            testResult = null
                            scope.launch {
                                testResult = syncManager.testConnection(buildCandidate())
                                testing = false
                            }
                        }
                    ) {
                        if (testing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("测试中…")
                        } else {
                            Text("测试连接并初始化目录")
                        }
                    }
                }
                testResult?.let { res ->
                    Text(
                        text = res.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (res.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = serverUrl.isNotBlank() && username.isNotBlank(),
                onClick = { onSave(buildCandidate()) }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
