@file:OptIn(ExperimentalUnsignedTypes::class)

package com.kriagames.gridrun.engine

/**
 * Core game state, atomic move validation, and player lifetime statistics (C6).
 */
class GameState(
    var board: Bitboard = Bitboard.EMPTY,
    val gridColors: IntArray = IntArray(64),
    var currentScore: Int = 0,
    var highScore: Int = 0,
    var comboCount: Int = 0,
    var clearedInRound: Boolean = false,
    var roundCount: Int = 0,
    var tray: Array<PieceTemplate?> = arrayOfNulls(3),
    var isGameOver: Boolean = false,
    // C6: Lifetime & match statistics
    var totalLinesCleared: Int = 0,
    var bestCombo: Int = 0,
    var gamesPlayed: Int = 0
) {
    data class ClearedCell(val row: Int, val col: Int, val color: Int)

    data class PlacementOutcome(
        val success: Boolean,
        val scoreDelta: Int,
        val linesCleared: Int,
        val clearedRows: List<Int>,
        val clearedCols: List<Int>,
        val clearedCells: List<ClearedCell>,
        val placedCells: List<Pair<Int, Int>>,
        val newTraySpawned: Boolean,
        val isGameOver: Boolean,
        val isNewRecord: Boolean,
        val previousScore: Int,
        val newScore: Int,
        val highScore: Int,
        val comboCount: Int
    )

    val hasActiveProgress: Boolean
        get() = !isGameOver && (currentScore > 0 || !board.isEmpty)

    fun colorAt(row: Int, col: Int): Int = gridColors[row * 8 + col]

    fun canPlace(piece: PieceTemplate, row: Int, col: Int): Boolean =
        piece.canFitAt(board, row, col)

    fun canPieceFitAnywhere(slotIndex: Int): Boolean {
        if (slotIndex !in 0..2) return false
        val p = tray[slotIndex] ?: return false
        return p.canFitOnBoard(board)
    }

    /**
     * Computes which cells would be cleared if [piece] is placed at ([row], [col]).
     * Writes into caller-supplied [outExploding] boolean array (length 64) to avoid allocations.
     */
    fun computePreviewClears(piece: PieceTemplate, row: Int, col: Int, outExploding: BooleanArray): Boolean {
        outExploding.fill(false)
        if (!piece.canFitAt(board, row, col)) return false

        val placed = board.bits or piece.toMask(row, col)
        var any = false

        for (r in 0..7) {
            val rm = Bitboard.ROW_MASKS[r]
            if ((placed and rm) == rm) {
                any = true
                val base = r * 8
                for (c in 0..7) outExploding[base + c] = true
            }
        }

        for (c in 0..7) {
            val cm = Bitboard.COL_MASKS[c]
            if ((placed and cm) == cm) {
                any = true
                for (r in 0..7) outExploding[r * 8 + c] = true
            }
        }

        return any
    }

    fun evaluateGameOver(): Boolean {
        val hasMove = tray.any { it != null && it.canFitOnBoard(board) }
        isGameOver = !hasMove
        return isGameOver
    }

    fun placePiece(slotIndex: Int, row: Int, col: Int): PlacementOutcome? {
        if (isGameOver || slotIndex !in 0..2) return null
        val piece = tray[slotIndex] ?: return null
        if (!piece.canFitAt(board, row, col)) return null

        val previousScore = currentScore
        val previousHigh = highScore
        val pieceMask = piece.toMask(row, col)

        board = board.withPiece(pieceMask)
        tray[slotIndex] = null

        val placedCells = ArrayList<Pair<Int, Int>>(piece.cellCount)
        for (i in 0 until piece.cellCount) {
            val tr = row + piece.cellRows[i]
            val tc = col + piece.cellCols[i]
            gridColors[tr * 8 + tc] = piece.colorInt
            placedCells.add(tr to tc)
        }

        // Base placement score: 10 points per cell
        var scoreDelta = piece.cellCount * 10

        val clearResult = board.clearCompletedLines()
        val totalLines = clearResult.totalLines
        val clearedCells = if (totalLines > 0) ArrayList<ClearedCell>(totalLines * 8) else emptyList()
        val clearedRows = if (totalLines > 0) ArrayList<Int>(clearResult.clearedRowsCount) else emptyList()
        val clearedCols = if (totalLines > 0) ArrayList<Int>(clearResult.clearedColsCount) else emptyList()

        if (totalLines > 0) {
            val rList = clearedRows as ArrayList<Int>
            val cList = clearedCols as ArrayList<Int>
            for (r in 0..7) {
                if ((clearResult.clearedRowBits and (1 shl r)) != 0) rList.add(r)
            }
            for (c in 0..7) {
                if ((clearResult.clearedColBits and (1 shl c)) != 0) cList.add(c)
            }

            val list = clearedCells as ArrayList<ClearedCell>
            for (r in 0..7) {
                for (c in 0..7) {
                    val idx = r * 8 + c
                    if ((clearResult.clearedMask and (1UL shl idx)) != 0UL) {
                        val color = if (gridColors[idx] != 0) gridColors[idx] else 0xFF3B82F6.toInt()
                        list.add(ClearedCell(r, c, color))
                        gridColors[idx] = 0
                    }
                }
            }

            if (!clearedInRound) {
                comboCount++
                clearedInRound = true
            }
            if (comboCount > bestCombo) {
                bestCombo = comboCount
            }
            totalLinesCleared += totalLines

            val multiplier = if (comboCount > 0) comboCount else 1
            scoreDelta += 100 * (totalLines * (totalLines + 1) / 2) * multiplier
            board = clearResult.board
        }

        currentScore += scoreDelta
        val isNewRecord = currentScore > previousHigh && previousHigh > 0
        if (currentScore > highScore) {
            highScore = currentScore
        }

        var newTraySpawned = false
        if (tray.all { it == null }) {
            if (!clearedInRound) {
                comboCount = 0
            }
            clearedInRound = false
            roundCount++
            tray = SmartTrayGenerator.generate(board, currentScore, roundCount)
            newTraySpawned = true
        }

        val gameOver = evaluateGameOver()

        return PlacementOutcome(
            success = true,
            scoreDelta = scoreDelta,
            linesCleared = totalLines,
            clearedRows = clearedRows,
            clearedCols = clearedCols,
            clearedCells = clearedCells,
            placedCells = placedCells,
            newTraySpawned = newTraySpawned,
            isGameOver = gameOver,
            isNewRecord = isNewRecord,
            previousScore = previousScore,
            newScore = currentScore,
            highScore = highScore,
            comboCount = comboCount
        )
    }

    fun resetKeepHighScore() {
        if (currentScore > 0 || !board.isEmpty) {
            gamesPlayed++
        }
        board = Bitboard.EMPTY
        gridColors.fill(0)
        currentScore = 0
        comboCount = 0
        clearedInRound = false
        roundCount = 0
        isGameOver = false
        tray = SmartTrayGenerator.generate(board, 0, 0)
    }

    companion object {
        fun newGame(
            highScore: Int = 0,
            totalLinesCleared: Int = 0,
            bestCombo: Int = 0,
            gamesPlayed: Int = 0
        ): GameState {
            val state = GameState(
                highScore = highScore,
                totalLinesCleared = totalLinesCleared,
                bestCombo = bestCombo,
                gamesPlayed = gamesPlayed
            )
            state.tray = SmartTrayGenerator.generate(state.board, 0, 0)
            return state
        }
    }
}
