package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BotAnalysisOutcome
import com.example.ai.BotAnalysisPhase
import com.example.ai.PuzzleVisionRepository
import com.example.bot.BotStateBus
import com.example.puzzle.ClueShape
import com.example.puzzle.PuzzleBoard
import com.example.puzzle.SamplePuzzles
import com.example.puzzle.ShikakuSolver
import com.example.puzzle.SolutionVerifier
import com.example.puzzle.SolveResult
import com.example.puzzle.SolvedRegion
import com.example.puzzle.VerificationReport
import com.example.ui.components.renderBoardToBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "GridBotViewModel"

sealed interface AnalyzerUiState {
    data object Idle : AnalyzerUiState
    data class Running(
        val bitmap: Bitmap,
        val sourceLabel: String,
        val phase: BotAnalysisPhase,
    ) : AnalyzerUiState

    data class Solved(
        val bitmap: Bitmap,
        val sourceLabel: String,
        val board: PuzzleBoard,
        val solveResult: SolveResult.Solved,
        val selfCorrected: Boolean,
    ) : AnalyzerUiState

    data class Unsolvable(
        val bitmap: Bitmap,
        val sourceLabel: String,
        val board: PuzzleBoard?,
        val reason: String,
    ) : AnalyzerUiState

    data class Error(
        val bitmap: Bitmap?,
        val message: String,
    ) : AnalyzerUiState
}

data class SandboxUiState(
    val board: PuzzleBoard = SamplePuzzles.reference8x8(),
    val userRegions: List<SolvedRegion> = emptyList(),
    val isBotSolving: Boolean = false,
    val botPhase: BotAnalysisPhase? = null,
    val botSelfCorrected: Boolean = false,
    val verificationReport: VerificationReport? = null,
    val errorMessage: String? = null,
)

class GridBotViewModel : ViewModel() {

    private val visionRepository by lazy { PuzzleVisionRepository() }

    private val _analyzerState = MutableStateFlow<AnalyzerUiState>(AnalyzerUiState.Idle)
    val analyzerState: StateFlow<AnalyzerUiState> = _analyzerState.asStateFlow()

    private val _sandboxState = MutableStateFlow(SandboxUiState())
    val sandboxState: StateFlow<SandboxUiState> = _sandboxState.asStateFlow()

    private var analyzerJob: Job? = null
    private var sandboxBotJob: Job? = null

