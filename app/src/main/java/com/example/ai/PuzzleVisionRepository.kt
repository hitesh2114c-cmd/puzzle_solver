package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.puzzle.Clue
import com.example.puzzle.ClueShape
import com.example.puzzle.NormalizedRect
import com.example.puzzle.PuzzleBoard
import com.example.puzzle.ShikakuSolver
import com.example.puzzle.SolveResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "PuzzleVisionRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIM = 1440

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class BotAnalysisPhase(val label: String) {
    READING_SCREEN("Reading screen with Gemini Vision..."),
    SOLVING_AND_VERIFYING("Running solver & verifying constraints..."),
    SELF_CORRECTING("Self-verifying board & correcting ambiguities..."),
    COMPLETED("Verified & solved"),
}

sealed interface BotAnalysisOutcome {
    data class VerifiedSolution(
        val board: PuzzleBoard,
        val solved: SolveResult.Solved,
        val selfCorrected: Boolean,
    ) : BotAnalysisOutcome

    data class UnsolvableAfterRetry(
        val board: PuzzleBoard?,
        val reason: String,
    ) : BotAnalysisOutcome

    data class Error(
        val message: String,
    ) : BotAnalysisOutcome
}

class PuzzleVisionRepository {

    private val boardSchema = Schema.obj(
        properties = mapOf(
            "rows" to Schema.integer(description = "Total number of grid rows (e.g. 7 or 8)"),
            "cols" to Schema.integer(description = "Total number of grid columns (e.g. 7 or 8)"),
            "boardLeft" to Schema.integer(description = "Left edge of the outer puzzle grid border in 0..1000 normalized screen coordinates"),
            "boardTop" to Schema.integer(description = "Top edge of the outer puzzle grid border in 0..1000 normalized screen coordinates"),
            "boardRight" to Schema.integer(description = "Right edge of the outer puzzle grid border in 0..1000 normalized screen coordinates"),
            "boardBottom" to Schema.integer(description = "Bottom edge of the outer puzzle grid border in 0..1000 normalized screen coordinates"),
            "analysisSummary" to Schema.string(description = "Brief explanation of grid dimensions and special clue shapes spotted"),
            "clues" to Schema.array(
                description = "All puzzle clue tiles inside the grid",
                items = Schema.obj(
                    properties = mapOf(
                        "row" to Schema.integer(description = "0-based row index from top (0 to rows-1)"),
                        "col" to Schema.integer(description = "0-based column index from left (0 to cols-1)"),
                        "shape" to Schema.enumeration(
                            values = listOf("ANY", "SQUARE", "HORIZONTAL", "VERTICAL"),
                            description = "ANY = bright center with 4 duller protruding side tabs (open-box/cross shape); SQUARE = solid rounded square without side tabs; HORIZONTAL = solid wider-than-tall horizontal pill without side tabs; VERTICAL = solid taller-than-wide vertical pill without side tabs"
                        ),
                        "number" to Schema.integer(
                            description = "Integer printed on the clue, or 0 if blank/unnumbered (undefined area)",
                            nullable = true
                        ),
                    ),
                    optionalProperties = listOf("number")
                )
            )
        ),
        optionalProperties = listOf("analysisSummary")
    )

