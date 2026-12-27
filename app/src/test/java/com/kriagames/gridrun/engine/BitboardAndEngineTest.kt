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
    fun bitboardCollisionAndLineClear() {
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
    fun smartTrayGeneratesUniquePiecesAndGuaranteesFit() {
        val state = GameState.newGame()
        assertEquals(3, state.tray.count { it != null })
        val ids = state.tray.mapNotNull { it?.id }.toSet()
        assertEquals(3, ids.size)
        assertTrue(state.tray.any { it != null && it.canFitOnBoard(state.board) })
    }

    @Test
    fun placingPieceScoresAndClearsRow() {
        // Fill row 0 except col 7
        val prefill = Bitboard(Bitboard.ROW_MASKS[0] and (1UL shl 7).inv())
        val dot = PieceCatalog.findById(0)!!
        val state = GameState(
            board = prefill,
            tray = arrayOf(dot, dot, dot)
        )
        val outcome = state.placePiece(0, 0, 7)
        assertNotNull(outcome)
        assertEquals(1, outcome!!.linesCleared)
        // 1 cell * 10 + 100 * (1 * 2 / 2) * 1 combo = 110
        assertEquals(110, outcome.scoreDelta)
        assertEquals(1, state.comboCount)
        assertTrue(state.board.isEmpty)
    }
}