    fun analyzeImageUri(context: Context, uri: Uri) {
        analyzerJob?.cancel()
        analyzerJob = viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                loadBitmapFromUri(context, uri)
            }
            if (bitmap == null) {
                _analyzerState.value = AnalyzerUiState.Error(
                    bitmap = null,
                    message = "Could not decode the selected screenshot."
                )
                return@launch
            }
            runVisionAnalysis(bitmap, "Uploaded Screenshot")
        }
    }

    fun analyzePresetWithAi(board: PuzzleBoard) {
        analyzerJob?.cancel()
        analyzerJob = viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                renderBoardToBitmap(board)
            }
            runVisionAnalysis(bitmap, board.title)
        }
    }

    private suspend fun runVisionAnalysis(bitmap: Bitmap, sourceLabel: String) {
        _analyzerState.value = AnalyzerUiState.Running(
            bitmap = bitmap,
            sourceLabel = sourceLabel,
            phase = BotAnalysisPhase.READING_SCREEN,
        )
        try {
            val outcome = visionRepository.analyzeVerifyAndSolve(bitmap) { phase ->
                _analyzerState.value = AnalyzerUiState.Running(
                    bitmap = bitmap,
                    sourceLabel = sourceLabel,
                    phase = phase,
                )
            }
            when (outcome) {
                is BotAnalysisOutcome.VerifiedSolution -> {
                    BotStateBus.recordSolve(
                        source = "Analyzer ($sourceLabel)",
                        board = outcome.board,
                        solved = outcome.solved,
                        selfCorrected = outcome.selfCorrected,
                    )
                    _analyzerState.value = AnalyzerUiState.Solved(
                        bitmap = bitmap,
                        sourceLabel = sourceLabel,
                        board = outcome.board,
                        solveResult = outcome.solved,
                        selfCorrected = outcome.selfCorrected,
                    )
                }
                is BotAnalysisOutcome.UnsolvableAfterRetry -> {
                    _analyzerState.value = AnalyzerUiState.Unsolvable(
                        bitmap = bitmap,
                        sourceLabel = sourceLabel,
                        board = outcome.board,
                        reason = outcome.reason,
                    )
                }
                is BotAnalysisOutcome.Error -> {
                    _analyzerState.value = AnalyzerUiState.Error(
                        bitmap = bitmap,
                        message = outcome.message,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Analyzer failed", e)
            _analyzerState.value = AnalyzerUiState.Error(
                bitmap = bitmap,
                message = e.localizedMessage ?: "Unexpected error analyzing screenshot."
            )
        }
    }

    fun cycleClueShapeAndResolve(clueId: Int) {
        val current = _analyzerState.value
        val (bitmap, label, board) = when (current) {
            is AnalyzerUiState.Unsolvable -> Triple(current.bitmap, current.sourceLabel, current.board)
            is AnalyzerUiState.Solved -> Triple(current.bitmap, current.sourceLabel, current.board)
            else -> return
        }
        if (board == null) return

        val shapes = ClueShape.entries
        val updatedClues = board.clues.map { c ->
            if (c.id == clueId) {
                val next = shapes[(shapes.indexOf(c.shape) + 1) % shapes.size]
                c.copy(shape = next)
            } else {
                c
            }
        }
        val updatedBoard = board.copy(clues = updatedClues)
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                ShikakuSolver.solve(updatedBoard)
            }
            when (res) {
                is SolveResult.Solved -> {
                    _analyzerState.value = AnalyzerUiState.Solved(
                        bitmap = bitmap,
                        sourceLabel = label,
                        board = updatedBoard,
                        solveResult = res,
                        selfCorrected = true,
                    )
                }
                is SolveResult.Unsolvable -> {
                    _analyzerState.value = AnalyzerUiState.Unsolvable(
                        bitmap = bitmap,
                        sourceLabel = label,
                        board = updatedBoard,
                        reason = res.reason,
                    )
                }
            }
        }
    }

    // --- Sandbox Actions ---

    fun selectSandboxBoard(board: PuzzleBoard) {
        sandboxBotJob?.cancel()
        _sandboxState.value = SandboxUiState(board = board)
    }

    fun generateNewSandboxBoard(rows: Int = 7, cols: Int = 7) {
        sandboxBotJob?.cancel()
        _sandboxState.value = SandboxUiState(
            board = SamplePuzzles.generateRandomPuzzle(rows, cols)
        )
    }

    fun clearSandboxRegions() {
        sandboxBotJob?.cancel()
        _sandboxState.update {
            it.copy(
                userRegions = emptyList(),
                isBotSolving = false,
                botPhase = null,
                verificationReport = null,
                errorMessage = null,
            )
        }
    }

    fun placeManualRegion(topRow: Int, leftCol: Int, bottomRow: Int, rightCol: Int) {
        val state = _sandboxState.value
        if (state.isBotSolving) return
        val board = state.board

        val enclosedClues = board.clues.filter { clue ->
            clue.row in topRow..bottomRow && clue.col in leftCol..rightCol
        }
        if (enclosedClues.size != 1) {
            _sandboxState.update {
                it.copy(errorMessage = "Each rectangle must enclose exactly 1 clue (found ${enclosedClues.size}).")
            }
            return
        }
        val clue = enclosedClues.first()
        val width = rightCol - leftCol + 1
        val height = bottomRow - topRow + 1
        val area = width * height

        if (!clue.shape.matches(width, height)) {
            _sandboxState.update {
                it.copy(errorMessage = "${clue.shape.displayName} clue cannot be ${height}×${width}.")
            }
            return
        }
        if (clue.number != null && area != clue.number) {
            _sandboxState.update {
                it.copy(errorMessage = "Clue requires area ${clue.number}, but selected area is $area.")
            }
            return
        }

        val newRegion = SolvedRegion(clue, topRow, leftCol, bottomRow, rightCol)
        val filtered = state.userRegions.filterNot { existing ->
            existing.clue.id == clue.id || rectsOverlap(existing, newRegion)
        }
        val updated = filtered + newRegion
        val report = if (updated.size == board.clues.size) {
            SolutionVerifier.verify(board, updated)
        } else {
            null
        }
        _sandboxState.update {
            it.copy(
                userRegions = updated,
                verificationReport = report,
                errorMessage = null,
            )
        }
    }

    fun removeSandboxRegionAt(row: Int, col: Int) {
        val state = _sandboxState.value
        if (state.isBotSolving) return
        val updated = state.userRegions.filterNot { it.contains(row, col) }
        if (updated.size != state.userRegions.size) {
            _sandboxState.update {
                it.copy(userRegions = updated, verificationReport = null, errorMessage = null)
            }
        }
    }

    /**
     * 1-Click AI Bot Solve inside the Sandbox:
     * Renders the current Sandbox board to a screen Bitmap, sends it to Gemini Vision,
     * self-verifies the solution, and animates drawing every region sequentially.
     */
    fun solveSandboxWithAiBot() {
        val currentBoard = _sandboxState.value.board
        sandboxBotJob?.cancel()
        sandboxBotJob = viewModelScope.launch {
            _sandboxState.update {
                it.copy(
                    userRegions = emptyList(),
                    isBotSolving = true,
                    botPhase = BotAnalysisPhase.READING_SCREEN,
                    botSelfCorrected = false,
                    verificationReport = null,
                    errorMessage = null,
                )
            }

            try {
                val screenBmp = withContext(Dispatchers.Default) {
                    renderBoardToBitmap(currentBoard)
                }
                val outcome = visionRepository.analyzeVerifyAndSolve(screenBmp) { phase ->
                    _sandboxState.update { it.copy(botPhase = phase) }
                }

                when (outcome) {
                    is BotAnalysisOutcome.VerifiedSolution -> {
                        BotStateBus.recordSolve(
                            source = "Sandbox AI Bot",
                            board = outcome.board,
                            solved = outcome.solved,
                            selfCorrected = outcome.selfCorrected,
                        )
                        val ordered = outcome.solved.regions.sortedWith(
                            compareBy({ it.topRow }, { it.leftCol })
                        )
                        val speedMs = BotStateBus.settings.value.dragSpeed.durationMs
                        val placed = mutableListOf<SolvedRegion>()
                        for (region in ordered) {
                            placed += region
                            _sandboxState.update {
                                it.copy(
                                    userRegions = placed.toList(),
                                    botSelfCorrected = outcome.selfCorrected,
                                )
                            }
                            delay(speedMs.coerceIn(110L, 260L))
                        }
                        _sandboxState.update {
                            it.copy(
                                isBotSolving = false,
                                botPhase = BotAnalysisPhase.COMPLETED,
                                verificationReport = outcome.solved.verification,
                            )
                        }
                    }

                    is BotAnalysisOutcome.UnsolvableAfterRetry -> {
                        _sandboxState.update {
                            it.copy(
                                isBotSolving = false,
                                botPhase = null,
                                errorMessage = outcome.reason,
                            )
                        }
                    }

                    is BotAnalysisOutcome.Error -> {
                        _sandboxState.update {
                            it.copy(
                                isBotSolving = false,
                                botPhase = null,
                                errorMessage = outcome.message,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sandbox AI Bot solve failed", e)
                _sandboxState.update {
                    it.copy(
                        isBotSolving = false,
                        botPhase = null,
                        errorMessage = e.localizedMessage ?: "AI Bot solve failed.",
                    )
                }
            }
        }
    }

    private fun rectsOverlap(a: SolvedRegion, b: SolvedRegion): Boolean {
        return a.leftCol <= b.rightCol && a.rightCol >= b.leftCol &&
            a.topRow <= b.bottomRow && a.bottomRow >= b.topRow
    }

    private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load image URI", e)
            null
        }
    }
}
