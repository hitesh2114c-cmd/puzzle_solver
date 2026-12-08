package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puzzle.Clue
import com.example.puzzle.ClueShape
import com.example.puzzle.PuzzleBoard
import com.example.puzzle.SolvedRegion
import com.example.ui.theme.PuzzlePalette
import kotlin.math.max
import kotlin.math.min

@Composable
fun PuzzleBoardCanvas(
    board: PuzzleBoard,
    regions: List<SolvedRegion>,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    onRegionDragged: ((Int, Int, Int, Int) -> Unit)? = null,
    onCellTapped: ((Int, Int) -> Unit)? = null,
) {
    val textMeasurer = rememberTextMeasurer()
    var dragStartCell by remember(board.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    var dragCurrentCell by remember(board.id) { mutableStateOf<Pair<Int, Int>?>(null) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val ratio = board.cols.toFloat() / board.rows.toFloat()
        Box(
            modifier = Modifier
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF06080E))
                .border(1.5.dp, Color(0xFF283144), RoundedCornerShape(14.dp))
                .testTag("puzzle_board_canvas")
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (interactive) {
                            Modifier
                                .pointerInput(board.id, board.rows, board.cols) {
                                    detectTapGestures { offset ->
                                        val c = ((offset.x / size.width) * board.cols)
                                            .toInt()
                                            .coerceIn(0, board.cols - 1)
                                        val r = ((offset.y / size.height) * board.rows)
                                            .toInt()
                                            .coerceIn(0, board.rows - 1)
                                        onCellTapped?.invoke(r, c)
                                    }
                                }
                                .pointerInput(board.id, board.rows, board.cols) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val c = ((offset.x / size.width) * board.cols)
                                                .toInt()
                                                .coerceIn(0, board.cols - 1)
                                            val r = ((offset.y / size.height) * board.rows)
                                                .toInt()
                                                .coerceIn(0, board.rows - 1)
                                            dragStartCell = r to c
                                            dragCurrentCell = r to c
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val c = ((change.position.x / size.width) * board.cols)
                                                .toInt()
                                                .coerceIn(0, board.cols - 1)
                                            val r = ((change.position.y / size.height) * board.rows)
                                                .toInt()
                                                .coerceIn(0, board.rows - 1)
                                            dragCurrentCell = r to c
                                        },
                                        onDragEnd = {
                                            val start = dragStartCell
                                            val end = dragCurrentCell
                                            if (start != null && end != null) {
                                                onRegionDragged?.invoke(
                                                    min(start.first, end.first),
                                                    min(start.second, end.second),
                                                    max(start.first, end.first),
                                                    max(start.second, end.second),
                                                )
                                            }
                                            dragStartCell = null
                                            dragCurrentCell = null
                                        },
                                        onDragCancel = {
                                            dragStartCell = null
                                            dragCurrentCell = null
                                        }
                                    )
                                }
                        } else {
                            Modifier
                        }
                    )
            ) {
                val cellW = size.width / board.cols.toFloat()
                val cellH = size.height / board.rows.toFloat()

                // 1. Grid lines
                for (r in 1 until board.rows) {
                    val y = r * cellH
                    drawLine(
                        color = Color(0xFF212838),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5f
                    )
                }
                for (c in 1 until board.cols) {
                    val x = c * cellW
                    drawLine(
                        color = Color(0xFF212838),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.5f
                    )
                }

                // 2. Solved / Placed Regions (matching dark fill + vivid border + center area pill)
                regions.forEach { region ->
                    val baseColor = PuzzlePalette[region.clue.colorIndex % PuzzlePalette.size]
                    val inset = min(cellW, cellH) * 0.08f
                    val left = region.leftCol * cellW + inset
                    val top = region.topRow * cellH + inset
                    val w = region.width * cellW - inset * 2f
                    val h = region.height * cellH - inset * 2f
                    val radius = min(cellW, cellH) * 0.22f

                    drawRoundRect(
                        color = baseColor.copy(alpha = 0.26f),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        color = baseColor,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 3.2f)
                    )

                    // Center area badge like in reference solution screenshots
                    val areaStr = region.area.toString()
                    val badgeSize = min(cellW, cellH) * 0.36f
                    val badgeCenterX = left + w / 2f
                    val badgeCenterY = top + h / 2f
                    drawRoundRect(
                        color = baseColor.copy(alpha = 0.18f),
                        topLeft = Offset(badgeCenterX - badgeSize * 0.55f, badgeCenterY - badgeSize * 0.55f),
                        size = Size(badgeSize * 1.1f, badgeSize * 1.1f),
                        cornerRadius = CornerRadius(badgeSize * 0.22f, badgeSize * 0.22f),
                        style = Stroke(width = 1.8f)
                    )
                    val measured = textMeasurer.measure(
                        text = areaStr,
                        style = TextStyle(
                            color = baseColor,
                            fontSize = (min(cellW, cellH) * 0.22f).sp / density,
                            fontWeight = FontWeight.Bold,
                        )
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            badgeCenterX - measured.size.width / 2f,
                            badgeCenterY - measured.size.height / 2f
                        )
                    )
                }

                // 3. Clue Tiles
                board.clues.forEach { clue ->
                    drawClueTile(
                        clue = clue,
                        cellLeft = clue.col * cellW,
                        cellTop = clue.row * cellH,
                        cellW = cellW,
                        cellH = cellH,
                        textMeasurer = textMeasurer,
                    )
                }

                // 4. Live drag preview
                val start = dragStartCell
                val end = dragCurrentCell
                if (start != null && end != null) {
                    val r1 = min(start.first, end.first)
                    val c1 = min(start.second, end.second)
                    val r2 = max(start.first, end.first)
                    val c2 = max(start.second, end.second)
                    val inset = min(cellW, cellH) * 0.06f
                    val left = c1 * cellW + inset
                    val top = r1 * cellH + inset
                    val w = (c2 - c1 + 1) * cellW - inset * 2f
                    val h = (r2 - r1 + 1) * cellH - inset * 2f
                    drawRoundRect(
                        color = Color(0x3322D3EE),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = Color(0xFF22D3EE),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(14f, 14f),
                        style = Stroke(
                            width = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ClueShapeBadgePreview(
    shape: ClueShape,
    color: Color,
    number: Int?,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier) {
        drawClueTile(
            clue = Clue(0, 0, 0, shape, number, 0),
            cellLeft = 0f,
            cellTop = 0f,
            cellW = size.width,
            cellH = size.height,
            textMeasurer = textMeasurer,
            overrideColor = color,
        )
    }
}

private fun DrawScope.drawClueTile(
    clue: Clue,
    cellLeft: Float,
    cellTop: Float,
    cellW: Float,
    cellH: Float,
    textMeasurer: TextMeasurer,
    overrideColor: Color? = null,
) {
    val baseColor = overrideColor ?: PuzzlePalette[clue.colorIndex % PuzzlePalette.size]
    val unit = min(cellW, cellH)
    val cx = cellLeft + cellW / 2f
    val cy = cellTop + cellH / 2f

    val dashStroke = Stroke(
        width = max(1.4f, unit * 0.025f),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * 0.09f, unit * 0.07f), 0f)
    )

    when (clue.shape) {
        ClueShape.ANY -> {
            // Open-box / 4-tabbed cross clue: bright center square + 4 dull translucent side flaps
            val outerSpan = unit * 0.78f
            val innerSpan = unit * 0.50f
            val tabColor = baseColor.copy(alpha = 0.34f)
            val tabBorder = baseColor.copy(alpha = 0.65f)
            val rCorner = unit * 0.10f

            // Horizontal band (left + right tabs)
            drawRoundRect(
                color = tabColor,
                topLeft = Offset(cx - outerSpan / 2f, cy - innerSpan / 2f),
                size = Size(outerSpan, innerSpan),
                cornerRadius = CornerRadius(rCorner, rCorner),
            )
            drawRoundRect(
                color = tabBorder,
                topLeft = Offset(cx - outerSpan / 2f, cy - innerSpan / 2f),
                size = Size(outerSpan, innerSpan),
                cornerRadius = CornerRadius(rCorner, rCorner),
                style = dashStroke
            )

            // Vertical band (top + bottom tabs)
            drawRoundRect(
                color = tabColor,
                topLeft = Offset(cx - innerSpan / 2f, cy - outerSpan / 2f),
                size = Size(innerSpan, outerSpan),
                cornerRadius = CornerRadius(rCorner, rCorner),
            )
            drawRoundRect(
                color = tabBorder,
                topLeft = Offset(cx - innerSpan / 2f, cy - outerSpan / 2f),
                size = Size(innerSpan, outerSpan),
                cornerRadius = CornerRadius(rCorner, rCorner),
                style = dashStroke
            )

            // Bright solid center square
            drawRoundRect(
                color = baseColor,
                topLeft = Offset(cx - innerSpan / 2f, cy - innerSpan / 2f),
                size = Size(innerSpan, innerSpan),
                cornerRadius = CornerRadius(unit * 0.08f, unit * 0.08f)
            )
        }

        ClueShape.SQUARE -> {
            val boxSize = unit * 0.68f
            val rCorner = unit * 0.16f
            drawRoundRect(
                color = baseColor,
                topLeft = Offset(cx - boxSize / 2f, cy - boxSize / 2f),
                size = Size(boxSize, boxSize),
                cornerRadius = CornerRadius(rCorner, rCorner)
            )
            val inset = boxSize * 0.13f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(cx - boxSize / 2f + inset, cy - boxSize / 2f + inset),
                size = Size(boxSize - inset * 2f, boxSize - inset * 2f),
                cornerRadius = CornerRadius(rCorner * 0.7f, rCorner * 0.7f),
                style = dashStroke
            )
        }

        ClueShape.HORIZONTAL -> {
            val pillW = unit * 0.78f
            val pillH = unit * 0.48f
            val rCorner = unit * 0.14f
            drawRoundRect(
                color = baseColor,
                topLeft = Offset(cx - pillW / 2f, cy - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(rCorner, rCorner)
            )
            val inset = unit * 0.07f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.88f),
                topLeft = Offset(cx - pillW / 2f + inset, cy - pillH / 2f + inset),
                size = Size(pillW - inset * 2f, pillH - inset * 2f),
                cornerRadius = CornerRadius(rCorner * 0.7f, rCorner * 0.7f),
                style = dashStroke
            )
        }

        ClueShape.VERTICAL -> {
            val pillW = unit * 0.48f
            val pillH = unit * 0.78f
            val rCorner = unit * 0.14f
            drawRoundRect(
                color = baseColor,
                topLeft = Offset(cx - pillW / 2f, cy - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(rCorner, rCorner)
            )
            val inset = unit * 0.07f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.88f),
                topLeft = Offset(cx - pillW / 2f + inset, cy - pillH / 2f + inset),
                size = Size(pillW - inset * 2f, pillH - inset * 2f),
                cornerRadius = CornerRadius(rCorner * 0.7f, rCorner * 0.7f),
                style = dashStroke
            )
        }
    }

    if (clue.number != null) {
        val textLayout = textMeasurer.measure(
            text = clue.number.toString(),
            style = TextStyle(
                color = Color.White,
                fontSize = (unit * 0.34f).sp / density,
                fontWeight = FontWeight.ExtraBold,
            )
        )
        drawText(
            textLayoutResult = textLayout,
            topLeft = Offset(
                cx - textLayout.size.width / 2f,
                cy - textLayout.size.height / 2f
            )
        )
    }
}