    private val systemPrompt = content {
        text(
            """
            You are an expert computer-vision parser for shape-constrained Shikaku (Rectangles) puzzle games.
            Your job is to inspect a game screenshot and extract:
            1. The exact outer bounding box of the grid (`boardLeft`, `boardTop`, `boardRight`, `boardBottom`) on a 0..1000 normalized scale.
            2. The exact grid dimensions (`rows`, `cols`). Count the grid lines carefully!
            3. Every single clue tile `(row, col, shape, number)` using 0-based indexing (`row = 0` is top row, `col = 0` is leftmost col).

            CRITICAL SHAPE CLASSIFICATION RULES:
            - `ANY` (open-box / 4-tabbed cross shape): Has a bright saturated center square AND 4 duller/translucent protruding flaps/tabs on top, bottom, left, and right (looks like an unfolded/open square box or plus-sign silhouette with dashed outer edges). Can have a number OR be blank (`number = 0` / null).
            - `SQUARE`: A solid rounded square with a crisp inner white dashed square border and NO outer dull protruding flaps on the 4 sides. Can have a number OR be blank (`number = 0` / null).
            - `HORIZONTAL`: A solid rounded horizontal pill/rectangle noticeably wider than tall, with inner white dashed border and NO outer flaps. Can have a number OR be blank.
            - `VERTICAL`: A solid rounded vertical pill/rectangle noticeably taller than wide, with inner white dashed border and NO outer flaps. Can have a number OR be blank.

            NUMBER RULES:
            - If a white integer is printed inside the tile, output that exact integer.
            - If the tile has NO number inside it (blank/undefined), output `0` (or null).

            Be extraordinarily precise about row/column coordinates and distinguishing `ANY` (has 4 outer translucent tabs) from `SQUARE` (clean square without outer tabs).
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = boardSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private suspend fun streamBoardJson(promptContent: Content): String =
        runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

    suspend fun analyzeVerifyAndSolve(
        bitmap: Bitmap,
        onPhaseUpdate: (BotAnalysisPhase) -> Unit = {},
    ): BotAnalysisOutcome {
        return try {
            val preparedBitmap = withContext(Dispatchers.Default) {
                prepareBitmapForVision(bitmap)
            }

            // Pass 1: Read screen with Gemini Vision
            onPhaseUpdate(BotAnalysisPhase.READING_SCREEN)
            val pass1Prompt = content {
                image(preparedBitmap)
                text(
                    "Analyze this puzzle screen. Detect the exact grid bounds (0..1000), rows, cols, " +
                        "and every clue tile with its exact 0-based (row, col), shape (ANY, SQUARE, HORIZONTAL, VERTICAL), " +
                        "and number (or 0 if blank)."
                )
            }
            val json1 = streamBoardJson(pass1Prompt)
            if (json1.isBlank()) {
                return BotAnalysisOutcome.Error("AI returned an empty response while reading the screen.")
            }

            val board1 = parseBoardFromJson(json1, title = "Screen Capture")

            // Pass 2: Solve & Verify
            onPhaseUpdate(BotAnalysisPhase.SOLVING_AND_VERIFYING)
            val result1 = withContext(Dispatchers.Default) {
                ShikakuSolver.solve(board1)
            }
            if (result1 is SolveResult.Solved) {
                onPhaseUpdate(BotAnalysisPhase.COMPLETED)
                return BotAnalysisOutcome.VerifiedSolution(
                    board = board1,
                    solved = result1,
                    selfCorrected = false,
                )
            }

            // Pass 3: Self-Correction Vision Pass when Solver detects conflict
            val failReason1 = (result1 as SolveResult.Unsolvable).reason
            Log.w(TAG, "Initial board unsolvable ($failReason1); running AI self-correction pass")
            onPhaseUpdate(BotAnalysisPhase.SELF_CORRECTING)

            val correctionPrompt = content {
                image(preparedBitmap)
                text(
                    buildString {
                        appendLine("Your previous board extraction could not be solved.")
                        appendLine("Solver verification error: $failReason1")
                        appendLine("Previous extraction (${board1.rows}x${board1.cols}, ${board1.clues.size} clues):")
                        board1.clues.forEach { c ->
                            appendLine("  - (${c.row}, ${c.col}) shape=${c.shape.name} number=${c.number ?: 0}")
                        }
                        appendLine()
                        appendLine("Re-examine the image very carefully:")
                        appendLine("1. Verify grid rows and cols count.")
                        appendLine("2. Verify every clue's exact 0-based row and col.")
                        appendLine("3. Distinguish ANY (center square + 4 duller protruding side tabs) from SQUARE (solid rounded square with NO outer side tabs), HORIZONTAL (wider than tall), and VERTICAL (taller than wide).")
                        appendLine("4. Check every digit carefully (e.g., 3 vs 8, 6 vs 8, 4 vs 9, or blank=0).")
                        appendLine("Output the corrected complete JSON board.")
                    }
                )
            }

            val json2 = streamBoardJson(correctionPrompt)
            if (json2.isBlank()) {
                return BotAnalysisOutcome.UnsolvableAfterRetry(board1, failReason1)
            }

            val board2 = parseBoardFromJson(json2, title = "Self-Verified Capture")
            onPhaseUpdate(BotAnalysisPhase.SOLVING_AND_VERIFYING)
            val result2 = withContext(Dispatchers.Default) {
                ShikakuSolver.solve(board2)
            }

            when (result2) {
                is SolveResult.Solved -> {
                    onPhaseUpdate(BotAnalysisPhase.COMPLETED)
                    BotAnalysisOutcome.VerifiedSolution(
                        board = board2,
                        solved = result2,
                        selfCorrected = true,
                    )
                }
                is SolveResult.Unsolvable -> {
                    BotAnalysisOutcome.UnsolvableAfterRetry(board2, result2.reason)
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision analysis timed out", e)
            BotAnalysisOutcome.Error("AI screen analysis timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision analysis failed", e)
            BotAnalysisOutcome.Error(e.localizedMessage ?: "Failed to analyze puzzle screen.")
        }
    }

    private fun parseBoardFromJson(jsonString: String, title: String): PuzzleBoard {
        val root = JSONObject(jsonString)
        val rows = root.getInt("rows").coerceIn(2, 16)
        val cols = root.getInt("cols").coerceIn(2, 16)

        val left = (root.optInt("boardLeft", 50).coerceIn(0, 1000)) / 1000f
        val top = (root.optInt("boardTop", 150).coerceIn(0, 1000)) / 1000f
        val right = (root.optInt("boardRight", 950).coerceIn(0, 1000)) / 1000f
        val bottom = (root.optInt("boardBottom", 850).coerceIn(0, 1000)) / 1000f
        val bounds = NormalizedRect(left, top, right, bottom).takeIf { it.isValid() }

        val summary = root.optString("analysisSummary", "").trim()
        val cluesJson = root.getJSONArray("clues")
        val clues = mutableListOf<Clue>()

        for (i in 0 until cluesJson.length()) {
            val item = cluesJson.getJSONObject(i)
            val r = item.getInt("row")
            val c = item.getInt("col")
            val shapeStr = item.optString("shape", "ANY").uppercase()
            val shape = ClueShape.entries.firstOrNull { it.name == shapeStr } ?: ClueShape.ANY
            val rawNum = if (item.isNull("number")) 0 else item.optInt("number", 0)
            val number = if (rawNum > 0) rawNum else null
            clues += Clue(
                id = i,
                row = r,
                col = c,
                shape = shape,
                number = number,
                colorIndex = i % 12,
            )
        }

        return PuzzleBoard(
            id = "vision_${System.currentTimeMillis()}",
            title = title,
            rows = rows,
            cols = cols,
            clues = clues,
            boardBounds = bounds,
            aiNotes = summary,
        )
    }

    private fun prepareBitmapForVision(source: Bitmap): Bitmap {
        val maxDim = max(source.width, source.height)
        if (maxDim <= MAX_IMAGE_DIM) {
            return if (source.config == Bitmap.Config.ARGB_8888) {
                source
            } else {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        val scale = MAX_IMAGE_DIM.toFloat() / maxDim.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}
