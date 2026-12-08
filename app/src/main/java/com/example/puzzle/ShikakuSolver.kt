package com.example.puzzle

import kotlin.math.min

object SolutionVerifier {

    fun verify(board: PuzzleBoard, regions: List<SolvedRegion>): VerificationReport {
        val checks = mutableListOf<VerificationCheck>()

        // 1. Region count matches clue count
        val countMatch = regions.size == board.clues.size
        checks += VerificationCheck(
            label = "1-to-1 Clue Mapping",
            passed = countMatch,
            detail = if (countMatch) {
                "All ${board.clues.size} clues assigned to a unique region."
            } else {
                "Expected ${board.clues.size} regions, found ${regions.size}."
            }
        )

        // 2. Full grid coverage with zero overlaps and zero gaps
        val coverageCounts = Array(board.rows) { IntArray(board.cols) }
        var outOfBounds = false
        for (region in regions) {
            if (region.topRow < 0 || region.leftCol < 0 ||
                region.bottomRow >= board.rows || region.rightCol >= board.cols ||
                region.topRow > region.bottomRow || region.leftCol > region.rightCol
            ) {
                outOfBounds = true
                continue
            }
            for (r in region.topRow..region.bottomRow) {
                for (c in region.leftCol..region.rightCol) {
                    coverageCounts[r][c]++
                }
            }
        }

        var gaps = 0
        var overlaps = 0
        for (r in 0 until board.rows) {
            for (c in 0 until board.cols) {
                when (coverageCounts[r][c]) {
                    0 -> gaps++
                    1 -> Unit
                    else -> overlaps++
                }
            }
        }
        val coverageOk = !outOfBounds && gaps == 0 && overlaps == 0
        checks += VerificationCheck(
            label = "Complete Grid Coverage",
            passed = coverageOk,
            detail = if (coverageOk) {
                "100% of ${board.rows * board.cols} cells covered exactly once."
            } else {
                "OutOfBounds=$outOfBounds, gaps=$gaps, overlaps=$overlaps."
            }
        )

        // 3. Each region contains its own clue and no other clues
        var containmentFailures = 0
        for (region in regions) {
            val inside = board.clues.count { clue -> region.contains(clue.row, clue.col) }
            if (!region.contains(region.clue.row, region.clue.col) || inside != 1) {
                containmentFailures++
            }
        }
        checks += VerificationCheck(
            label = "Single-Clue Enclosure",
            passed = containmentFailures == 0,
            detail = if (containmentFailures == 0) {
                "Every rectangle encloses exactly its own clue."
            } else {
                "$containmentFailures region(s) failed clue enclosure."
            }
        )

        // 4. Numbered area constraints
        val areaMismatches = regions.filter { r ->
            r.clue.number != null && r.area != r.clue.number
        }
        checks += VerificationCheck(
            label = "Area Constraints",
            passed = areaMismatches.isEmpty(),
            detail = if (areaMismatches.isEmpty()) {
                val numbered = regions.count { it.clue.number != null }
                val undefined = regions.size - numbered
                "$numbered numbered areas verified; $undefined undefined region(s) freely sized."
            } else {
                "${areaMismatches.size} region(s) do not match their clue number."
            }
        )

        // 5. Shape constraints (SQUARE, HORIZONTAL, VERTICAL, ANY)
        val shapeMismatches = regions.filter { r ->
            !r.clue.shape.matches(r.width, r.height)
        }
        checks += VerificationCheck(
            label = "Shape Rules (SQR / HOR / VER / ANY)",
            passed = shapeMismatches.isEmpty(),
            detail = if (shapeMismatches.isEmpty()) {
                "All square, horizontal, vertical, and open-box shape rules satisfied."
            } else {
                shapeMismatches.joinToString("; ") { r ->
                    "${r.clue.shape.shortTag} at (${r.clue.row},${r.clue.col}) got ${r.height}x${r.width}"
                }
            }
        )

        val allPassed = checks.all { it.passed }
        val summary = if (allPassed) {
            "Verified ${regions.size} regions across ${board.rows}×${board.cols} grid (5/5 checks passed)."
        } else {
            val failedCount = checks.count { !it.passed }
            "Verification failed ($failedCount check(s) failed)."
        }

        return VerificationReport(
            passed = allPassed,
            checks = checks,
            summary = summary,
        )
    }
}

object ShikakuSolver {

    private const val MAX_SEARCH_STEPS = 450_000
    private const val MAX_SOLVE_TIME_MS = 3_500L

    private class CandidateRect(
        val clueIndex: Int,
        val r1: Int,
        val c1: Int,
        val r2: Int,
        val c2: Int,
        val area: Int,
        val words: LongArray,
    )

