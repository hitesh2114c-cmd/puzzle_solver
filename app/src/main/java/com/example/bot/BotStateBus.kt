package com.example.bot

import com.example.puzzle.PuzzleBoard
import com.example.puzzle.SolveResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DragSpeed(val label: String, val durationMs: Long) {
    FAST("Fast", 150L),
    BALANCED("Balanced", 240L),
    SAFE("Careful", 380L),
}

sealed interface BotOverlayStatus {
    data object Ready : BotOverlayStatus
    data object Capturing : BotOverlayStatus
    data object Analyzing : BotOverlayStatus
    data object Solving : BotOverlayStatus
    data object SelfCorrecting : BotOverlayStatus
    data class Drawing(val current: Int, val total: Int) : BotOverlayStatus
    data class Solved(val regionCount: Int, val selfCorrected: Boolean) : BotOverlayStatus
    data class Error(val message: String) : BotOverlayStatus
}

data class BotSettings(
    val autoDrawOnSingleClick: Boolean = true,
    val showPreviewBeforeDrag: Boolean = true,
    val dragSpeed: DragSpeed = DragSpeed.BALANCED,
    val showFloatingPill: Boolean = true,
)

data class SolveLogEntry(
    val id: Long,
    val timestampMs: Long,
    val source: String,
    val gridLabel: String,
    val regionCount: Int,
    val solveMs: Long,
    val selfCorrected: Boolean,
    val verified: Boolean,
    val summary: String,
)

object BotStateBus {
    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _status = MutableStateFlow<BotOverlayStatus>(BotOverlayStatus.Ready)
    val status: StateFlow<BotOverlayStatus> = _status.asStateFlow()

    private val _settings = MutableStateFlow(BotSettings())
    val settings: StateFlow<BotSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<SolveLogEntry>>(emptyList())
    val history: StateFlow<List<SolveLogEntry>> = _history.asStateFlow()

    private val _lastSolvedPair = MutableStateFlow<Pair<PuzzleBoard, SolveResult.Solved>?>(null)
    val lastSolvedPair: StateFlow<Pair<PuzzleBoard, SolveResult.Solved>?> = _lastSolvedPair.asStateFlow()

    fun setServiceConnected(connected: Boolean) {
        _isServiceConnected.value = connected
        if (!connected) {
            _status.value = BotOverlayStatus.Ready
        }
    }

    fun setStatus(newStatus: BotOverlayStatus) {
        _status.value = newStatus
    }

    fun updateSettings(transform: (BotSettings) -> BotSettings) {
        _settings.update(transform)
    }

    fun recordSolve(
        source: String,
        board: PuzzleBoard,
        solved: SolveResult.Solved,
        selfCorrected: Boolean,
    ) {
        _lastSolvedPair.value = board to solved
        val entry = SolveLogEntry(
            id = System.nanoTime(),
            timestampMs = System.currentTimeMillis(),
            source = source,
            gridLabel = "${board.rows}×${board.cols}",
            regionCount = solved.regions.size,
            solveMs = solved.elapsedMs,
            selfCorrected = selfCorrected,
            verified = solved.verification.passed,
            summary = solved.verification.summary,
        )
        _history.update { listOf(entry) + it.take(19) }
    }
}
