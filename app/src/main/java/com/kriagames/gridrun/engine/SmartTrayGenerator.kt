package com.kriagames.gridrun.engine

import kotlin.random.Random

/**
 * Smart Director AI Tray Generator following the 5 core Grid Run rules:
 * 1. Guaranteed Solvability: At least 2 pieces fit on the current board (if catalog allows).
 * 2. Tiered Fill Protection: Throttles/eliminates Large pieces as the board fills up.
 * 3. Smart Line-Clear Priority: At fillRatio >= 0.50, 60% chance to include a line-clearing piece.
 * 4. Category Balance: Max 1 Large piece per tray; 0 Large pieces when fillRatio >= 0.55.
 * 5. No Duplicates: The 3 slots never share the same piece ID; positions are shuffled.
 */
object SmartTrayGenerator {

    private fun pieceWeight(piece: PieceTemplate, fillRatio: Float, fits: Boolean): Float {
        val base = when (piece.tier) {
            PieceTier.TINY -> when {
                fillRatio >= 0.70f -> 6.0f
                fillRatio >= 0.55f -> 4.5f
                fillRatio >= 0.40f -> 2.5f
                else -> 1.0f
            }
            PieceTier.SMALL -> when {
                fillRatio >= 0.70f -> 4.0f
                fillRatio >= 0.55f -> 3.5f
                fillRatio >= 0.40f -> 2.2f
                else -> 1.4f
            }
            PieceTier.MEDIUM -> when {
                fillRatio >= 0.70f -> 0.3f
                fillRatio >= 0.55f -> 0.8f
                else -> 1.5f
            }
            PieceTier.LARGE -> when {
                fillRatio >= 0.55f -> 0.0f
                fillRatio >= 0.40f -> 0.25f
                else -> 1.2f
            }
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

    fun generate(board: Bitboard, rng: Random = Random.Default): Array<PieceTemplate?> {
        val catalog = PieceCatalog.ALL
        val fillRatio = board.fillRatio

        val fitting = catalog.filter { it.canFitOnBoard(board) }
        val selected = ArrayList<PieceTemplate>(3)
        val selectedIds = HashSet<Int>(4)
        var largeCount = 0

        // Rule 3: Smart Line-Clear Priority when fillRatio >= 0.50
        if (fillRatio >= 0.50f) {
            val clearing = fitting.filter {
                it.canClearAnyLine(board) && !(it.tier == PieceTier.LARGE && fillRatio >= 0.55f)
            }
            if (clearing.isNotEmpty() && rng.nextFloat() < 0.60f) {
                val chosen = weightedPick(clearing, rng) { pieceWeight(it, fillRatio, true).coerceAtLeast(0.1f) }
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

            val chosen = weightedPick(available, rng) { pieceWeight(it, fillRatio, true).coerceAtLeast(0.01f) }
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
                pieceWeight(it, fillRatio, it.canFitOnBoard(board))
            }
            selected.add(chosen)
            selectedIds.add(chosen.id)
            if (chosen.tier == PieceTier.LARGE) largeCount++
        }

        // Shuffle slots so guaranteed fitting pieces aren't predictably first
        selected.shuffle(rng)

        return arrayOf(selected[0], selected[1], selected[2])
    }
}
