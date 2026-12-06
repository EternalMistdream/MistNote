package com.mistdream.mistnote.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.data.webdav.ConflictContext
import com.mistdream.mistnote.data.webdav.HunkChoice
import com.mistdream.mistnote.data.webdav.MarkdownDiff3Engine
import com.mistdream.mistnote.data.webdav.MergeSegment
import com.mistdream.mistnote.data.webdav.WebDavSyncManager
import com.mistdream.mistnote.ui.icons.MistIcons
import kotlinx.coroutines.launch

/**
 * Full-screen Material 3 Block-Level Conflict Merge Screen (VS Code Merge style).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictMergeScreen(
    noteId: String,
    syncManager: WebDavSyncManager,
    hasGlobalBackground: Boolean,
    onResolved: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val scope = rememberCoroutineScope()

    var context by remember(noteId) { mutableStateOf<ConflictContext?>(null) }
    var loaded by remember(noteId) { mutableStateOf(false) }
    val choices = remember(noteId) { mutableStateMapOf<Int, HunkChoice>() }
    val expandedCleanIds = remember(noteId) { mutableStateMapOf<Int, Boolean>() }
    var merging by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(noteId) {
        context = syncManager.getConflictContext(noteId)
        loaded = true
    }

    val ctx = context
    val conflictSegments = remember(ctx) {
        ctx?.mergeResult?.segments?.filterIsInstance<MergeSegment.Conflict>().orEmpty()
    }
    val totalConflicts = conflictSegments.size
    val resolvedCount = conflictSegments.count { it.id in choices }
    val allResolved = totalConflicts == 0 || resolvedCount == totalConflicts

    Scaffold(
        containerColor = if (hasGlobalBackground) {
            MaterialTheme.colorScheme.background.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.background
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "块级冲突合并",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (ctx != null) "${ctx.title} · 已解决 $resolvedCount / $totalConflicts" else "加载中…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MistIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        bottomBar = {
            if (ctx != null) {
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (errorMsg != null) {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                enabled = !merging && conflictSegments.isNotEmpty(),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                onClick = {
                                    conflictSegments.forEach { choices[it.id] = HunkChoice.KEEP_LOCAL }
                                }
                            ) {
                                Text("全选本地", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                enabled = !merging && conflictSegments.isNotEmpty(),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                onClick = {
                                    conflictSegments.forEach { choices[it.id] = HunkChoice.KEEP_REMOTE }
                                }
                            ) {
                                Text("全选云端", style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                enabled = !merging && allResolved,
                                shape = CircleShape,
                                onClick = {
                                    merging = true
                                    errorMsg = null
                                    scope.launch {
                                        val resolvedText = MarkdownDiff3Engine.resolveSegments(
                                            ctx.mergeResult.segments,
                                            choices.toMap()
                                        )
                                        val res = syncManager.resolveConflictAdvanced(noteId, resolvedText)
                                        merging = false
                                        if (res.success) {
                                            onResolved(res.message)
                                        } else {
                                            errorMsg = res.message
                                        }
                                    }
                                }
                            ) {
                                if (merging) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(if (merging) "同步中…" else "完成合并并同步")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        when {
            !loaded -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            ctx == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("未找到该笔记的冲突上下文", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onNavigateBack) { Text("返回") }
                    }
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(ctx.mergeResult.segments) { idx, seg ->
                        when (seg) {
                            is MergeSegment.Clean -> {
                                val expanded = expandedCleanIds[idx] ?: (seg.lines.size <= 4)
                                CleanContextSegmentCard(
                                    lines = seg.lines,
                                    expanded = expanded,
                                    onToggleExpand = { expandedCleanIds[idx] = !expanded }
                                )
                            }
                            is MergeSegment.Conflict -> {
                                ConflictHunkCard(
                                    conflict = seg,
                                    selectedChoice = choices[seg.id],
                                    onSelectChoice = { choices[seg.id] = it }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanContextSegmentCard(
    lines: List<String>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    if (lines.isEmpty()) return
    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "无冲突上下文（${lines.size} 行）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (expanded) "收起" else "展开",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = lines.joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ConflictHunkCard(
    conflict: MergeSegment.Conflict,
    selectedChoice: HunkChoice?,
    onSelectChoice: (HunkChoice) -> Unit
) {
    val accentBorder = if (selectedChoice != null) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        Color(0xFFE65100).copy(alpha = 0.75f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.5.dp, accentBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (selectedChoice != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color(0xFFE65100).copy(alpha = 0.16f)
                    }
                ) {
                    Text(
                        text = if (selectedChoice != null) "冲突块 #${conflict.id} · 已选" else "冲突块 #${conflict.id} · 待选择",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selectedChoice != null) MaterialTheme.colorScheme.primary else Color(0xFFE65100),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Local version block (Current)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "本地修改 (Current)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = conflict.localLines.joinToString("\n").ifEmpty { "（此段已删除）" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Remote version block (Incoming)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "云端修改 (Incoming)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = conflict.remoteLines.joinToString("\n").ifEmpty { "（此段已删除）" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // 3 Choice Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                HunkChoicePill(
                    label = "采用本地",
                    selected = selectedChoice == HunkChoice.KEEP_LOCAL,
                    onClick = { onSelectChoice(HunkChoice.KEEP_LOCAL) },
                    modifier = Modifier.weight(1f)
                )
                HunkChoicePill(
                    label = "采用云端",
                    selected = selectedChoice == HunkChoice.KEEP_REMOTE,
                    onClick = { onSelectChoice(HunkChoice.KEEP_REMOTE) },
                    modifier = Modifier.weight(1f)
                )
                HunkChoicePill(
                    label = "保留双方",
                    selected = selectedChoice == HunkChoice.KEEP_BOTH,
                    onClick = { onSelectChoice(HunkChoice.KEEP_BOTH) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HunkChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
