package com.mistdream.mistnote.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mistdream.mistnote.data.NoteMeta
import com.mistdream.mistnote.data.NoteTag
import com.mistdream.mistnote.ui.icons.MistIcons
import com.mistdream.mistnote.ui.theme.MistMotion

val TAG_COLOR_SWATCHES = listOf(
    0xFF3B64B0L,
    0xFFC62828L,
    0xFF2E7D32L,
    0xFFEF6C00L,
    0xFF6A1B9AL,
    0xFF00838FL,
    0xFFAD1457L,
    0xFF455A64L
)

/**
 * Parses a `#RGB`, `#RRGGBB`, or `#AARRGGBB` hex string (with or without leading `#`) into ARGB Long.
 */
fun parseHexColorArgb(raw: String): Long? {
    val clean = raw.trim().removePrefix("#").uppercase()
    if (clean.isEmpty() || !clean.all { it in '0'..'9' || it in 'A'..'F' }) return null
    return when (clean.length) {
        3 -> {
            val r = clean[0].toString().repeat(2)
            val g = clean[1].toString().repeat(2)
            val b = clean[2].toString().repeat(2)
            ("FF$r$g$b").toLongOrNull(16)
        }
        6 -> ("FF$clean").toLongOrNull(16)
        8 -> clean.toLongOrNull(16)
        else -> null
    }
}

/**
 * Formats an ARGB Long color into uppercase `#RRGGBB` (or `#AARRGGBB` when translucent).
 */
fun formatHexColor(argb: Long): String {
    val alpha = (argb ushr 24) and 0xFFL
    return if (alpha == 0xFFL) {
        "#%06X".format(argb and 0xFFFFFFL)
    } else {
        "#%08X".format(argb and 0xFFFFFFFFL)
    }
}

/**
 * Reusable preset swatches + hex color input picker shared across Tag Management and Note Tag Drawer.
 */
@Composable
fun TagColorPickerSection(
    selectedColorArgb: Long,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var hexInput by remember { mutableStateOf(formatHexColor(selectedColorArgb)) }

    LaunchedEffect(selectedColorArgb) {
        if (parseHexColorArgb(hexInput) != selectedColorArgb) {
            hexInput = formatHexColor(selectedColorArgb)
        }
    }

    val parsedHex = parseHexColorArgb(hexInput)
    val isHexInvalid = hexInput.isNotBlank() && parsedHex == null

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TAG_COLOR_SWATCHES.forEach { argb ->
                val selected = selectedColorArgb == argb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.6.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(argb) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(parsedHex ?: selectedColorArgb))
                    .border(
                        width = 1.6.dp,
                        color = if (isHexInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val filtered = raw.filter { it == '#' || it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.take(9)
                    hexInput = filtered
                    parseHexColorArgb(filtered)?.let(onColorSelected)
                },
                label = { Text("十六进制取色 (#RRGGBB)", fontSize = 12.sp) },
                placeholder = { Text("#3B64B0", fontFamily = FontFamily.Monospace) },
                isError = isHexInvalid,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManagementScreen(
    globalTags: List<NoteTag>,
    notes: List<NoteMeta>,
    hasGlobalBackground: Boolean,
    onCreateTag: (name: String, colorArgb: Long) -> Unit,
    onUpdateTag: (tagId: String, newName: String, newColorArgb: Long) -> Unit,
    onDeleteTag: (tagId: String) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()

    var newTagName by remember { mutableStateOf("") }
    var newTagColor by remember { mutableLongStateOf(TAG_COLOR_SWATCHES.first()) }
    var editingTag by remember { mutableStateOf<NoteTag?>(null) }
    var deletingTag by remember { mutableStateOf<NoteTag?>(null) }

    val scrollScrimProgress by remember {
        derivedStateOf {
            val collapseFrac = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
            val listFrac = if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 96f).coerceIn(0f, 1f)
            }
            maxOf(collapseFrac, listFrac)
        }
    }
    val restingMaskAlpha = if (hasGlobalBackground) 0.24f else 0f
    val animatedTopMaskAlpha by animateFloatAsState(
        targetValue = restingMaskAlpha + (0.95f - restingMaskAlpha) * scrollScrimProgress,
        animationSpec = MistMotion.snappySpring(),
        label = "tagMgmtTopMaskAlpha"
    )

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            LargeTopAppBar(
                title = { Text("全局标签管理", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(MistIcons.ArrowBack, contentDescription = "返回设置")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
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
                    bottom = innerPadding.calculateBottomPadding() + 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            // Create New Global Tag Card
            item(key = "create_tag_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("预创建全局标签", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = newTagName,
                                onValueChange = { newTagName = it },
                                placeholder = { Text("输入新标签名称…") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newTagName.isNotBlank()) {
                                        onCreateTag(newTagName.trim(), newTagColor)
                                        newTagName = ""
                                    }
                                },
                                enabled = newTagName.isNotBlank(),
                                shape = CircleShape
                            ) {
                                Icon(MistIcons.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("创建")
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        TagColorPickerSection(
                            selectedColorArgb = newTagColor,
                            onColorSelected = { newTagColor = it }
                        )
                    }
                }
            }

            if (globalTags.isEmpty()) {
                item(key = "empty_tags") {
                    Text(
                        text = "暂无全局标签，可在上方预先创建或在任意笔记内随手新建。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            }

            items(globalTags, key = { it.id }) { tag ->
                val usedCount = notes.count { tag.id in it.tagIds }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = MistMotion.smoothSpring(),
                            placementSpec = MistMotion.smoothSpring()
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(tag.colorArgb))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tag.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "已关联 $usedCount 篇笔记",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editingTag = tag }) {
                            Icon(MistIcons.Edit, contentDescription = "重命名或改色", modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = { deletingTag = tag }) {
                            Icon(MistIcons.Delete, contentDescription = "删除标签", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }

            // Feathered MD-tinted top mask matching SettingsScreen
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

    // Rename / Recolor Dialog
    editingTag?.let { target ->
        var editName by remember(target) { mutableStateOf(target.name) }
        var editColor by remember(target) { mutableLongStateOf(target.colorArgb) }
        AlertDialog(
            onDismissRequest = { editingTag = null },
            title = { Text("编辑全局标签") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("标签名称") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    TagColorPickerSection(
                        selectedColorArgb = editColor,
                        onColorSelected = { editColor = it }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = editName.isNotBlank(),
                    onClick = {
                        onUpdateTag(target.id, editName.trim(), editColor)
                        editingTag = null
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingTag = null }) { Text("取消") }
            }
        )
    }

    // Delete Tag Confirmation Dialog (synchronously cleans note associations!)
    deletingTag?.let { target ->
        val refCount = notes.count { target.id in it.tagIds }
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            title = { Text("删除标签「${target.name}」？") },
            text = {
                Text(
                    if (refCount > 0) {
                        "该标签当前关联了 $refCount 篇笔记，删除后将自动从所有关联笔记中移除此标签（笔记本身不会被删除）。"
                    } else {
                        "确定从全局标签库中移除此标签吗？"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTag(target.id)
                    deletingTag = null
                }) {
                    Text("确认删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTag = null }) { Text("取消") }
            }
        )
    }
}
