package com.example.bot

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import com.example.ai.BotAnalysisOutcome
import com.example.ai.BotAnalysisPhase
import com.example.ai.PuzzleVisionRepository
import com.example.puzzle.NormalizedRect
import com.example.puzzle.PuzzleBoard
import com.example.puzzle.SolveResult
import com.example.puzzle.SolvedRegion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

private const val TAG = "BotAccessibilityService"

class BotAccessibilityService : AccessibilityService() {

    private var serviceScope: CoroutineScope? = null
    private var windowManager: WindowManager? = null
    private var pillContainer: LinearLayout? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var statusDot: View? = null
    private var solveButtonView: TextView? = null
    private var statusTextView: TextView? = null
    private var previewOverlayView: SolutionOverlayView? = null

    private val visionRepository by lazy { PuzzleVisionRepository() }
    private var activeSolveJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        BotStateBus.setServiceConnected(true)
        attachFloatingPill()
        observeSettingsAndStatus()
        Log.d(TAG, "GridBot Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen analysis is strictly user-triggered on single click for privacy and control.
    }

    override fun onInterrupt() {
        activeSolveJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        activeSolveJob?.cancel()
        detachPreviewOverlay()
        detachFloatingPill()
        serviceScope?.cancel()
        serviceScope = null
        BotStateBus.setServiceConnected(false)
    }

    private fun observeSettingsAndStatus() {
        serviceScope?.launch {
            BotStateBus.settings.collectLatest { settings ->
                val pill = pillContainer ?: return@collectLatest
                if (activeSolveJob?.isActive != true) {
                    pill.visibility = if (settings.showFloatingPill) View.VISIBLE else View.GONE
                }
            }
        }
        serviceScope?.launch {
            BotStateBus.status.collectLatest { status ->
                updatePillUi(status)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachFloatingPill() {
        if (pillContainer != null) return
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (12 * density).toInt()
            val padV = (8 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 28f * density
                setColor(Color.parseColor("#E6101624"))
                setStroke((1.5f * density).toInt(), Color.parseColor("#22D3EE"))
            }
            elevation = 10f * density
        }

        val dotSize = (10 * density).toInt()
        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                marginEnd = (8 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#10B981"))
            }
        }
        statusDot = dot

        val statusLabel = TextView(this).apply {
            text = "GridBot"
            setTextColor(Color.parseColor("#F3F6FC"))
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (10 * density).toInt()
            }
        }
        statusTextView = statusLabel

        val solveBtn = TextView(this).apply {
            text = "⚡ Solve"
            setTextColor(Color.parseColor("#090D16"))
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            val btnPadH = (14 * density).toInt()
            val btnPadV = (8 * density).toInt()
            setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
            minHeight = (40 * density).toInt()
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * density
                setColor(Color.parseColor("#22D3EE"))
            }
            contentDescription = "Read screen, verify puzzle, and solve in one click"
            setOnClickListener {
                onSingleClickSolve()
            }
        }
        solveButtonView = solveBtn

        container.addView(dot)
        container.addView(statusLabel)
        container.addView(solveBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (20 * density).toInt()
            y = (160 * density).toInt()
        }

