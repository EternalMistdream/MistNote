package com.mistdream.mistnote.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object MistIcons {

    private fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    val ArrowBack: ImageVector = vector("ArrowBack") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(19f, 12f); lineTo(5.2f, 12f)
            moveTo(11.2f, 6f); lineTo(5.2f, 12f); lineTo(11.2f, 18f)
        }
    }

    val ArrowForward: ImageVector = vector("ArrowForward") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(13f, 6f); lineTo(19f, 12f); lineTo(13f, 18f)
        }
    }

    val Check: ImageVector = vector("Check") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 12.5f); lineTo(9.8f, 17.2f); lineTo(19.2f, 7.2f)
        }
    }

    val Undo: ImageVector = vector("Undo") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 14f); lineTo(4f, 9f); lineTo(9f, 4f)
            moveTo(4f, 9f); lineTo(14.5f, 9f)
            curveTo(17.8f, 9f, 20f, 11.2f, 20f, 14.5f)
            curveTo(20f, 17.8f, 17.8f, 20f, 14.5f, 20f)
            lineTo(11f, 20f)
        }
    }

    val Redo: ImageVector = vector("Redo") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15f, 14f); lineTo(20f, 9f); lineTo(15f, 4f)
            moveTo(20f, 9f); lineTo(9.5f, 9f)
            curveTo(6.2f, 9f, 4f, 11.2f, 4f, 14.5f)
            curveTo(4f, 17.8f, 6.2f, 20f, 9.5f, 20f)
            lineTo(13f, 20f)
        }
    }

    val Backspace: ImageVector = vector("Backspace") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(9f, 18f); lineTo(3.8f, 12f); close()
            moveTo(11.8f, 9.6f); lineTo(16.2f, 14.4f)
            moveTo(16.2f, 9.6f); lineTo(11.8f, 14.4f)
        }
    }

    val MoreVert: ImageVector = vector("MoreVert") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 6.5f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 3.3f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 6.5f)
            moveTo(12f, 13.6f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 10.4f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 13.6f)
            moveTo(12f, 20.7f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 17.5f); arcTo(1.6f, 1.6f, 0f, true, true, 12f, 20.7f)
        }
    }

    val Add: ImageVector = vector("Add") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val AddCircle: ImageVector = vector("AddCircle") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            moveTo(12f, 8.2f); lineTo(12f, 15.8f)
            moveTo(8.2f, 12f); lineTo(15.8f, 12f)
        }
    }

    val CheckCircle: ImageVector = vector("CheckCircle") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            moveTo(8.5f, 12.3f); lineTo(11.1f, 14.9f); lineTo(15.8f, 9.6f)
        }
    }

    val FormatListBulleted: ImageVector = vector("FormatListBulleted") {
        path(fill = SolidColor(Color.Black)) {
            moveTo(6.2f, 7f); arcTo(1.4f, 1.4f, 0f, true, true, 3.4f, 7f); arcTo(1.4f, 1.4f, 0f, true, true, 6.2f, 7f)
            moveTo(6.2f, 12f); arcTo(1.4f, 1.4f, 0f, true, true, 3.4f, 12f); arcTo(1.4f, 1.4f, 0f, true, true, 6.2f, 12f)
            moveTo(6.2f, 17f); arcTo(1.4f, 1.4f, 0f, true, true, 3.4f, 17f); arcTo(1.4f, 1.4f, 0f, true, true, 6.2f, 17f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(9.5f, 7f); lineTo(20f, 7f)
            moveTo(9.5f, 12f); lineTo(20f, 12f)
            moveTo(9.5f, 17f); lineTo(20f, 17f)
        }
    }

    val FormatQuote: ImageVector = vector("FormatQuote") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5.5f, 6f); lineTo(5.5f, 18f)
            moveTo(10.5f, 8.5f); lineTo(19f, 8.5f)
            moveTo(10.5f, 12.5f); lineTo(17.5f, 12.5f)
            moveTo(10.5f, 16.5f); lineTo(15f, 16.5f)
        }
    }

    val MathSigma: ImageVector = vector("MathSigma") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(18f, 6.5f); lineTo(18f, 5f); lineTo(6f, 5f)
            lineTo(12.5f, 12f); lineTo(6f, 19f); lineTo(18f, 19f); lineTo(18f, 17.5f)
        }
    }

    val TableGrid: ImageVector = vector("TableGrid") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 10f); lineTo(20f, 10f)
            moveTo(4f, 14.5f); lineTo(20f, 14.5f)
            moveTo(10f, 5f); lineTo(10f, 19f)
            moveTo(15f, 5f); lineTo(15f, 19f)
        }
    }

    val ImageGallery: ImageVector = vector("ImageGallery") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 16f); lineTo(9f, 11.5f); lineTo(13f, 15f); lineTo(16.5f, 12f); lineTo(20f, 15.5f)
            moveTo(9.5f, 9f); arcTo(1.2f, 1.2f, 0f, true, true, 7.1f, 9f); arcTo(1.2f, 1.2f, 0f, true, true, 9.5f, 9f)
        }
    }

    val Camera: ImageVector = vector("Camera") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 8f); lineTo(7.2f, 8f); lineTo(9f, 5.5f); lineTo(15f, 5.5f); lineTo(16.8f, 8f); lineTo(20f, 8f)
            lineTo(20f, 18.5f); lineTo(4f, 18.5f); close()
            moveTo(15.2f, 13.2f); arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 13.2f); arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 13.2f)
        }
    }

    val CodeBrackets: ImageVector = vector("CodeBrackets") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8.5f, 7f); lineTo(3.8f, 12f); lineTo(8.5f, 17f)
            moveTo(15.5f, 7f); lineTo(20.2f, 12f); lineTo(15.5f, 17f)
            moveTo(13.5f, 5.5f); lineTo(10.5f, 18.5f)
        }
    }

    val Search: ImageVector = vector("Search") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(17f, 11f); arcTo(6f, 6f, 0f, true, true, 5f, 11f); arcTo(6f, 6f, 0f, true, true, 17f, 11f)
            moveTo(15.5f, 15.5f); lineTo(20f, 20f)
        }
    }

    val Book: ImageVector = vector("Book") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5.5f, 4.5f); lineTo(18.5f, 4.5f); lineTo(18.5f, 19.5f); lineTo(5.5f, 19.5f); close()
            moveTo(8.8f, 4.5f); lineTo(8.8f, 19.5f)
            moveTo(11.8f, 9f); lineTo(15.8f, 9f)
        }
    }

    val Settings: ImageVector = vector("Settings") {
        // Standard MD3 Outlined 6-Tooth Gear Cog + Center Bore (24x24 grid)
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            val cx = 12f
            val cy = 12f
            val rValley = 6.9f
            val rBase = 7.2f
            val rTip = 9.7f
            var started = false
            for (i in 0 until 6) {
                val centerDeg = -90.0 + i * 60.0
                val pts = listOf(
                    (centerDeg - 22.0) to rValley,
                    (centerDeg - 15.0) to rBase,
                    (centerDeg - 10.0) to rTip,
                    (centerDeg + 10.0) to rTip,
                    (centerDeg + 15.0) to rBase,
                    (centerDeg + 22.0) to rValley
                )
                for ((deg, rad) in pts) {
                    val radAngle = Math.toRadians(deg)
                    val x = cx + (rad * kotlin.math.cos(radAngle)).toFloat()
                    val y = cy + (rad * kotlin.math.sin(radAngle)).toFloat()
                    if (!started) {
                        moveTo(x, y)
                        started = true
                    } else {
                        lineTo(x, y)
                    }
                }
            }
            close()
            // Inner bore ring
            moveTo(15.0f, 12f)
            arcTo(3.0f, 3.0f, 0f, true, true, 9.0f, 12f)
            arcTo(3.0f, 3.0f, 0f, true, true, 15.0f, 12f)
        }
    }

    val Tag: ImageVector = vector("Tag") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4f, 11.2f); lineTo(4f, 4f); lineTo(11.2f, 4f); lineTo(20f, 12.8f); lineTo(12.8f, 20f); close()
        }
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
            moveTo(9.2f, 8.2f); arcTo(1.3f, 1.3f, 0f, true, true, 6.6f, 8.2f); arcTo(1.3f, 1.3f, 0f, true, true, 9.2f, 8.2f)
        }
    }

    val RotateRight: ImageVector = vector("RotateRight") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(16f, 4.5f); lineTo(19f, 7.5f); lineTo(16f, 10.5f)
            moveTo(18.5f, 7.5f); lineTo(11f, 7.5f)
            curveTo(7.2f, 7.5f, 4.5f, 10.2f, 4.5f, 14f)
            curveTo(4.5f, 17.6f, 7.3f, 20f, 11f, 20f)
            lineTo(17.5f, 20f)
        }
    }

    val Edit: ImageVector = vector("Edit") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15.5f, 5.2f); lineTo(18.8f, 8.5f); lineTo(8.5f, 18.8f); lineTo(4.5f, 19.5f); lineTo(5.2f, 15.5f); close()
        }
    }

    val Palette: ImageVector = vector("Palette") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.5f)
            curveTo(7.2f, 3.5f, 3.5f, 7.2f, 3.5f, 12f)
            curveTo(3.5f, 16.8f, 7.2f, 20.5f, 11.8f, 20.5f)
            curveTo(13.3f, 20.5f, 14.3f, 19.4f, 14.3f, 18.1f)
            curveTo(14.3f, 17.4f, 14f, 16.9f, 13.7f, 16.4f)
            curveTo(13.4f, 15.9f, 13.8f, 15f, 14.8f, 15f)
            lineTo(16.5f, 15f)
            curveTo(18.8f, 15f, 20.5f, 13.2f, 20.5f, 10.8f)
            curveTo(20.5f, 6.7f, 16.7f, 3.5f, 12f, 3.5f)
        }
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
            moveTo(8.5f, 10.5f); arcTo(1.2f, 1.2f, 0f, true, true, 8.5f, 8.1f); arcTo(1.2f, 1.2f, 0f, true, true, 8.5f, 10.5f)
            moveTo(12f, 8.5f); arcTo(1.2f, 1.2f, 0f, true, true, 12f, 6.1f); arcTo(1.2f, 1.2f, 0f, true, true, 12f, 8.5f)
            moveTo(15.8f, 10.5f); arcTo(1.2f, 1.2f, 0f, true, true, 15.8f, 8.1f); arcTo(1.2f, 1.2f, 0f, true, true, 15.8f, 10.5f)
        }
    }

    val OutlineToc: ImageVector = vector("OutlineToc") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            moveTo(7.5f, 12f); lineTo(20f, 12f)
            moveTo(11f, 17.5f); lineTo(20f, 17.5f)
        }
    }

    val Share: ImageVector = vector("Share") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15.5f, 7.5f); lineTo(8.5f, 11.2f)
            moveTo(8.5f, 12.8f); lineTo(15.5f, 16.5f)
            moveTo(20f, 6.5f); arcTo(2.3f, 2.3f, 0f, true, true, 15.4f, 6.5f); arcTo(2.3f, 2.3f, 0f, true, true, 20f, 6.5f)
            moveTo(9.2f, 12f); arcTo(2.3f, 2.3f, 0f, true, true, 4.6f, 12f); arcTo(2.3f, 2.3f, 0f, true, true, 9.2f, 12f)
            moveTo(20f, 17.5f); arcTo(2.3f, 2.3f, 0f, true, true, 15.4f, 17.5f); arcTo(2.3f, 2.3f, 0f, true, true, 20f, 17.5f)
        }
    }

    val Delete: ImageVector = vector("Delete") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(4.5f, 7f); lineTo(19.5f, 7f)
            moveTo(9.5f, 7f); lineTo(9.5f, 4.8f); lineTo(14.5f, 4.8f); lineTo(14.5f, 7f)
            moveTo(6.8f, 7f); lineTo(7.6f, 19.5f); lineTo(16.4f, 19.5f); lineTo(17.2f, 7f)
            moveTo(10.3f, 11f); lineTo(10.3f, 16f)
            moveTo(13.7f, 11f); lineTo(13.7f, 16f)
        }
    }

    val Close: ImageVector = vector("Close") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
            moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
        }
    }

    val Copy: ImageVector = vector("Copy") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(9f, 8.5f); lineTo(19f, 8.5f); lineTo(19f, 19.5f); lineTo(9f, 19.5f); close()
            moveTo(15f, 8.5f); lineTo(15f, 4.5f); lineTo(5f, 4.5f); lineTo(5f, 15.5f); lineTo(9f, 15.5f)
        }
    }

    val Link: ImageVector = vector("Link") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(10f, 14f); lineTo(14f, 10f)
            moveTo(8.5f, 11f); lineTo(6.5f, 13f)
            curveTo(4.8f, 14.7f, 4.8f, 17.3f, 6.5f, 19f)
            curveTo(8.2f, 20.7f, 10.8f, 20.7f, 12.5f, 19f)
            lineTo(14.5f, 17f)
            moveTo(15.5f, 13f); lineTo(17.5f, 11f)
            curveTo(19.2f, 9.3f, 19.2f, 6.7f, 17.5f, 5f)
            curveTo(15.8f, 3.3f, 13.2f, 3.3f, 11.5f, 5f)
            lineTo(9.5f, 7f)
        }
    }

    val ImportFile: ImageVector = vector("ImportFile") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Document outline with left opening for import arrow + folded top-right corner
            moveTo(7.5f, 8.2f); lineTo(7.5f, 4.2f); lineTo(14.4f, 4.2f); lineTo(19.2f, 9.0f)
            lineTo(19.2f, 19.8f); lineTo(7.5f, 19.8f); lineTo(7.5f, 15.8f)
            moveTo(14.2f, 4.2f); lineTo(14.2f, 9.1f); lineTo(19.2f, 9.1f)
            // Inward import arrow
            moveTo(3.8f, 12f); lineTo(13.8f, 12f)
            moveTo(10.6f, 8.9f); lineTo(13.8f, 12f); lineTo(10.6f, 15.1f)
        }
    }

    val SwapVert: ImageVector = vector("SwapVert") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(8f, 18f); lineTo(8f, 6f)
            moveTo(4.8f, 9.2f); lineTo(8f, 6f); lineTo(11.2f, 9.2f)
            moveTo(16f, 6f); lineTo(16f, 18f)
            moveTo(12.8f, 14.8f); lineTo(16f, 18f); lineTo(19.2f, 14.8f)
        }
    }

    val ArrowUp: ImageVector = vector("ArrowUp") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 18.5f); lineTo(12f, 5.5f)
            moveTo(6.5f, 11f); lineTo(12f, 5.5f); lineTo(17.5f, 11f)
        }
    }

    val ArrowDown: ImageVector = vector("ArrowDown") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 5.5f); lineTo(12f, 18.5f)
            moveTo(6.5f, 13f); lineTo(12f, 18.5f); lineTo(17.5f, 13f)
        }
    }

    val Cloud: ImageVector = vector("Cloud") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.2f, 18.5f)
            lineTo(17.2f, 18.5f)
            curveTo(19.6f, 18.5f, 21.2f, 16.8f, 21.2f, 14.6f)
            curveTo(21.2f, 12.6f, 19.8f, 11.0f, 17.8f, 10.7f)
            curveTo(17.2f, 7.6f, 14.6f, 5.5f, 11.4f, 5.5f)
            curveTo(8.3f, 5.5f, 5.7f, 7.7f, 5.2f, 10.7f)
            curveTo(3.6f, 11.2f, 2.8f, 12.7f, 2.8f, 14.5f)
            curveTo(2.8f, 16.8f, 4.7f, 18.5f, 7.2f, 18.5f)
            close()
        }
    }

    val CloudUpload: ImageVector = vector("CloudUpload") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.5f, 18.2f)
            lineTo(6.8f, 18.2f)
            curveTo(4.5f, 18.2f, 2.8f, 16.6f, 2.8f, 14.4f)
            curveTo(2.8f, 12.6f, 3.8f, 11.1f, 5.4f, 10.6f)
            curveTo(5.9f, 7.7f, 8.4f, 5.6f, 11.5f, 5.6f)
            curveTo(14.6f, 5.6f, 17.1f, 7.6f, 17.7f, 10.6f)
            curveTo(19.7f, 10.9f, 21.2f, 12.5f, 21.2f, 14.5f)
            curveTo(21.2f, 16.7f, 19.5f, 18.2f, 17.2f, 18.2f)
            lineTo(16.5f, 18.2f)
            moveTo(12f, 19.5f); lineTo(12f, 11.5f)
            moveTo(8.8f, 14.5f); lineTo(12f, 11.3f); lineTo(15.2f, 14.5f)
        }
    }

    val CloudDownload: ImageVector = vector("CloudDownload") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.5f, 18.2f)
            lineTo(6.8f, 18.2f)
            curveTo(4.5f, 18.2f, 2.8f, 16.6f, 2.8f, 14.4f)
            curveTo(2.8f, 12.6f, 3.8f, 11.1f, 5.4f, 10.6f)
            curveTo(5.9f, 7.7f, 8.4f, 5.6f, 11.5f, 5.6f)
            curveTo(14.6f, 5.6f, 17.1f, 7.6f, 17.7f, 10.6f)
            curveTo(19.7f, 10.9f, 21.2f, 12.5f, 21.2f, 14.5f)
            curveTo(21.2f, 16.7f, 19.5f, 18.2f, 17.2f, 18.2f)
            lineTo(16.5f, 18.2f)
            moveTo(12f, 11.5f); lineTo(12f, 19.5f)
            moveTo(8.8f, 16.3f); lineTo(12f, 19.5f); lineTo(15.2f, 16.3f)
        }
    }

    val CloudDone: ImageVector = vector("CloudDone") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.2f, 18.5f)
            lineTo(17.2f, 18.5f)
            curveTo(19.6f, 18.5f, 21.2f, 16.8f, 21.2f, 14.6f)
            curveTo(21.2f, 12.6f, 19.8f, 11.0f, 17.8f, 10.7f)
            curveTo(17.2f, 7.6f, 14.6f, 5.5f, 11.4f, 5.5f)
            curveTo(8.3f, 5.5f, 5.7f, 7.7f, 5.2f, 10.7f)
            curveTo(3.6f, 11.2f, 2.8f, 12.7f, 2.8f, 14.5f)
            curveTo(2.8f, 16.8f, 4.7f, 18.5f, 7.2f, 18.5f)
            close()
            moveTo(9.0f, 13.6f); lineTo(11.1f, 15.6f); lineTo(15.2f, 11.4f)
        }
    }

    val CloudError: ImageVector = vector("CloudError") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.85f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(7.2f, 18.5f)
            lineTo(17.2f, 18.5f)
            curveTo(19.6f, 18.5f, 21.2f, 16.8f, 21.2f, 14.6f)
            curveTo(21.2f, 12.6f, 19.8f, 11.0f, 17.8f, 10.7f)
            curveTo(17.2f, 7.6f, 14.6f, 5.5f, 11.4f, 5.5f)
            curveTo(8.3f, 5.5f, 5.7f, 7.7f, 5.2f, 10.7f)
            curveTo(3.6f, 11.2f, 2.8f, 12.7f, 2.8f, 14.5f)
            curveTo(2.8f, 16.8f, 4.7f, 18.5f, 7.2f, 18.5f)
            close()
            moveTo(12f, 10.2f); lineTo(12f, 13.6f)
            moveTo(12f, 15.8f); lineTo(12f, 16.0f)
        }
    }

    val Sync: ImageVector = vector("Sync") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(19.2f, 9.2f)
            curveTo(18.1f, 6.4f, 15.3f, 4.5f, 12f, 4.5f)
            curveTo(8.4f, 4.5f, 5.4f, 6.9f, 4.7f, 10.2f)
            moveTo(16.2f, 9.2f); lineTo(19.5f, 9.2f); lineTo(19.5f, 5.8f)
            moveTo(4.8f, 14.8f)
            curveTo(5.9f, 17.6f, 8.7f, 19.5f, 12f, 19.5f)
            curveTo(15.6f, 19.5f, 18.6f, 17.1f, 19.3f, 13.8f)
            moveTo(7.8f, 14.8f); lineTo(4.5f, 14.8f); lineTo(4.5f, 18.2f)
        }
    }

    val Sort: ImageVector = vector("Sort") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(15f, 12f)
            moveTo(4f, 17f); lineTo(10f, 17f)
        }
    }

    val Info: ImageVector = vector("Info") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
            moveTo(12f, 11.2f); lineTo(12f, 16f)
            moveTo(12f, 8.2f); lineTo(12f, 8.4f)
        }
    }

    val History: ImageVector = vector("History") {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(4.2f, 9.2f)
            curveTo(5.4f, 6.2f, 8.4f, 4.2f, 12f, 4.2f)
            curveTo(16.6f, 4.2f, 20.2f, 7.8f, 20.2f, 12f)
            curveTo(20.2f, 16.4f, 16.5f, 19.8f, 12f, 19.8f)
            curveTo(8.5f, 19.8f, 5.6f, 17.7f, 4.4f, 14.8f)
            moveTo(4.2f, 5.2f); lineTo(4.2f, 9.2f); lineTo(8.2f, 9.2f)
            moveTo(12f, 8.0f); lineTo(12f, 12.2f); lineTo(15.0f, 14.0f)
        }
    }
}