    fun solve(board: PuzzleBoard): SolveResult {
        val startNs = System.nanoTime()

        if (board.rows !in 2..16 || board.cols !in 2..16) {
            return SolveResult.Unsolvable("Unsupported grid size ${board.rows}x${board.cols}.", 0L, 0)
        }
        if (board.clues.isEmpty()) {
            return SolveResult.Unsolvable("No clues found on the board.", 0L, 0)
        }

        // Check duplicate clue positions and bounds
        val seenPositions = HashSet<Int>(board.clues.size * 2)
        for (clue in board.clues) {
            if (clue.row !in 0 until board.rows || clue.col !in 0 until board.cols) {
                return SolveResult.Unsolvable(
                    "Clue at (${clue.row}, ${clue.col}) is outside ${board.rows}x${board.cols} grid.",
                    0L,
                    0
                )
            }
            val key = clue.row * board.cols + clue.col
            if (!seenPositions.add(key)) {
                return SolveResult.Unsolvable(
                    "Duplicate clue detected at (${clue.row}, ${clue.col}).",
                    0L,
                    0
                )
            }
            if (clue.number != null && clue.number <= 0) {
                return SolveResult.Unsolvable(
                    "Invalid clue number ${clue.number} at (${clue.row}, ${clue.col}).",
                    0L,
                    0
                )
            }
        }

        val totalCells = board.rows * board.cols
        val hasUndefined = board.clues.any { it.number == null }
        val numberedSum = board.clues.sumOf { it.number ?: 0 }
        val undefinedCount = board.clues.count { it.number == null }

        if (!hasUndefined && numberedSum != totalCells) {
            return SolveResult.Unsolvable(
                "Sum of clue numbers ($numberedSum) does not match grid area ($totalCells).",
                elapsedMs(startNs),
                0
            )
        }
        if (hasUndefined && numberedSum + undefinedCount > totalCells) {
            return SolveResult.Unsolvable(
                "Numbered clues ($numberedSum) + undefined clues ($undefinedCount) exceed grid area ($totalCells).",
                elapsedMs(startNs),
                0
            )
        }

        // Build 2D prefix sums of clue locations for O(1) containment check
        val prefix = Array(board.rows + 1) { IntArray(board.cols + 1) }
        for (clue in board.clues) {
            prefix[clue.row + 1][clue.col + 1] = 1
        }
        for (r in 1..board.rows) {
            for (c in 1..board.cols) {
                prefix[r][c] += prefix[r - 1][c] + prefix[r][c - 1] - prefix[r - 1][c - 1]
            }
        }

        fun countCluesInRect(r1: Int, c1: Int, r2: Int, c2: Int): Int {
            return prefix[r2 + 1][c2 + 1] - prefix[r1][c2 + 1] - prefix[r2 + 1][c1] + prefix[r1][c1]
        }

        val wordCount = (totalCells + 63) / 64
        val cluesCount = board.clues.size
        val clueCandidates = Array(cluesCount) { mutableListOf<CandidateRect>() }
        val cellCandidates = Array(totalCells) { mutableListOf<CandidateRect>() }

        for (i in 0 until cluesCount) {
            val clue = board.clues[i]
            val targetArea = clue.number
            val minArea = targetArea ?: 1
            val maxArea = targetArea ?: (totalCells - numberedSum - (undefinedCount - 1)).coerceAtLeast(1)

            for (r1 in 0..clue.row) {
                for (r2 in clue.row until board.rows) {
                    val h = r2 - r1 + 1
                    if (targetArea != null && targetArea % h != 0) continue
                    for (c1 in 0..clue.col) {
                        for (c2 in clue.col until board.cols) {
                            val w = c2 - c1 + 1
                            val area = w * h
                            if (area < minArea || area > maxArea) continue
                            if (targetArea != null && area != targetArea) continue
                            if (!clue.shape.matches(w, h)) continue
                            if (countCluesInRect(r1, c1, r2, c2) != 1) continue

                            val mask = LongArray(wordCount)
                            for (rr in r1..r2) {
                                val rowOffset = rr * board.cols
                                for (cc in c1..c2) {
                                    val cellIdx = rowOffset + cc
                                    mask[cellIdx ushr 6] = mask[cellIdx ushr 6] or (1L shl (cellIdx and 63))
                                }
                            }
                            val cand = CandidateRect(i, r1, c1, r2, c2, area, mask)
                            clueCandidates[i].add(cand)
                            for (rr in r1..r2) {
                                val rowOffset = rr * board.cols
                                for (cc in c1..c2) {
                                    cellCandidates[rowOffset + cc].add(cand)
                                }
                            }
                        }
                    }
                }
            }

            if (clueCandidates[i].isEmpty()) {
                return SolveResult.Unsolvable(
                    "Clue ${clue.number?.toString() ?: "?"} (${clue.shape.shortTag}) at (${clue.row}, ${clue.col}) has no valid rectangle.",
                    elapsedMs(startNs),
                    0
                )
            }

            // Sort candidates: prefer larger areas first for undefined clues (reduces search branching),
            // and keep deterministic ordering.
            clueCandidates[i].sortByDescending { it.area }
        }

        // Check if any cell has 0 initial candidates
        for (cellIdx in 0 until totalCells) {
            if (cellCandidates[cellIdx].isEmpty()) {
                val r = cellIdx / board.cols
                val c = cellIdx % board.cols
                return SolveResult.Unsolvable(
                    "Cell ($r, $c) cannot be covered by any clue under current shape/number rules.",
                    elapsedMs(startNs),
                    0
                )
            }
        }

        val placedClues = BooleanArray(cluesCount)
        val solutionCands = arrayOfNulls<CandidateRect>(cluesCount)
        val occupied = LongArray(wordCount)
        var steps = 0
        var abortedByLimit = false
        val deadlineNs = startNs + MAX_SOLVE_TIME_MS * 1_000_000L

        fun overlapsOccupied(cand: CandidateRect): Boolean {
            for (w in 0 until wordCount) {
                if ((occupied[w] and cand.words[w]) != 0L) return true
            }
            return false
        }

        fun setOccupied(cand: CandidateRect, add: Boolean) {
            if (add) {
                for (w in 0 until wordCount) occupied[w] = occupied[w] or cand.words[w]
            } else {
                for (w in 0 until wordCount) occupied[w] = occupied[w] and cand.words[w].inv()
            }
        }

        fun isCellOccupied(cellIdx: Int): Boolean =
            ((occupied[cellIdx ushr 6] ushr (cellIdx and 63)) and 1L) != 0L

        fun backtrack(placedCount: Int, coveredCount: Int): Boolean {
            if (coveredCount == totalCells) {
                return placedCount == cluesCount
            }
            if (placedCount == cluesCount) {
                return false
            }
            steps++
            if (steps >= MAX_SEARCH_STEPS || (steps and 1023) == 0 && System.nanoTime() > deadlineNs) {
                abortedByLimit = true
                return false
            }

            var bestCount = Int.MAX_VALUE
            var bestIsCell = true
            var bestIndex = -1

            // 1. Check all unplaced clues (MRV)
            for (ci in 0 until cluesCount) {
                if (placedClues[ci]) continue
                var valid = 0
                val list = clueCandidates[ci]
                for (k in 0 until list.size) {
                    if (!overlapsOccupied(list[k])) {
                        valid++
                        if (valid >= bestCount) break
                    }
                }
                if (valid == 0) return false
                if (valid < bestCount) {
                    bestCount = valid
                    bestIsCell = false
                    bestIndex = ci
                    if (bestCount == 1) break
                }
            }

            // 2. Check all uncovered cells (Cell-Coverage MRV) if not already forced to 1
            if (bestCount > 1) {
                for (cellIdx in 0 until totalCells) {
                    if (isCellOccupied(cellIdx)) continue
                    var valid = 0
                    val list = cellCandidates[cellIdx]
                    for (k in 0 until list.size) {
                        val cand = list[k]
                        if (!placedClues[cand.clueIndex] && !overlapsOccupied(cand)) {
                            valid++
                            if (valid >= bestCount) break
                        }
                    }
                    if (valid == 0) return false
                    if (valid < bestCount) {
                        bestCount = valid
                        bestIsCell = true
                        bestIndex = cellIdx
                        if (bestCount == 1) break
                    }
                }
            }

            if (bestIndex == -1) return false

            val options = if (bestIsCell) {
                cellCandidates[bestIndex].filter { !placedClues[it.clueIndex] && !overlapsOccupied(it) }
                    .sortedByDescending { it.area }
            } else {
                clueCandidates[bestIndex].filter { !overlapsOccupied(it) }
            }

            for (cand in options) {
                placedClues[cand.clueIndex] = true
                solutionCands[cand.clueIndex] = cand
                setOccupied(cand, true)

                if (backtrack(placedCount + 1, coveredCount + cand.area)) {
                    return true
                }

                setOccupied(cand, false)
                solutionCands[cand.clueIndex] = null
                placedClues[cand.clueIndex] = false
                if (abortedByLimit) return false
            }
            return false
        }

        val solved = backtrack(0, 0)
        val elapsed = elapsedMs(startNs)

        if (!solved) {
            val reason = if (abortedByLimit) {
                "Solver reached search limit; board clues or shapes may be misread."
            } else {
                "No valid tiling satisfies all number and shape constraints."
            }
            return SolveResult.Unsolvable(reason, elapsed, steps)
        }

        val regions = solutionCands.mapIndexed { idx, cand ->
            val c = cand!!
            SolvedRegion(
                clue = board.clues[idx],
                topRow = c.r1,
                leftCol = c.c1,
                bottomRow = c.r2,
                rightCol = c.c2,
            )
        }
        val report = SolutionVerifier.verify(board, regions)
        if (!report.passed) {
            return SolveResult.Unsolvable(report.summary, elapsed, steps)
        }

        return SolveResult.Solved(
            regions = regions,
            verification = report,
            elapsedMs = elapsed,
            searchSteps = steps,
        )
    }

    private fun elapsedMs(startNs: Long): Long =
        ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
}
