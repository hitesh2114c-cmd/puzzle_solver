package com.example.puzzle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShikakuSolverTest {

    @Test
    fun solvesReference8x8MatchingUserScreenshots() {
        val board = SamplePuzzles.reference8x8()
        val result = ShikakuSolver.solve(board)
        assertTrue("Expected Reference 8x8 to solve, got $result", result is SolveResult.Solved)

        val solved = result as SolveResult.Solved
        assertTrue(solved.verification.passed)
        assertEquals(board.clues.size, solved.regions.size)

        // Verify unnumbered SQUARE clues are strictly squares
        val squareRegions = solved.regions.filter { it.clue.shape == ClueShape.SQUARE }
        assertEquals(4, squareRegions.size)
        squareRegions.forEach { region ->
            assertEquals(
                "Square clue at (${region.clue.row},${region.clue.col}) must have equal width and height",
                region.width,
                region.height
            )
        }
    }

    @Test
    fun solvesReference7x7MatchingUserScreenshots() {
        val board = SamplePuzzles.reference7x7()
        val result = ShikakuSolver.solve(board)
        assertTrue("Expected Reference 7x7 to solve, got $result", result is SolveResult.Solved)

        val solved = result as SolveResult.Solved
        assertTrue(solved.verification.passed)
        assertEquals(board.clues.size, solved.regions.size)

        // Clue (3,6) HORIZONTAL 3 must be horizontal (width > height)
        val horRegion = solved.regions.first { it.clue.row == 3 && it.clue.col == 6 }
        assertTrue(horRegion.width > horRegion.height)
        assertEquals(3, horRegion.area)

        // Clue (3,0) SQUARE 4 must be 2x2
        val sqrRegion = solved.regions.first { it.clue.row == 3 && it.clue.col == 0 }
        assertEquals(2, sqrRegion.width)
        assertEquals(2, sqrRegion.height)
    }

    @Test
    fun solvesDirectionalShowcase7x7WithAllFourShapes() {
        val board = SamplePuzzles.directionalShowcase7x7()
        val result = ShikakuSolver.solve(board)
        assertTrue("Expected Directional 7x7 to solve, got $result", result is SolveResult.Solved)
        val solved = result as SolveResult.Solved
        assertTrue(solved.verification.passed)
    }

    @Test
    fun rejectsImpossibleShapeConstraint() {
        // 2x3 board with a SQUARE 6 clue (impossible since 6 is not a square number)
        val board = PuzzleBoard(
            rows = 2,
            cols = 3,
            clues = listOf(Clue(0, 0, 0, ClueShape.SQUARE, 6))
        )
        val result = ShikakuSolver.solve(board)
        assertTrue(result is SolveResult.Unsolvable)
    }

    @Test
    fun solvesGeneratedPuzzlesConsistently() {
        for (seed in 1L..15L) {
            val board = SamplePuzzles.generateRandomPuzzle(rows = 7, cols = 7, seed = seed)
            val result = ShikakuSolver.solve(board)
            assertTrue("Generated puzzle seed=$seed failed: $result", result is SolveResult.Solved)
            assertTrue((result as SolveResult.Solved).verification.passed)
        }
    }
}
