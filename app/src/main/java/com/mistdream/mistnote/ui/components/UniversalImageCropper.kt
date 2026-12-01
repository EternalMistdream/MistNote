package com.mistdream.mistnote.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.data.CropTargetCategory
import com.mistdream.mistnote.data.MistNoteRepository
import com.mistdream.mistnote.ui.icons.MistIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PendingCropRequest(
    val sourceUri: Uri,
    val category: CropTargetCategory,
    val startInCropMode: Boolean = true,
    val onCroppedSaved: (String) -> Unit,
    val onCleanup: (() -> Unit)? = null
)

private enum class DragHandleMode {
    NONE,
    MOVE_CENTER,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

private data class RatioPreset(
    val label: String,
    val ratioWh: Float? // null = Free form
)

/**
 * Universal Interactive Image Cropper:
 * Mandatory pre-save stage for Notebook Covers, Global Wallpaper Background, and Note Images.
 * Supports free-form dragging or target-container locked aspect ratios + 90-degree rotation + EXIF auto-fix.
 */
@Composable
fun UniversalImageCropperOverlay(
    request: PendingCropRequest?,
    repository: MistNoteRepository,
    onDismiss: () -> Unit
) {
    if (request == null) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var baseBitmap by remember(request.sourceUri) { mutableStateOf<Bitmap?>(null) }
    var extraRotationDeg by remember(request.sourceUri) { mutableIntStateOf(0) }
    var isCropping by remember(request.sourceUri, request.startInCropMode) { mutableStateOf(request.startInCropMode) }
    var isExporting by remember { mutableStateOf(false) }

    val presets = remember(request.category) {
        when (request.category) {
            CropTargetCategory.NOTEBOOK_COVER -> listOf(
                RatioPreset("书封比例 3:4", 0.74f),
                RatioPreset("自由裁切", null),
                RatioPreset("正方 1:1", 1.0f)
            )
            CropTargetCategory.GLOBAL_BACKGROUND -> listOf(
                RatioPreset("屏幕比例 9:20", 0.46f),
                RatioPreset("自由裁切", null),
                RatioPreset("竖屏 9:16", 0.5625f)
            )
            CropTargetCategory.NOTE_INLINE_IMAGE -> listOf(
                RatioPreset("自由裁切", null),
                RatioPreset("横图 16:9", 16f / 9f),
                RatioPreset("标准 4:3", 4f / 3f),
                RatioPreset("正方 1:1", 1.0f)
            )
        }
    }

    var selectedPresetIdx by remember(request.category) { mutableIntStateOf(0) }
    val activeRatio = presets[selectedPresetIdx].ratioWh

    // Normalized crop rect in [0f..1f] image coordinates
    var normLeft by remember(request.sourceUri) { mutableStateOf(0.08f) }
    var normTop by remember(request.sourceUri) { mutableStateOf(0.08f) }
    var normRight by remember(request.sourceUri) { mutableStateOf(0.92f) }
    var normBottom by remember(request.sourceUri) { mutableStateOf(0.92f) }

    LaunchedEffect(request.sourceUri) {
        baseBitmap = loadExifCorrectedBitmap(context, request.sourceUri, maxEdge = 2160)
    }

    val displayBitmap = remember(baseBitmap, extraRotationDeg) {
        val src = baseBitmap ?: return@remember null
        if (extraRotationDeg % 360 == 0) {
            src
        } else {
            val m = Matrix().apply { postRotate(extraRotationDeg.toFloat()) }
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        }
    }

    // Re-fit crop box cleanly whenever preset ratio or rotation changes
    LaunchedEffect(displayBitmap, activeRatio) {
        val bmp = displayBitmap ?: return@LaunchedEffect
        if (activeRatio == null) {
            normLeft = 0.08f; normTop = 0.08f; normRight = 0.92f; normBottom = 0.92f
        } else {
            val imgRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            val relativeWh = activeRatio / imgRatio
            if (relativeWh <= 1f) {
                val h = 0.84f
                val w = (h * relativeWh).coerceIn(0.15f, 0.92f)
                normLeft = (1f - w) * 0.5f
                normRight = normLeft + w
                normTop = (1f - h) * 0.5f
                normBottom = normTop + h
            } else {
                val w = 0.86f
                val h = (w / relativeWh).coerceIn(0.15f, 0.92f)
                normLeft = (1f - w) * 0.5f
                normRight = normLeft + w
                normTop = (1f - h) * 0.5f
                normBottom = normTop + h
            }
        }
    }

    fun dismissAndCleanup() {
        request.onCleanup?.invoke()
        onDismiss()
    }

    BackHandler {
        if (!isExporting) dismissAndCleanup()
    }

    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var dragMode by remember { mutableStateOf(DragHandleMode.NONE) }

    val cropperBackdrop = lerp(Color(0xFF0E1014), MaterialTheme.colorScheme.primary, 0.08f)
    val cropperBarColor = lerp(Color(0xFF181B22), MaterialTheme.colorScheme.primary, 0.14f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90f)
            .background(cropperBackdrop)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (!isExporting) dismissAndCleanup() },
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White.copy(alpha = 0.12f), CircleShape)
                ) {
                    Icon(MistIcons.Close, contentDescription = "取消裁切", tint = Color.White, modifier = Modifier.size(20.dp))
                }

                Spacer(Modifier.width(12.dp))

                Text(
                    text = when {
                        !isCropping && request.category == CropTargetCategory.NOTE_INLINE_IMAGE -> "确认插入图片"
                        request.category == CropTargetCategory.NOTEBOOK_COVER -> "裁切分册封面"
                        request.category == CropTargetCategory.GLOBAL_BACKGROUND -> "裁切全局背景"
                        else -> "裁切插入图片"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )

                if (!isCropping) {
                    OutlinedButton(
                        onClick = { isCropping = true },
                        enabled = !isExporting && displayBitmap != null,
                        shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text("裁切", color = Color.White, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.width(8.dp))
                } else {
                    IconButton(
                        onClick = { extraRotationDeg = (extraRotationDeg + 90) % 360 },
                        enabled = !isExporting && displayBitmap != null
                    ) {
                        Icon(MistIcons.RotateRight, contentDescription = "旋转 90°", tint = Color.White)
                    }
                    Spacer(Modifier.width(6.dp))
                }

                Button(
                    onClick = {
                        val bmp = displayBitmap ?: return@Button
                        isExporting = true
                        scope.launch {
                            val resultBitmap = if (!isCropping) {
                                bmp
                            } else {
                                val x = (normLeft * bmp.width).roundToInt().coerceIn(0, bmp.width - 1)
                                val y = (normTop * bmp.height).roundToInt().coerceIn(0, bmp.height - 1)
                                val w = ((normRight - normLeft) * bmp.width).roundToInt().coerceIn(1, bmp.width - x)
                                val h = ((normBottom - normTop) * bmp.height).roundToInt().coerceIn(1, bmp.height - y)
                                withContext(Dispatchers.Default) {
                                    Bitmap.createBitmap(bmp, x, y, w, h)
                                }
                            }
                            val savedPath = repository.saveCroppedBitmap(resultBitmap, request.category)
                            isExporting = false
                            if (savedPath != null) {
                                request.onCroppedSaved(savedPath)
                            }
                            dismissAndCleanup()
                        }
                    },
                    enabled = !isExporting && displayBitmap != null,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Icon(MistIcons.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isCropping) "确认裁切" else "确认插入", maxLines = 1, softWrap = false)
                }
            }

            // Interactive Viewport: direct uncropped preview by default when !isCropping; full cropper when isCropping
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .onSizeChanged { stageSize = it },
                contentAlignment = Alignment.Center
            ) {
                val bmp = displayBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = Color.White)
                } else if (!isCropping) {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "待插入图片预览",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (stageSize.width > 0 && stageSize.height > 0) {
                    val imgAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                    val stageAspect = stageSize.width.toFloat() / stageSize.height.toFloat().coerceAtLeast(1f)
                    val drawnW: Float
                    val drawnH: Float
                    if (imgAspect > stageAspect) {
                        drawnW = stageSize.width.toFloat()
                        drawnH = drawnW / imgAspect
                    } else {
                        drawnH = stageSize.height.toFloat()
                        drawnW = drawnH * imgAspect
                    }
                    val imgLeft = (stageSize.width - drawnW) * 0.5f
                    val imgTop = (stageSize.height - drawnH) * 0.5f
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(bmp, drawnW, drawnH, activeRatio) {
                                detectDragGestures(
                                    onDragStart = { startPos ->
                                        val cL = imgLeft + normLeft * drawnW
                                        val cT = imgTop + normTop * drawnH
                                        val cR = imgLeft + normRight * drawnW
                                        val cB = imgTop + normBottom * drawnH
                                        val touchR = 38.dp.toPx()

                                        dragMode = when {
                                            (startPos - Offset(cL, cT)).getDistance() <= touchR -> DragHandleMode.TOP_LEFT
                                            (startPos - Offset(cR, cT)).getDistance() <= touchR -> DragHandleMode.TOP_RIGHT
                                            (startPos - Offset(cL, cB)).getDistance() <= touchR -> DragHandleMode.BOTTOM_LEFT
                                            (startPos - Offset(cR, cB)).getDistance() <= touchR -> DragHandleMode.BOTTOM_RIGHT
                                            Rect(cL, cT, cR, cB).contains(startPos) -> DragHandleMode.MOVE_CENTER
                                            else -> DragHandleMode.NONE
                                        }
                                    },
                                    onDragEnd = { dragMode = DragHandleMode.NONE },
                                    onDragCancel = { dragMode = DragHandleMode.NONE },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (drawnW <= 1f || drawnH <= 1f) return@detectDragGestures
                                        val dx = dragAmount.x / drawnW
                                        val dy = dragAmount.y / drawnH
                                        val minSpan = 0.12f

                                        when (dragMode) {
                                            DragHandleMode.MOVE_CENTER -> {
                                                val w = normRight - normLeft
                                                val h = normBottom - normTop
                                                val nl = (normLeft + dx).coerceIn(0f, 1f - w)
                                                val nt = (normTop + dy).coerceIn(0f, 1f - h)
                                                normLeft = nl
                                                normRight = nl + w
                                                normTop = nt
                                                normBottom = nt + h
                                            }
                                            DragHandleMode.BOTTOM_RIGHT -> {
                                                var nr = (normRight + dx).coerceIn(normLeft + minSpan, 1f)
                                                var nb = (normBottom + dy).coerceIn(normTop + minSpan, 1f)
                                                if (activeRatio != null) {
                                                    val relRatio = activeRatio / imgAspect
                                                    nb = (normTop + (nr - normLeft) / relRatio).coerceAtMost(1f)
                                                    nr = (normLeft + (nb - normTop) * relRatio).coerceAtMost(1f)
                                                }
                                                normRight = nr; normBottom = nb
                                            }
                                            DragHandleMode.TOP_LEFT -> {
                                                var nl = (normLeft + dx).coerceIn(0f, normRight - minSpan)
                                                var nt = (normTop + dy).coerceIn(0f, normBottom - minSpan)
                                                if (activeRatio != null) {
                                                    val relRatio = activeRatio / imgAspect
                                                    nt = (normBottom - (normRight - nl) / relRatio).coerceAtLeast(0f)
                                                    nl = (normRight - (normBottom - nt) * relRatio).coerceAtLeast(0f)
                                                }
                                                normLeft = nl; normTop = nt
                                            }
                                            DragHandleMode.TOP_RIGHT -> {
                                                var nr = (normRight + dx).coerceIn(normLeft + minSpan, 1f)
                                                var nt = (normTop + dy).coerceIn(0f, normBottom - minSpan)
                                                if (activeRatio != null) {
                                                    val relRatio = activeRatio / imgAspect
                                                    nt = (normBottom - (nr - normLeft) / relRatio).coerceAtLeast(0f)
                                                    nr = (normLeft + (normBottom - nt) * relRatio).coerceAtMost(1f)
                                                }
                                                normRight = nr; normTop = nt
                                            }
                                            DragHandleMode.BOTTOM_LEFT -> {
                                                var nl = (normLeft + dx).coerceIn(0f, normRight - minSpan)
                                                var nb = (normBottom + dy).coerceIn(normTop + minSpan, 1f)
                                                if (activeRatio != null) {
                                                    val relRatio = activeRatio / imgAspect
                                                    nb = (normTop + (normRight - nl) / relRatio).coerceAtMost(1f)
                                                    nl = (normRight - (nb - normTop) * relRatio).coerceAtLeast(0f)
                                                }
                                                normLeft = nl; normBottom = nb
                                            }
                                            DragHandleMode.NONE -> Unit
                                        }
                                    }
                                )
                            }
                    ) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
                            dstSize = IntSize(drawnW.roundToInt(), drawnH.roundToInt())
                        )

                        val cL = imgLeft + normLeft * drawnW
                        val cT = imgTop + normTop * drawnH
                        val cR = imgLeft + normRight * drawnW
                        val cB = imgTop + normBottom * drawnH
                        val cropRect = Rect(cL, cT, cR, cB)

                        // Dim outside crop area
                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(imgLeft, imgTop, imgLeft + drawnW, imgTop + drawnH))
                            addRect(cropRect)
                        }
                        drawPath(maskPath, Color.Black.copy(alpha = 0.58f))

                        // Crop border & rule-of-thirds grid
                        drawRect(
                            color = Color.White,
                            topLeft = cropRect.topLeft,
                            size = cropRect.size,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        val thirdW = cropRect.width / 3f
                        val thirdH = cropRect.height / 3f
                        for (k in 1..2) {
                            drawLine(
                                Color.White.copy(alpha = 0.35f),
                                Offset(cL + thirdW * k, cT),
                                Offset(cL + thirdW * k, cB),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                Color.White.copy(alpha = 0.35f),
                                Offset(cL, cT + thirdH * k),
                                Offset(cR, cT + thirdH * k),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // 4 Corner L-brackets
                        val handleLen = min(22.dp.toPx(), min(cropRect.width, cropRect.height) * 0.35f)
                        val hw = 4.dp.toPx()
                        // Top-left
                        drawLine(Color.White, Offset(cL, cT), Offset(cL + handleLen, cT), hw, StrokeCap.Round)
                        drawLine(Color.White, Offset(cL, cT), Offset(cL, cT + handleLen), hw, StrokeCap.Round)
                        // Top-right
                        drawLine(Color.White, Offset(cR, cT), Offset(cR - handleLen, cT), hw, StrokeCap.Round)
                        drawLine(Color.White, Offset(cR, cT), Offset(cR, cT + handleLen), hw, StrokeCap.Round)
                        // Bottom-left
                        drawLine(Color.White, Offset(cL, cB), Offset(cL + handleLen, cB), hw, StrokeCap.Round)
                        drawLine(Color.White, Offset(cL, cB), Offset(cL, cB - handleLen), hw, StrokeCap.Round)
                        // Bottom-right
                        drawLine(Color.White, Offset(cR, cB), Offset(cR - handleLen, cB), hw, StrokeCap.Round)
                        drawLine(Color.White, Offset(cR, cB), Offset(cR, cB - handleLen), hw, StrokeCap.Round)
                    }
                }
            }

            // Bottom Strip: subtle hint in confirm mode, aspect ratio presets in crop mode
            Surface(
                color = cropperBarColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (!isCropping) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "默认直接插入完整原图 · 如需裁剪可点击右上角「裁切」",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        presets.forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = selectedPresetIdx == idx,
                                onClick = { selectedPresetIdx = idx },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    labelColor = Color.White.copy(alpha = 0.85f),
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun loadExifCorrectedBitmap(
    context: Context,
    uri: Uri,
    maxEdge: Int
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdge) {
            sample *= 2
        }

        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return@withContext null

        val orientation = readJpegExifOrientation(rawBytes)
        val matrix = Matrix()
        when (orientation) {
            3 -> matrix.postRotate(180f)
            6 -> matrix.postRotate(90f)
            8 -> matrix.postRotate(270f)
            2 -> matrix.preScale(-1f, 1f)
            4 -> matrix.preScale(1f, -1f)
        }
        if (matrix.isIdentity) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * Lightweight zero-dependency JPEG EXIF Orientation tag (0x0112) reader.
 */
private fun readJpegExifOrientation(bytes: ByteArray): Int {
    if (bytes.size < 14 || (bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8) {
        return 1
    }
    var offset = 2
    while (offset + 4 < bytes.size) {
        if ((bytes[offset].toInt() and 0xFF) != 0xFF) break
        val marker = bytes[offset + 1].toInt() and 0xFF
        if (marker == 0xDA || marker == 0xD9) break
        val segLen = ((bytes[offset + 2].toInt() and 0xFF) shl 8) or (bytes[offset + 3].toInt() and 0xFF)
        if (segLen < 2 || offset + 2 + segLen > bytes.size) break

        if (marker == 0xE1 && segLen >= 14) {
            val exifStart = offset + 4
            if (bytes[exifStart] == 'E'.code.toByte() &&
                bytes[exifStart + 1] == 'x'.code.toByte() &&
                bytes[exifStart + 2] == 'i'.code.toByte() &&
                bytes[exifStart + 3] == 'f'.code.toByte()
            ) {
                val tiff = exifStart + 6
                val littleEndian = bytes[tiff] == 'I'.code.toByte()
                fun u16(p: Int): Int = if (littleEndian) {
                    (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
                } else {
                    ((bytes[p].toInt() and 0xFF) shl 8) or (bytes[p + 1].toInt() and 0xFF)
                }
                fun u32(p: Int): Int = if (littleEndian) {
                    (bytes[p].toInt() and 0xFF) or
                        ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                        ((bytes[p + 2].toInt() and 0xFF) shl 16) or
                        ((bytes[p + 3].toInt() and 0xFF) shl 24)
                } else {
                    ((bytes[p].toInt() and 0xFF) shl 24) or
                        ((bytes[p + 1].toInt() and 0xFF) shl 16) or
                        ((bytes[p + 2].toInt() and 0xFF) shl 8) or
                        (bytes[p + 3].toInt() and 0xFF)
                }
                val ifdOffset = tiff + u32(tiff + 4)
                if (ifdOffset + 2 <= bytes.size) {
                    val count = u16(ifdOffset)
                    for (i in 0 until count) {
                        val entry = ifdOffset + 2 + i * 12
                        if (entry + 12 > bytes.size) break
                        if (u16(entry) == 0x0112) {
                            return u16(entry + 8)
                        }
                    }
                }
            }
        }
        offset += 2 + segLen
    }
    return 1
}
