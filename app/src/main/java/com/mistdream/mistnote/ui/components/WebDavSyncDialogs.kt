package com.mistdream.mistnote.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.data.EffectiveSyncResolution
import com.mistdream.mistnote.data.NoteDocument
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.SyncStatusKind
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.webdav.WebDavRemoteEntry
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.ui.icons.MistIcons
import kotlinx.coroutines.launch

/**
 * Lightweight MD3 sync status badge icon shown in note list cards and editor header.
 */
@Composable
fun SyncStatusBadge(
    syncState: NoteSyncUiState,
    modifier: Modifier = Modifier
) {
    when (syncState.status) {
        SyncStatusKind.NONE -> Unit
        SyncStatusKind.SYNCING -> {
            CircularProgressIndicator(
                strokeWidth = 1.8.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = modifier.size(14.dp)
            )
        }
        SyncStatusKind.SYNCED -> {
            Icon(
                imageVector = MistIcons.CloudDone,
                contentDescription = syncState.message ?: "已同步",
                tint = MaterialTheme.colorScheme.primary,
                modifier = modifier.size(15.dp)
            )
        }
        SyncStatusKind.UNSYNCED -> {
            Icon(
                imageVector = MistIcons.CloudUpload,
                contentDescription = syncState.message ?: "待同步",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = modifier.size(15.dp)
            )
        }
        SyncStatusKind.FAILED -> {
            Icon(
                imageVector = MistIcons.CloudError,
                contentDescription = syncState.message ?: "同步失败",
                tint = MaterialTheme.colorScheme.error,
                modifier = modifier.size(15.dp)
            )
        }
    }
}

/**
 * Notebook-level WebDAV Sync Settings Dialog.
 */
