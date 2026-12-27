package com.kriagames.gridrun.engine

import kotlin.random.Random

/**
 * Enhanced Smart Director AI Tray Generator:
 * - C1: Sequence Solvability check (verifies all 3 pieces can be placed in some order, incl. line clears).
 * - C2: Score-based difficulty pacing (smoothly adjusts thresholds as player scores higher).
 * - C3: Opening protection (first 3 rounds favor clean, combo-friendly pieces).
 * - C4: Near-miss line detection (prioritizes line-completing pieces when a 7/8 line exists).
 * - Original 5 rules preserved (39-piece catalog, unique IDs, max 1 Large piece).
 */
object SmartTrayGenerator {

    private fun pieceWeight(
        piece: PieceTemplate,
        fillRatio: Float,
        fits: Boolean,
        score: Int,
        roundCount: Int
    ): Float {
        // C2: Gentle difficulty shift — higher scores slightly tighten comfort thresholds
        val pacingShift = (score / 12000f).coerceIn(0f, 0.08f)
        val effFill = (fillRatio + pacingShift).coerceIn(0f, 1f)

        var base = when (piece.tier) {
            PieceTier.TINY -> when {
                effFill >= 0.70f -> 6.0f
                effFill >= 0.55f -> 4.5f
                effFill >= 0.40f -> 2.5f
                else -> 1.1f
            }
            PieceTier.SMALL -> when {
                effFill >= 0.70f -> 4.0f
                effFill >= 0.55f -> 3.5f
                effFill >= 0.40f -> 2.2f
                else -> 1.5f
            }
            PieceTier.MEDIUM -> when {
                effFill >= 0.70f -> 0.3f
                effFill >= 0.55f -> 0.8f
                else -> 1.6f
            }
            PieceTier.LARGE -> when {
                roundCount < 3 -> 0.45f // C3: Opening protection
                effFill >= 0.55f -> 0.0f
                effFill >= 0.40f -> 0.25f
                else -> 1.15f
            }
        }

        // C3: Favor approachable shapes in the first 3 rounds
        if (roundCount < 3 && (piece.tier == PieceTier.TINY || piece.tier == PieceTier.SMALL)) {
            base *= 1.45f
        }

        return base * if (fits) 2.5f else 0.15f
    }

    private fun weightedPick(
        candidates: List<PieceTemplate>,
        rng: Random,
        weightFn: (PieceTemplate) -> Float
    ): PieceTemplate {
        var total = 0f
        val weights = FloatArray(candidates.size)
        for (i in candidates.indices) {
            val w = weightFn(candidates[i]).coerceAtLeast(0f)
            weights[i] = w
            total += w
        }
        if (total <= 0f) return candidates[rng.nextInt(candidates.size)]

        var r = rng.nextFloat() * total
        for (i in candidates.indices) {
            r -= weights[i]
            if (r <= 0f) return candidates[i]
        }
        return candidates.last()
    }

    /**
     * C1: Fast bounded backtracking to check if there is at least one valid placement order
     * for the given pieces (accounting for simultaneous row/column clears).
     */
    fun isSequenceSolvable(board: Bitboard, pieces: List<PieceTemplate>): Boolean {
        if (pieces.isEmpty()) return true
        val used = BooleanArray(pieces.size)
        return canPlaceRemaining(board, pieces, used, pieces.size, intArrayOf(650))
    }

    private fun canPlaceRemaining(
        board: Bitboard,
        pieces: List<PieceTemplate>,
        used: BooleanArray,
        remaining: Int,
        budget: IntArray
    ): Boolean {
        if (remaining == 0) return true
        if (budget[0] <= 0) return true // Fail open if search budget exhausted on very open boards

        for (i in pieces.indices) {
            if (used[i]) continue
            val p = pieces[i]
            if (!p.canFitOnBoard(board)) continue

            val maxR = 8 - p.height
            val maxC = 8 - p.width
            used[i] = true

            // Try line-clearing positions first for faster pruning & smarter solvability
            var placedClearing = false
            for (r in 0..maxR) {
                for (c in 0..maxC) {
                    if (--budget[0] <= 0) {
                        used[i] = false
                        return true
                    }
                    val mask = p.toMask(r, c)
                    if (!board.collidesWith(mask)) {
                        val next = board.withPiece(mask).clearCompletedLines()
                        if (next.totalLines > 0) {
                            placedClearing = true
                            if (canPlaceRemaining(next.board, pieces, used, remaining - 1, budget)) {
                                used[i] = false
                                return true
                            }
                        }
                    }
                }
            }

            // Try up to a handful of non-clearing positions
            var nonClearTries = 0
            val maxNonClear = if (placedClearing) 6 else 12
            for (r in 0..maxR) {
                for (c in 0..maxC) {
                    if (nonClearTries >= maxNonClear) break
                    if (--budget[0] <= 0) {
                        used[i] = false
                        return true
                    }
                    val mask = p.toMask(r, c)
                    if (!board.collidesWith(mask)) {
                        val next = board.withPiece(mask).clearCompletedLines()
                        if (next.totalLines == 0) {
                            nonClearTries++
                            if (canPlaceRemaining(next.board, pieces, used, remaining - 1, budget)) {
                                used[i] = false
                                return true
                            }
                        }
                    }
                }
                if (nonClearTries >= maxNonClear) break
            }

            used[i] = false
        }

        return false
    }

