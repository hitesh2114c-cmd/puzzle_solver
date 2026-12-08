package com.example.puzzle

import kotlin.math.min
import kotlin.random.Random

object SamplePuzzles {

    // Exact 8x8 puzzle from User Reference Image 1 & Solution Image 2
    fun reference8x8(): PuzzleBoard = PuzzleBoard(
        id = "ref_8x8",
        title = "Reference 8×8 • Squares & Open-Box",
        rows = 8,
        cols = 8,
        clues = listOf(
            Clue(0, 0, 3, ClueShape.SQUARE, null, 0),
            Clue(1, 0, 7, ClueShape.ANY, 4, 1),
            Clue(2, 1, 0, ClueShape.ANY, 3, 8),
            Clue(3, 2, 4, ClueShape.SQUARE, null, 2),
            Clue(4, 2, 7, ClueShape.ANY, 6, 3),
            Clue(5, 3, 0, ClueShape.ANY, 6, 4),
            Clue(6, 4, 7, ClueShape.ANY, 4, 5),
            Clue(7, 5, 0, ClueShape.ANY, 3, 9),
            Clue(8, 5, 3, ClueShape.SQUARE, null, 7),
            Clue(9, 6, 7, ClueShape.ANY, 4, 6),
            Clue(10, 7, 0, ClueShape.ANY, 8, 0),
            Clue(11, 7, 4, ClueShape.SQUARE, null, 1),
        ),
        aiNotes = "8×8 reference puzzle featuring open-box numbered clues and solid unnumbered square-only clues."
    )

    // Exact 7x7 puzzle from User Reference Image 3 & Solution Image 4
    fun reference7x7(): PuzzleBoard = PuzzleBoard(
        id = "ref_7x7",
        title = "Reference 7×7 • Horizontal, Square & Undefined",
        rows = 7,
        cols = 7,
        clues = listOf(
            Clue(0, 0, 3, ClueShape.ANY, 6, 0),
            Clue(1, 1, 3, ClueShape.ANY, 8, 1),
            Clue(2, 1, 4, ClueShape.ANY, null, 10),
            Clue(3, 2, 0, ClueShape.ANY, 3, 2),
            Clue(4, 2, 1, ClueShape.ANY, 2, 3),
            Clue(5, 3, 0, ClueShape.SQUARE, 4, 4),
            Clue(6, 3, 6, ClueShape.HORIZONTAL, 3, 5),
            Clue(7, 4, 5, ClueShape.ANY, 2, 9),
            Clue(8, 4, 6, ClueShape.ANY, 2, 7),
            Clue(9, 5, 2, ClueShape.ANY, null, 6),
            Clue(10, 5, 3, ClueShape.ANY, 3, 0),
            Clue(11, 6, 3, ClueShape.ANY, 4, 10),
        ),
        aiNotes = "7×7 reference puzzle with horizontal-only 3, square-only 4, and undefined open-box clues."
    )

    // 7x7 Showcase with all 4 clue shapes (Vertical, Horizontal, Square, Open-Box + Undefined)
    fun directionalShowcase7x7(): PuzzleBoard = PuzzleBoard(
        id = "dir_7x7",
        title = "Directional Showcase 7×7 • All 4 Shapes",
        rows = 7,
        cols = 7,
        clues = listOf(
            Clue(0, 1, 0, ClueShape.VERTICAL, 4, 0),    // r=0..3, c=0 (4x1)
            Clue(1, 0, 2, ClueShape.HORIZONTAL, 6, 1),  // r=0..1, c=1..3 (2x3)
            Clue(2, 0, 5, ClueShape.SQUARE, null, 2),   // r=0..2, c=4..6 (3x3)
            Clue(3, 2, 2, ClueShape.HORIZONTAL, null, 3), // r=2, c=1..3 (1x3)
            Clue(4, 4, 0, ClueShape.SQUARE, 4, 4),      // r=4..5, c=0..1 (2x2)
            Clue(5, 3, 2, ClueShape.VERTICAL, 3, 5),    // r=3..5, c=2 (3x1)
            Clue(6, 4, 3, ClueShape.SQUARE, 4, 6),      // r=3..4, c=3..4 (2x2)
            Clue(7, 4, 6, ClueShape.VERTICAL, 4, 7),    // r=3..6, c=5..6 (4x2? wait area 4 -> 4x1 or 2x2)
            Clue(8, 6, 1, ClueShape.HORIZONTAL, 3, 8),  // r=6, c=0..2 (1x3)
            Clue(9, 5, 3, ClueShape.ANY, null, 9),      // r=5..6, c=3..4 (2x2)
            Clue(10, 4, 5, ClueShape.VERTICAL, 4, 10),  // r=3..6, c=5 (4x1)
        ),
        aiNotes = "Showcases Vertical-only, Horizontal-only, Square-only, and Open-Box undefined clues."
    ).let {
        // Ensure guaranteed-valid curated board by generating from exact partition
        curatedDirectional7x7()
    }