@Composable
fun NotebookSyncSettingsDialog(
    notebook: Notebook,
    configs: List<WebDavConfig>,
    onSelectConfig: (String?) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedId by remember(notebook.id, notebook.webDavConfigId) { mutableStateOf(notebook.webDavConfigId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分册同步设置 · ${notebook.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "开启分册同步后，该分册下所有笔记将强制跟随此配置；笔记自身的独立同步配置会被保留，关闭分册同步后自动恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SyncOptionRow(
                    title = "不上传（默认）",
                    subtitle = "仅保存在本地，下属笔记按各自独立规则同步",
                    selected = selectedId == null,
                    enabled = true,
                    onClick = { selectedId = null }
                )

                if (configs.isEmpty()) {
                    Text(
                        text = "尚未配置 WebDAV 账号，请先前往设置添加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        configs.forEach { cfg ->
                            SyncOptionRow(
                                title = cfg.name,
                                subtitle = if (cfg.enabled) cfg.serverUrl else "${cfg.serverUrl}（已停用）",
                                selected = selectedId == cfg.id,
                                enabled = cfg.enabled,
                                onClick = { selectedId = cfg.id }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSelectConfig(selectedId)
                onDismiss()
            }) {
                Text("保存", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                if (configs.isEmpty()) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenWebDavSettings()
                    }) { Text("去配置") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

/**
 * Note-level WebDAV Sync Settings Dialog.
 * Greys out & locks editing when parent Notebook has active WebDAV sync enabled,
 * while preserving and displaying the note's own saved config!
 */
@Composable
fun NoteSyncSettingsDialog(
    noteTitle: String,
    notebookName: String,
    resolution: EffectiveSyncResolution,
    configs: List<WebDavConfig>,
    onSelectConfig: (String?) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val lockedByNotebook = resolution.inheritedFromNotebook
    var selectedId by remember(resolution.noteOwnConfigId) { mutableStateOf(resolution.noteOwnConfigId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("笔记同步设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = noteTitle.ifBlank { "未命名笔记" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (lockedByNotebook) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "当前正跟随所属分册「$notebookName」的同步设置（${resolution.effectiveConfig?.name ?: ""}）。本笔记原有独立配置已保留，关闭分册同步后将自动恢复生效。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                SyncOptionRow(
                    title = "不上传（默认）",
                    subtitle = "仅本地保存",
                    selected = selectedId == null,
                    enabled = !lockedByNotebook,
                    onClick = { selectedId = null }
                )

                if (configs.isEmpty()) {
                    Text(
                        text = "尚未配置 WebDAV 账号，请先前往设置添加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        configs.forEach { cfg ->
                            SyncOptionRow(
                                title = cfg.name,
                                subtitle = if (cfg.enabled) cfg.serverUrl else "${cfg.serverUrl}（已停用）",
                                selected = selectedId == cfg.id,
                                enabled = !lockedByNotebook && cfg.enabled,
                                onClick = { selectedId = cfg.id }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!lockedByNotebook) {
                TextButton(onClick = {
                    onSelectConfig(selectedId)
                    onDismiss()
                }) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) { Text("知道了") }
            }
        },
        dismissButton = {
            if (!lockedByNotebook) {
                Row {
                    if (configs.isEmpty()) {
                        TextButton(onClick = {
                            onDismiss()
                            onOpenWebDavSettings()
                        }) { Text("去配置") }
                    }
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
            }
        }
    )
}

/**
 * Dialog shown when user clicks "手动上传 / 立即同步" on a note with NO default WebDAV target bound.
 */
@Composable
fun ManualSyncTargetDialog(
    noteTitle: String,
    configs: List<WebDavConfig>,
    onConfirmUpload: (configId: String, setAsDefault: Boolean) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val enabledConfigs = remember(configs) { configs.filter { it.enabled } }
    var selectedId by remember(enabledConfigs) { mutableStateOf(enabledConfigs.firstOrNull()?.id) }
    var setAsDefault by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择 WebDAV 上传目标") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "笔记「${noteTitle.ifBlank { "未命名笔记" }}」尚未绑定默认同步目标，请选择本次要上传的 WebDAV 账号：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (enabledConfigs.isEmpty()) {
                    Text(
                        text = "当前没有可用的已启用 WebDAV 账号，请先前往设置添加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        enabledConfigs.forEach { cfg ->
                            SyncOptionRow(
                                title = cfg.name,
                                subtitle = cfg.serverUrl,
                                selected = selectedId == cfg.id,
                                enabled = true,
                                onClick = { selectedId = cfg.id }
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(checked = setAsDefault, onCheckedChange = { setAsDefault = it })
                        Spacer(Modifier.width(4.dp))
                        Text("设为该笔记的默认同步目标", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            if (enabledConfigs.isNotEmpty() && selectedId != null) {
                TextButton(onClick = {
                    onConfirmUpload(selectedId!!, setAsDefault)
                    onDismiss()
                }) {
                    Text("立即上传", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = {
                    onDismiss()
                    onOpenWebDavSettings()
                }) {
                    Text("去添加账号")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * WebDAV Remote Browser & Download/Import Dialog (accessible from the Shelf Import menu).
 */
@Composable
fun WebDavImportBrowserDialog(
    configs: List<WebDavConfig>,
    targetNotebookId: String,
    targetNotebookName: String,
    syncManager: WebDavSyncManager,
    onImported: (NoteDocument) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val enabledConfigs = remember(configs) { configs.filter { it.enabled } }
    var selectedConfig by remember(enabledConfigs) { mutableStateOf(enabledConfigs.firstOrNull()) }
    var currentPath by remember { mutableStateOf(WebDavSyncManager.ROOT_DIR) }
    var entries by remember { mutableStateOf<List<WebDavRemoteEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var importingPath by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedConfig?.id, currentPath) {
        val cfg = selectedConfig ?: return@LaunchedEffect
        loading = true
        errorMsg = null
        val res = syncManager.listRemoteDirectory(cfg, currentPath)
        loading = false
        res.onSuccess { list ->
            entries = list
        }.onFailure { err ->
            entries = emptyList()
            errorMsg = err.localizedMessage ?: "读取远端目录失败"
        }
    }

    AlertDialog(
        onDismissRequest = { if (importingPath == null) onDismiss() },
        title = { Text("从 WebDAV 下载 / 导入") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (enabledConfigs.isEmpty()) {
                    Text(
                        text = "当前没有已启用的 WebDAV 账号，请先在设置中心添加并测试连接。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "将导入至分册：$targetNotebookName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (enabledConfigs.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            enabledConfigs.forEach { cfg ->
                                val isSel = selectedConfig?.id == cfg.id
                                Surface(
                                    onClick = {
                                        selectedConfig = cfg
                                        currentPath = WebDavSyncManager.ROOT_DIR
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Text(
                                        text = cfg.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Path breadcrumb & Back button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (currentPath != WebDavSyncManager.ROOT_DIR && currentPath.contains('/')) {
                            TextButton(onClick = {
                                currentPath = currentPath.substringBeforeLast('/', WebDavSyncManager.ROOT_DIR)
                            }) {
                                Text("← 上一级")
                            }
                        }
                        Text(
                            text = "/$currentPath",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    } else if (errorMsg != null) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        val visibleEntries = entries.filter {
                            it.isDirectory && !it.displayName.equals("media", ignoreCase = true) ||
                                it.displayName.endsWith(".md", ignoreCase = true) ||
                                it.displayName.endsWith(".markdown", ignoreCase = true)
                        }
                        if (visibleEntries.isEmpty()) {
                            Text(
                                text = "当前目录下暂无可导入的目录或 Markdown 笔记。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                visibleEntries.forEach { entry ->
                                    val isThisImporting = importingPath == entry.relativePath
                                    Surface(
                                        onClick = {
                                            if (importingPath != null) return@Surface
                                            if (entry.isDirectory) {
                                                currentPath = entry.relativePath
                                            } else {
                                                val cfg = selectedConfig ?: return@Surface
                                                importingPath = entry.relativePath
                                                errorMsg = null
                                                scope.launch {
                                                    val res = syncManager.downloadAndImportNote(
                                                        config = cfg,
                                                        remoteMdPath = entry.relativePath,
                                                        targetNotebookId = targetNotebookId
                                                    )
                                                    importingPath = null
                                                    res.onSuccess { doc ->
                                                        onImported(doc)
                                                        onDismiss()
                                                    }.onFailure { err ->
                                                        errorMsg = err.localizedMessage ?: "导入失败"
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (entry.isDirectory) MistIcons.Book else MistIcons.CloudDownload,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!entry.isDirectory && entry.contentLength > 0L) {
                                                    val kb = (entry.contentLength / 1024.0).coerceAtLeast(0.1)
                                                    Text(
                                                        text = "%.1f KB · 点击下载导入".format(kb),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            if (isThisImporting) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (enabledConfigs.isEmpty()) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenWebDavSettings()
                }) { Text("前往配置") }
            }
        },
        dismissButton = {
            TextButton(enabled = importingPath == null, onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun SyncOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected && enabled) 1.2.dp else 0.8.dp,
            color = if (selected && enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