        // Allow dragging the pill smoothly by its body
        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchStartX).toInt()
                    params.y = initialY + (event.rawY - touchStartY).toInt()
                    try {
                        wm.updateViewLayout(container, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - touchStartX) + abs(event.rawY - touchStartY)
                    if (moved < 12 * density) {
                        onSingleClickSolve()
                    }
                    true
                }
                else -> false
            }
        }

        pillContainer = container
        pillParams = params
        wm.addView(container, params)
    }

    private fun detachFloatingPill() {
        val pill = pillContainer ?: return
        try {
            windowManager?.removeView(pill)
        } catch (_: Exception) {
        }
        pillContainer = null
        pillParams = null
    }

    private fun updatePillUi(status: BotOverlayStatus) {
        val label = statusTextView ?: return
        val btn = solveButtonView ?: return
        val dotBg = statusDot?.background as? GradientDrawable

        when (status) {
            BotOverlayStatus.Ready -> {
                dotBg?.setColor(Color.parseColor("#10B981"))
                label.text = "GridBot"
                btn.text = "⚡ Solve"
                btn.visibility = View.VISIBLE
            }
            BotOverlayStatus.Capturing -> {
                dotBg?.setColor(Color.parseColor("#F59E0B"))
                label.text = "Capturing..."
                btn.visibility = View.GONE
            }
            BotOverlayStatus.Analyzing -> {
                dotBg?.setColor(Color.parseColor("#22D3EE"))
                label.text = "AI Reading..."
                btn.visibility = View.GONE
            }
            BotOverlayStatus.Solving -> {
                dotBg?.setColor(Color.parseColor("#3B82F6"))
                label.text = "Verifying..."
                btn.visibility = View.GONE
            }
            BotOverlayStatus.SelfCorrecting -> {
                dotBg?.setColor(Color.parseColor("#F59E0B"))
                label.text = "Self-Checking..."
                btn.visibility = View.GONE
            }
            is BotOverlayStatus.Drawing -> {
                dotBg?.setColor(Color.parseColor("#10B981"))
                label.text = "Solving ${status.current}/${status.total}"
                btn.visibility = View.GONE
            }
            is BotOverlayStatus.Solved -> {
                dotBg?.setColor(Color.parseColor("#10B981"))
                label.text = "Solved ${status.regionCount}!"
                btn.text = "⚡ Solve"
                btn.visibility = View.VISIBLE
            }
            is BotOverlayStatus.Error -> {
                dotBg?.setColor(Color.parseColor("#F43F5E"))
                label.text = "Retry"
                btn.text = "⚡ Retry"
                btn.visibility = View.VISIBLE
            }
        }
    }

    private fun onSingleClickSolve() {
        if (activeSolveJob?.isActive == true) return
        val scope = serviceScope ?: return

        activeSolveJob = scope.launch {
            try {
                BotStateBus.setStatus(BotOverlayStatus.Capturing)
                setPillVisibility(View.INVISIBLE)
                delay(120L)

                val screenshot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    captureScreenApi30()
                } else {
                    null
                }

                setPillVisibility(View.VISIBLE)

                if (screenshot == null) {
                    BotStateBus.setStatus(
                        BotOverlayStatus.Error("Screen capture requires Android 11+ (API 30).")
                    )
                    delay(3000L)
                    BotStateBus.setStatus(BotOverlayStatus.Ready)
                    return@launch
                }

                val outcome = visionRepository.analyzeVerifyAndSolve(screenshot) { phase ->
                    when (phase) {
                        BotAnalysisPhase.READING_SCREEN -> BotStateBus.setStatus(BotOverlayStatus.Analyzing)
                        BotAnalysisPhase.SOLVING_AND_VERIFYING -> BotStateBus.setStatus(BotOverlayStatus.Solving)
                        BotAnalysisPhase.SELF_CORRECTING -> BotStateBus.setStatus(BotOverlayStatus.SelfCorrecting)
                        BotAnalysisPhase.COMPLETED -> Unit
                    }
                }

                when (outcome) {
                    is BotAnalysisOutcome.VerifiedSolution -> {
                        BotStateBus.recordSolve(
                            source = "Live Screen Bot",
                            board = outcome.board,
                            solved = outcome.solved,
                            selfCorrected = outcome.selfCorrected,
                        )
                        val settings = BotStateBus.settings.value
                        val bounds = outcome.board.boardBounds
                            ?: NormalizedRect(0.06f, 0.18f, 0.94f, 0.82f)

                        if (settings.showPreviewBeforeDrag) {
                            showSolutionPreview(
                                outcome.board,
                                outcome.solved,
                                bounds,
                                screenshot.width,
                                screenshot.height,
                            )
                            delay(650L)
                            detachPreviewOverlay()
                        }

                        if (settings.autoDrawOnSingleClick) {
                            executeSolutionGestures(
                                board = outcome.board,
                                regions = outcome.solved.regions,
                                bounds = bounds,
                                screenW = screenshot.width.toFloat(),
                                screenH = screenshot.height.toFloat(),
                                dragDurationMs = settings.dragSpeed.durationMs,
                            )
                        }

                        BotStateBus.setStatus(
                            BotOverlayStatus.Solved(
                                regionCount = outcome.solved.regions.size,
                                selfCorrected = outcome.selfCorrected,
                            )
                        )
                        delay(2600L)
                        BotStateBus.setStatus(BotOverlayStatus.Ready)
                    }

                    is BotAnalysisOutcome.UnsolvableAfterRetry -> {
                        BotStateBus.setStatus(BotOverlayStatus.Error(outcome.reason))
                        delay(3500L)
                        BotStateBus.setStatus(BotOverlayStatus.Ready)
                    }

                    is BotAnalysisOutcome.Error -> {
                        BotStateBus.setStatus(BotOverlayStatus.Error(outcome.message))
                        delay(3500L)
                        BotStateBus.setStatus(BotOverlayStatus.Ready)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Single-click solve failed", e)
                setPillVisibility(View.VISIBLE)
                detachPreviewOverlay()
                BotStateBus.setStatus(BotOverlayStatus.Error(e.localizedMessage ?: "Solve failed"))
                delay(3000L)
                BotStateBus.setStatus(BotOverlayStatus.Ready)
            }
        }
    }

    private fun setPillVisibility(visibility: Int) {
        pillContainer?.visibility = visibility
    }

    private fun setPillTouchable(touchable: Boolean) {
        val wm = windowManager ?: return
        val pill = pillContainer ?: return
        val params = pillParams ?: return
        params.flags = if (touchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        pill.alpha = if (touchable) 1.0f else 0.3f
        try {
            wm.updateViewLayout(pill, params)
        } catch (_: Exception) {
        }
    }

    private suspend fun executeSolutionGestures(
        board: PuzzleBoard,
        regions: List<SolvedRegion>,
        bounds: NormalizedRect,
        screenW: Float,
        screenH: Float,
        dragDurationMs: Long,
    ) {
        val displayMetrics = resources.displayMetrics
        val targetW = displayMetrics.widthPixels.toFloat().coerceAtLeast(screenW)
        val targetH = displayMetrics.heightPixels.toFloat().coerceAtLeast(screenH)

        val boardLeftPx = bounds.left * targetW
        val boardTopPx = bounds.top * targetH
        val boardWidthPx = bounds.width * targetW
        val boardHeightPx = bounds.height * targetH
        val cellW = boardWidthPx / board.cols.toFloat()
        val cellH = boardHeightPx / board.rows.toFloat()

        val orderedRegions = regions.sortedWith(compareBy({ it.topRow }, { it.leftCol }))

        setPillTouchable(false)
        try {
            orderedRegions.forEachIndexed { index, region ->
                BotStateBus.setStatus(BotOverlayStatus.Drawing(index + 1, orderedRegions.size))

                val startX = boardLeftPx + (region.leftCol + 0.5f) * cellW
                val startY = boardTopPx + (region.topRow + 0.5f) * cellH
                val endX = boardLeftPx + (region.rightCol + 0.5f) * cellW
                val endY = boardTopPx + (region.bottomRow + 0.5f) * cellH

                val isSingleCell = region.width == 1 && region.height == 1
                val duration = if (isSingleCell) 80L else dragDurationMs
                dispatchDragGesture(startX, startY, endX, endY, duration)
                delay(90L)
            }
        } finally {
            setPillTouchable(true)
        }
    }

    private suspend fun dispatchDragGesture(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(startX, startY)
            if (abs(endX - startX) < 1f && abs(endY - startY) < 1f) {
                lineTo(startX + 2f, startY + 2f)
            } else {
                lineTo(endX, endY)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(50L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) {
            cont.resume(false)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun captureScreenApi30(): Bitmap? = suspendCancellableCoroutine { cont ->
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        var bitmap: Bitmap? = null
                        try {
                            val hw = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                            bitmap = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to unwrap screenshot bitmap", e)
                        } finally {
                            buffer.close()
                        }
                        if (cont.isActive) cont.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.e(TAG, "takeScreenshot failed with errorCode=$errorCode")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "takeScreenshot threw exception", e)
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun showSolutionPreview(
        board: PuzzleBoard,
        solved: SolveResult.Solved,
        bounds: NormalizedRect,
        bitmapW: Int,
        bitmapH: Int,
    ) {
        detachPreviewOverlay()
        val wm = windowManager ?: return
        val view = SolutionOverlayView(this, board, solved.regions, bounds, bitmapW, bitmapH)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        previewOverlayView = view
        wm.addView(view, params)
    }

    private fun detachPreviewOverlay() {
        val view = previewOverlayView ?: return
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
        }
        previewOverlayView = null
    }
}

private class SolutionOverlayView(
    context: Context,
    private val board: PuzzleBoard,
    private val regions: List<SolvedRegion>,
    private val bounds: NormalizedRect,
    private val refW: Int,
    private val refH: Int,
) : View(context) {

    private val palette = intArrayOf(
        Color.parseColor("#2563EB"),
        Color.parseColor("#10B981"),
        Color.parseColor("#A855F7"),
        Color.parseColor("#06B6D4"),
        Color.parseColor("#EF4444"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#EC4899"),
        Color.parseColor("#F97316"),
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(refW.toFloat())
        val h = height.toFloat().coerceAtLeast(refH.toFloat())
        val boardLeft = bounds.left * w
        val boardTop = bounds.top * h
        val cellW = (bounds.width * w) / board.cols.toFloat()
        val cellH = (bounds.height * h) / board.rows.toFloat()
        val inset = 6f

        regions.forEachIndexed { idx, region ->
            val baseColor = palette[idx % palette.size]
            fillPaint.color = Color.argb(
                95,
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor)
            )
            strokePaint.color = baseColor

            val rect = RectF(
                boardLeft + region.leftCol * cellW + inset,
                boardTop + region.topRow * cellH + inset,
                boardLeft + (region.rightCol + 1) * cellW - inset,
                boardTop + (region.bottomRow + 1) * cellH - inset,
            )
            canvas.drawRoundRect(rect, 18f, 18f, fillPaint)
            canvas.drawRoundRect(rect, 18f, 18f, strokePaint)
        }
    }
}