    private fun curatedDirectional7x7(): PuzzleBoard {
        // Partition of 7x7:
        // R0: (0..3, 0..0) 4x1 VERTICAL -> clue (1,0) VER 4
        // R1: (0..1, 1..3) 2x3 HORIZONTAL -> clue (0,2) HOR 6
        // R2: (0..2, 4..6) 3x3 SQUARE -> clue (1,5) SQR null
        // R3: (2..2, 1..3) 1x3 HORIZONTAL -> clue (2,2) HOR null
        // R4: (3..5, 1..1) 3x1 VERTICAL -> clue (4,1) VER 3
        // R5: (4..5, 0..0) 2x1 VERTICAL -> clue (5,0) VER 2
        // R6: (3..4, 2..3) 2x2 SQUARE -> clue (3,2) SQR 4
        // R7: (3..4, 4..5) 2x2 SQUARE -> clue (4,5) SQR 4
        // R8: (3..6, 6..6) 4x1 VERTICAL -> clue (5,6) VER 4
        // R9: (6..6, 0..2) 1x3 HORIZONTAL -> clue (6,1) HOR 3
        // R10: (5..6, 2..3) ... wait cell (5,2) and (5,3): (5..6, 2..5) has (5,2),(5,3),(5,4),(5,5),(6,3),(6,4),(6,5)?
        // Let's make R10 & R11 clean:
        // (5..5, 2..5) 1x4 -> clue (5,3) ANY null
        // (6..6, 3..5) 1x3 -> clue (6,4) HOR 3
        return PuzzleBoard(
            id = "dir_7x7",
            title = "Directional Lab 7×7 • All 4 Shapes",
            rows = 7,
            cols = 7,
            clues = listOf(
                Clue(0, 1, 0, ClueShape.VERTICAL, 4, 0),
                Clue(1, 0, 2, ClueShape.HORIZONTAL, 6, 1),
                Clue(2, 1, 5, ClueShape.SQUARE, null, 2),
                Clue(3, 2, 2, ClueShape.HORIZONTAL, null, 3),
                Clue(4, 4, 1, ClueShape.VERTICAL, 3, 4),
                Clue(5, 5, 0, ClueShape.VERTICAL, 2, 5),
                Clue(6, 3, 2, ClueShape.SQUARE, 4, 6),
                Clue(7, 4, 5, ClueShape.SQUARE, 4, 7),
                Clue(8, 5, 6, ClueShape.VERTICAL, 4, 8),
                Clue(9, 6, 1, ClueShape.HORIZONTAL, 3, 9),
                Clue(10, 5, 3, ClueShape.ANY, null, 10),
                Clue(11, 6, 4, ClueShape.HORIZONTAL, 3, 11),
            ),
            aiNotes = "All 4 constraint shapes: Vertical-only, Horizontal-only, Square-only, and Open-Box undefined."
        )
    }

    fun allPresets(): List<PuzzleBoard> = listOf(
        reference8x8(),
        reference7x7(),
        curatedDirectional7x7(),
    )

    fun generateRandomPuzzle(rows: Int = 7, cols: Int = 7, seed: Long = System.currentTimeMillis()): PuzzleBoard {
        val rng = Random(seed)
        val grid = Array(rows) { BooleanArray(cols) }
        val clues = mutableListOf<Clue>()
        var id = 0

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c]) continue
                var maxW = 0
                while (c + maxW < cols && !grid[r][c + maxW]) maxW++
                maxW = min(maxW, 4)

                val w = rng.nextInt(1, maxW + 1)
                var maxH = 0
                outer@ while (r + maxH < rows && maxH < 4) {
                    for (cc in c until c + w) {
                        if (grid[r + maxH][cc]) break@outer
                    }
                    maxH++
                }
                val h = rng.nextInt(1, maxH + 1)

                for (rr in r until r + h) {
                    for (cc in c until c + w) {
                        grid[rr][cc] = true
                    }
                }

                val clueR = rng.nextInt(r, r + h)
                val clueC = rng.nextInt(c, c + w)
                val naturalShape = when {
                    w == h && w >= 2 -> if (rng.nextFloat() < 0.7f) ClueShape.SQUARE else ClueShape.ANY
                    w > h -> if (rng.nextFloat() < 0.55f) ClueShape.HORIZONTAL else ClueShape.ANY
                    h > w -> if (rng.nextFloat() < 0.55f) ClueShape.VERTICAL else ClueShape.ANY
                    else -> ClueShape.ANY
                }
                val hideNumber = (w * h >= 2) && rng.nextFloat() < 0.25f
                clues += Clue(
                    id = id,
                    row = clueR,
                    col = clueC,
                    shape = naturalShape,
                    number = if (hideNumber) null else w * h,
                    colorIndex = id % 12,
                )
                id++
            }
        }

        return PuzzleBoard(
            id = "gen_${rows}x${cols}_$seed",
            title = "Generated ${rows}×${cols} • ${clues.size} Regions",
            rows = rows,
            cols = cols,
            clues = clues,
            aiNotes = "Procedurally partitioned ${rows}×${cols} puzzle with shape & undefined clues."
        )
    }
}
