@file:OptIn(ExperimentalUnsignedTypes::class)

package com.kriagames.gridrun.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitboardAndEngineTest {

    @Test
    fun catalogHasAll39Pieces() {
        assertEquals(39, PieceCatalog.ALL.size)
        val uniqueIds = PieceCatalog.ALL.map { it.id }.toSet()
        assertEquals(39, uniqueIds.size)
    }

    @Test
    fun bitboardCollisionLineClearAndNearMiss() {
        val nearMiss = Bitboard(Bitboard.ROW_MASKS[2] and (1UL shl (2 * 8 + 4)).inv())
        assertTrue(nearMiss.hasNearMissLine())

        val board = Bitboard(Bitboard.ROW_MASKS[0] or Bitboard.COL_MASKS[0])
        assertTrue(board.isOccupied(0, 0))
        assertTrue(board.isOccupied(0, 7))
        assertTrue(board.isOccupied(7, 0))
        assertFalse(board.isOccupied(3, 3))

        val res = board.clearCompletedLines()
        assertEquals(1, res.clearedRowsCount)
        assertEquals(1, res.clearedColsCount)
        assertEquals(2, res.totalLines)
        assertTrue(res.board.isEmpty)
    }

    @Test
    fun smartTrayGeneratesUniqueAndSolvablePieces() {
        val state = GameState.newGame()
        assertEquals(3, state.tray.count { it != null })
        val list = state.tray.filterNotNull()
        val ids = list.map { it.id }.toSet()
        assertEquals(3, ids.size)
        assertTrue(SmartTrayGenerator.isSequenceSolvable(state.board, list))
    }

    @Test
    fun placingPieceScoresClearsRowAndUpdatesStats() {
        val prefill = Bitboard(Bitboard.ROW_MASKS[0] and (1UL shl 7).inv())
        val dot = PieceCatalog.findById(0)!!
        val state = GameState(
            board = prefill,
            tray = arrayOf(dot, dot, dot)
        )
        val outcome = state.placePiece(0, 0, 7)
        assertNotNull(outcome)
        assertEquals(1, outcome!!.linesCleared)
        assertEquals(listOf(0), outcome.clearedRows)
        assertTrue(outcome.clearedCols.isEmpty())
        assertEquals(110, outcome.scoreDelta)
        assertEquals(1, state.comboCount)
        assertEquals(1, state.totalLinesCleared)
        assertEquals(1, state.bestCombo)
        assertTrue(state.board.isEmpty)
    }
}