/**
 * Renders a PuzzleBoard into a crisp synthetic screenshot Bitmap so the AI Vision Bot
 * can read, analyze, verify, and solve Sandbox boards identically to live external game screens.
 */
fun renderBoardToBitmap(board: PuzzleBoard, sizePx: Int = 960): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    canvas.drawColor(android.graphics.Color.BLACK)

    val pad = sizePx * 0.06f
    val gridW = sizePx - pad * 2f
    val gridH = (gridW * board.rows.toFloat() / board.cols.toFloat()).coerceAtMost(sizePx - pad * 2f)
    val startX = (sizePx - gridW) / 2f
    val startY = (sizePx - gridH) / 2f
    val cellW = gridW / board.cols.toFloat()
    val cellH = gridH / board.rows.toFloat()
    val unit = min(cellW, cellH)

    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#353942")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    canvas.drawRect(startX, startY, startX + gridW, startY + gridH, linePaint)
    for (r in 1 until board.rows) {
        val y = startY + r * cellH
        canvas.drawLine(startX, y, startX + gridW, y, linePaint)
    }
    for (c in 1 until board.cols) {
        val x = startX + c * cellW
        canvas.drawLine(x, startY, x, startY + gridH, linePaint)
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = max(2f, unit * 0.025f)
        pathEffect = DashPathEffect(floatArrayOf(unit * 0.09f, unit * 0.07f), 0f)
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = unit * 0.36f
    }

    board.clues.forEach { clue ->
        val argb = PuzzlePalette[clue.colorIndex % PuzzlePalette.size].toArgb()
        val red = android.graphics.Color.red(argb)
        val green = android.graphics.Color.green(argb)
        val blue = android.graphics.Color.blue(argb)

        val cx = startX + (clue.col + 0.5f) * cellW
        val cy = startY + (clue.row + 0.5f) * cellH

        when (clue.shape) {
            ClueShape.ANY -> {
                val outer = unit * 0.78f
                val inner = unit * 0.50f
                val corner = unit * 0.10f
                fillPaint.color = android.graphics.Color.argb(95, red, green, blue)
                dashPaint.color = android.graphics.Color.argb(170, red, green, blue)

                val hRect = RectF(cx - outer / 2f, cy - inner / 2f, cx + outer / 2f, cy + inner / 2f)
                val vRect = RectF(cx - inner / 2f, cy - outer / 2f, cx + inner / 2f, cy + outer / 2f)
                canvas.drawRoundRect(hRect, corner, corner, fillPaint)
                canvas.drawRoundRect(hRect, corner, corner, dashPaint)
                canvas.drawRoundRect(vRect, corner, corner, fillPaint)
                canvas.drawRoundRect(vRect, corner, corner, dashPaint)

                fillPaint.color = argb
                val cRect = RectF(cx - inner / 2f, cy - inner / 2f, cx + inner / 2f, cy + inner / 2f)
                canvas.drawRoundRect(cRect, unit * 0.08f, unit * 0.08f, fillPaint)
            }
            ClueShape.SQUARE -> {
                val box = unit * 0.68f
                val corner = unit * 0.16f
                fillPaint.color = argb
                val rect = RectF(cx - box / 2f, cy - box / 2f, cx + box / 2f, cy + box / 2f)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                dashPaint.color = android.graphics.Color.argb(220, 255, 255, 255)
                val inset = box * 0.13f
                val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                canvas.drawRoundRect(innerRect, corner * 0.7f, corner * 0.7f, dashPaint)
            }
            ClueShape.HORIZONTAL -> {
                val pw = unit * 0.78f
                val ph = unit * 0.48f
                val corner = unit * 0.14f
                fillPaint.color = argb
                val rect = RectF(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                dashPaint.color = android.graphics.Color.argb(220, 255, 255, 255)
                val inset = unit * 0.07f
                val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                canvas.drawRoundRect(innerRect, corner * 0.7f, corner * 0.7f, dashPaint)
            }
            ClueShape.VERTICAL -> {
                val pw = unit * 0.48f
                val ph = unit * 0.78f
                val corner = unit * 0.14f
                fillPaint.color = argb
                val rect = RectF(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                dashPaint.color = android.graphics.Color.argb(220, 255, 255, 255)
                val inset = unit * 0.07f
                val innerRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
                canvas.drawRoundRect(innerRect, corner * 0.7f, corner * 0.7f, dashPaint)
            }
        }

        if (clue.number != null) {
            val fm = textPaint.fontMetrics
            val yOffset = (fm.descent + fm.ascent) / 2f
            canvas.drawText(clue.number.toString(), cx, cy - yOffset, textPaint)
        }
    }

    return bmp
}
