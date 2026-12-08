package com.example.puzzle

enum class ClueShape(val displayName: String, val shortTag: String) {
    ANY("Open-Box (Any)", "ANY"),
    SQUARE("Square Only", "SQR"),
    HORIZONTAL("Horizontal Only", "HOR"),
    VERTICAL("Vertical Only", "VER");

    fun matches(width: Int, height: Int): Boolean = when (this) {
        ANY -> width >= 1 && height >= 1
        SQUARE -> width == height && width >= 1
        HORIZONTAL -> width > height && height >= 1
        VERTICAL -> height > width && width >= 1
    }
}

data class Clue(
    val id: Int,
    val row: Int,
    val col: Int,
    val shape: ClueShape,
    val number: Int? = null,
    val colorIndex: Int = id,
)

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isValid(): Boolean =
        left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f &&
            right > left + 0.05f && bottom > top + 0.05f
}

data class PuzzleBoard(
    val id: String = "",
    val title: String = "Captured Puzzle",
    val rows: Int,
    val cols: Int,
    val clues: List<Clue>,
    val boardBounds: NormalizedRect? = null,
    val aiNotes: String = "",
)

data class SolvedRegion(
    val clue: Clue,
    val topRow: Int,
    val leftCol: Int,
    val bottomRow: Int,
    val rightCol: Int,
) {
    val width: Int get() = rightCol - leftCol + 1
    val height: Int get() = bottomRow - topRow + 1
    val area: Int get() = width * height

    fun contains(row: Int, col: Int): Boolean =
        row in topRow..bottomRow && col in leftCol..rightCol
}

data class VerificationCheck(
    val label: String,
    val passed: Boolean,
    val detail: String,
)

data class VerificationReport(
    val passed: Boolean,
    val checks: List<VerificationCheck>,
    val summary: String,
)

sealed interface SolveResult {
    data class Solved(
        val regions: List<SolvedRegion>,
        val verification: VerificationReport,
        val elapsedMs: Long,
        val searchSteps: Int,
    ) : SolveResult

    data class Unsolvable(
        val reason: String,
        val elapsedMs: Long,
        val searchSteps: Int,
    ) : SolveResult
}
