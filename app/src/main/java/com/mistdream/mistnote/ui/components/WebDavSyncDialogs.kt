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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteSyncUiState
import com.mistdream.mistnote.data.Notebook
import com.mistdream.mistnote.data.SyncStatusKind
import com.mistdream.mistnote.data.WebDavConfig
import com.mistdream.mistnote.data.webdav.SimpleConflictChoice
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
        SyncStatusKind.CONFLICT -> {
            Icon(
                imageVector = MistIcons.CloudError,
                contentDescription = syncState.message ?: "存在冲突",
                tint = Color(0xFFE65100),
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
    isLegacyNestedLayout: Boolean = false,
    onMigrateToFlatLayout: (() -> Unit)? = null,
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
                    text = "开启分册同步后，该分册将作为独立 VCS 仓库进行双向同步，下属所有笔记自动跟随此账号同步。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SyncOptionRow(
                    title = "不上传（默认）",
                    subtitle = "仅保存在本地，不参与自动云同步",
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

                if (notebook.webDavConfigId != null && selectedId == notebook.webDavConfigId && isLegacyNestedLayout && onMigrateToFlatLayout != null) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "当前云端使用旧版嵌套目录（每篇笔记独立子文件夹），可一键升级为平铺 .md + 共享 media/ 目录并自动去重图片。建议先升级其他设备的 MistNote。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onMigrateToFlatLayout()
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("升级云端为平铺目录", fontWeight = FontWeight.Bold)
                            }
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
 * Dialog shown when user clicks "立即同步 / 手动上传" on a note in an unbound Notebook.
 */
@Composable
fun ManualSyncTargetDialog(
    noteTitle: String,
    notebookName: String,
    configs: List<WebDavConfig>,
    onConfirmUpload: (configId: String, bindNotebook: Boolean) -> Unit,
    onOpenWebDavSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val enabledConfigs = remember(configs) { configs.filter { it.enabled } }
    var selectedId by remember(enabledConfigs) { mutableStateOf(enabledConfigs.firstOrNull()?.id) }
    var bindNotebook by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择 WebDAV 上传目标") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "所属分册「$notebookName」尚未绑定同步账号，可为「${noteTitle.ifBlank { "未命名笔记" }}」临时上传一次，或顺便绑定分册：",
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
                        Checkbox(checked = bindNotebook, onCheckedChange = { bindNotebook = it })
                        Spacer(Modifier.width(4.dp))
                        Text("同时将所属分册「$notebookName」绑定到此账号", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            if (enabledConfigs.isNotEmpty() && selectedId != null) {
                TextButton(onClick = {
                    onConfirmUpload(selectedId!!, bindNotebook)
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
 * S8: Dialog shown when user taps the red "未同步" badge on a note whose cloud file returned 404.
 */
@Composable
fun CloudMissingActionDialog(
    note: NoteMeta,
    onReuploadRestore: () -> Unit,
    onConfirmDeleteLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDeleteStep by remember(note.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (confirmDeleteStep) "确认删除本地笔记？" else "云端文件已不存在"
            )
        },
        text = {
            Text(
                text = if (confirmDeleteStep) {
                    "确定要彻底删除本地笔记「${note.title}」吗？此操作无法撤销。"
                } else {
                    "上次同步的云端文件已被删除或移动，本地正文与图片已完整保留并置顶，请选择处理方式："
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            if (confirmDeleteStep) {
                TextButton(onClick = {
                    onDismiss()
                    onConfirmDeleteLocal()
                }) {
                    Text("确认删除本地", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = {
                    onDismiss()
                    onReuploadRestore()
                }) {
                    Text("重新上传恢复", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (confirmDeleteStep) {
                TextButton(onClick = { confirmDeleteStep = false }) { Text("返回") }
            } else {
                Row {
                    TextButton(onClick = { confirmDeleteStep = true }) {
                        Text("删除本地", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
            }
        }
    )
}

/**
 * S6 (Simple mode): 3-choice conflict resolution dialog.
 */
@Composable
fun SimpleConflictResolutionDialog(
    note: NoteMeta,
    onResolve: (SimpleConflictChoice) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(note.id) { mutableStateOf(SimpleConflictChoice.KEEP_BOTH_COPY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解决同步冲突") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "笔记「${note.title}」在本地与云端修改了同一段落（可在 WebDAV 设置中开启「高级块级冲突合并」进行逐块对比）。请选择处理方式：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SyncOptionRow(
                    title = "均保留（推荐）",
                    subtitle = "新建一篇「[冲突] ${note.title}」保留本地版本，当前笔记采用云端版本",
                    selected = selected == SimpleConflictChoice.KEEP_BOTH_COPY,
                    enabled = true,
                    onClick = { selected = SimpleConflictChoice.KEEP_BOTH_COPY }
                )
                SyncOptionRow(
                    title = "保留本地（覆盖云端）",
                    subtitle = "先备份历史快照，再用本地内容覆盖云端",
                    selected = selected == SimpleConflictChoice.KEEP_LOCAL,
                    enabled = true,
                    onClick = { selected = SimpleConflictChoice.KEEP_LOCAL }
                )
                SyncOptionRow(
                    title = "采用云端（覆盖本地）",
                    subtitle = "先备份本地进历史快照，再覆盖为云端版本",
                    selected = selected == SimpleConflictChoice.USE_REMOTE,
                    enabled = true,
                    onClick = { selected = SimpleConflictChoice.USE_REMOTE }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onResolve(selected)
            }) {
                Text("确认处理", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

enum class DuplicateImportAction {
    IMPORT_AS_NEW,
    VCS_MERGE_WITH_EXISTING,
    BACKUP_AND_OVERWRITE
}

/**
 * S12: Dialog shown when an external import (.md / .zip / WebDAV download) matches an existing title in the target notebook.
 */
@Composable
fun DuplicateImportConflictDialog(
    incomingTitle: String,
    notebookName: String,
    onAction: (DuplicateImportAction) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(incomingTitle) { mutableStateOf(DuplicateImportAction.IMPORT_AS_NEW) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分册内已存在同名笔记") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "目标分册「$notebookName」中已有一篇名为「$incomingTitle」的笔记，请选择导入方式：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SyncOptionRow(
                    title = "作为新笔记导入（推荐）",
                    subtitle = "签发全新 UUID，与原笔记完全独立隔离、互不覆盖",
                    selected = selected == DuplicateImportAction.IMPORT_AS_NEW,
                    enabled = true,
                    onClick = { selected = DuplicateImportAction.IMPORT_AS_NEW }
                )
                SyncOptionRow(
                    title = "与已有笔记 VCS 对比合并",
                    subtitle = "先备份原笔记进历史快照，再进入对比合并流程",
                    selected = selected == DuplicateImportAction.VCS_MERGE_WITH_EXISTING,
                    enabled = true,
                    onClick = { selected = DuplicateImportAction.VCS_MERGE_WITH_EXISTING }
                )
                SyncOptionRow(
                    title = "备份历史快照后覆盖",
                    subtitle = "将原版存入最近 10 次历史快照，再用导入内容覆盖",
                    selected = selected == DuplicateImportAction.BACKUP_AND_OVERWRITE,
                    enabled = true,
                    onClick = { selected = DuplicateImportAction.BACKUP_AND_OVERWRITE }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onAction(selected)
            }) {
                Text("继续", fontWeight = FontWeight.Bold)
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
    targetNotebookName: String,
    syncManager: WebDavSyncManager,
    onDownloadedCandidate: (title: String, bodyMarkdown: String) -> Unit,
    onImportedNotebook: (Notebook) -> Unit = {},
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
                        val hasNotebookManifest = entries.any {
                            !it.isDirectory && it.displayName == WebDavSyncManager.MANIFEST_FILE_NAME
                        }
                        if (hasNotebookManifest && selectedConfig != null) {
                            OutlinedButton(
                                enabled = importingPath == null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val cfg = selectedConfig ?: return@OutlinedButton
                                    importingPath = currentPath
                                    errorMsg = null
                                    scope.launch {
                                        val res = syncManager.importRemoteNotebookRepo(cfg, currentPath)
                                        importingPath = null
                                        res.onSuccess { nb ->
                                            onDismiss()
                                            onImportedNotebook(nb)
                                        }.onFailure { err ->
                                            errorMsg = err.localizedMessage ?: "导入分册失败"
                                        }
                                    }
                                }
                            ) {
                                Icon(MistIcons.Book, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (importingPath == currentPath) "正在导入整本分册…" else "导入整本分册（含封面与全部笔记）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        val visibleEntries = entries.filter {
                            (it.isDirectory && !it.displayName.equals("media", ignoreCase = true) && !it.displayName.startsWith(".")) ||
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
                                                    val res = syncManager.downloadWebDavImportCandidate(
                                                        config = cfg,
                                                        remoteMdPath = entry.relativePath
                                                    )
                                                    importingPath = null
                                                    res.onSuccess { (title, body) ->
                                                        onDismiss()
                                                        onDownloadedCandidate(title, body)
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