    fun generate(
        board: Bitboard,
        score: Int = 0,
        roundCount: Int = 0,
        rng: Random = Random.Default
    ): Array<PieceTemplate?> {
        // C1: Attempt up to 4 candidate trays to find a sequentially solvable tray
        var bestFallback: List<PieceTemplate>? = null
        val maxAttempts = if (board.occupiedCount >= 18) 5 else 2

        for (attempt in 0 until maxAttempts) {
            val candidate = generateCandidate(board, score, roundCount, rng)
            if (isSequenceSolvable(board, candidate)) {
                val shuffled = candidate.toMutableList().apply { shuffle(rng) }
                return arrayOf(shuffled[0], shuffled[1], shuffled[2])
            }
            if (bestFallback == null) bestFallback = candidate
        }

        val fallback = (bestFallback ?: generateCandidate(board, score, roundCount, rng))
            .toMutableList()
            .apply { shuffle(rng) }
        return arrayOf(fallback[0], fallback[1], fallback[2])
    }

    private fun generateCandidate(
        board: Bitboard,
        score: Int,
        roundCount: Int,
        rng: Random
    ): List<PieceTemplate> {
        val catalog = PieceCatalog.ALL
        val fillRatio = board.fillRatio

        val fitting = catalog.filter { it.canFitOnBoard(board) }
        val selected = ArrayList<PieceTemplate>(3)
        val selectedIds = HashSet<Int>(4)
        var largeCount = 0

        // C4: Near-miss line opportunity (7/8 filled line) OR Rule 3 (fillRatio >= 0.50)
        val hasNearMiss = board.hasNearMissLine()
        val clearChance = when {
            fillRatio >= 0.50f -> 0.65f
            hasNearMiss -> 0.45f
            else -> 0f
        }

        if (clearChance > 0f && rng.nextFloat() < clearChance) {
            val clearing = fitting.filter {
                it.canClearAnyLine(board) && !(it.tier == PieceTier.LARGE && fillRatio >= 0.55f)
            }
            if (clearing.isNotEmpty()) {
                val chosen = weightedPick(clearing, rng) {
                    pieceWeight(it, fillRatio, true, score, roundCount).coerceAtLeast(0.1f)
                }
                selected.add(chosen)
                selectedIds.add(chosen.id)
                if (chosen.tier == PieceTier.LARGE) largeCount++
            }
        }

        // Rule 1: Guarantee at least 2 fitting pieces (or all available if < 2)
        val targetFitting = minOf(2, fitting.size)
        var currentFitting = selected.count { it.canFitOnBoard(board) }

        while (currentFitting < targetFitting) {
            val available = fitting.filter {
                it.id !in selectedIds &&
                    !(it.tier == PieceTier.LARGE && (largeCount >= 1 || fillRatio >= 0.55f))
            }
            if (available.isEmpty()) break

            val chosen = weightedPick(available, rng) {
                pieceWeight(it, fillRatio, true, score, roundCount).coerceAtLeast(0.01f)
            }
            selected.add(chosen)
            selectedIds.add(chosen.id)
            if (chosen.tier == PieceTier.LARGE) largeCount++
            currentFitting++
        }

        // Rules 2, 4, 5: Fill remaining slots up to 3
        while (selected.size < 3) {
            var pool = catalog.filter {
                it.id !in selectedIds &&
                    !(it.tier == PieceTier.LARGE && (largeCount >= 1 || fillRatio >= 0.55f))
            }
            if (pool.isEmpty()) pool = catalog.filter { it.id !in selectedIds }
            if (pool.isEmpty()) pool = catalog

            val chosen = weightedPick(pool, rng) {
                pieceWeight(it, fillRatio, it.canFitOnBoard(board), score, roundCount)
            }
            selected.add(chosen)
            selectedIds.add(chosen.id)
            if (chosen.tier == PieceTier.LARGE) largeCount++
        }

        return selected
    }
}
