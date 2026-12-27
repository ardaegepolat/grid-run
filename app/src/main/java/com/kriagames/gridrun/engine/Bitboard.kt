@file:OptIn(ExperimentalUnsignedTypes::class)

package com.kriagames.gridrun.engine

/**
 * Zero-allocation 64-bit Bitboard representation of an 8x8 spatial grid.
 * Cell (row, col) maps to bit index (row * 8 + col).
 */
@JvmInline
value class Bitboard(val bits: ULong = 0UL) {

    val isEmpty: Boolean
        get() = bits == 0UL

    val occupiedCount: Int
        get() = bits.countOneBits()

    val fillRatio: Float
        get() = occupiedCount / 64f

    fun isOccupied(row: Int, col: Int): Boolean {
        if (row !in 0..7 || col !in 0..7) return false
        return (bits and (1UL shl (row * 8 + col))) != 0UL
    }

    fun collidesWith(pieceMask: ULong): Boolean = (bits and pieceMask) != 0UL

    fun withPiece(pieceMask: ULong): Bitboard = Bitboard(bits or pieceMask)

    /**
     * Checks if there is at least one row or column with exactly 7 occupied cells (near-miss).
     */
    fun hasNearMissLine(): Boolean {
        for (r in 0..7) {
            if ((bits and ROW_MASKS[r]).countOneBits() == 7) return true
        }
        for (c in 0..7) {
            if ((bits and COL_MASKS[c]).countOneBits() == 7) return true
        }
        return false
    }

    /**
     * Evaluates and clears all completed rows and columns simultaneously in O(1).
     */
    fun clearCompletedLines(): ClearResult {
        var clearMask = 0UL
        var rowCount = 0
        var colCount = 0
        var clearedRowBits = 0
        var clearedColBits = 0

        for (r in 0..7) {
            val mask = ROW_MASKS[r]
            if ((bits and mask) == mask) {
                clearMask = clearMask or mask
                clearedRowBits = clearedRowBits or (1 shl r)
                rowCount++
            }
        }

        for (c in 0..7) {
            val mask = COL_MASKS[c]
            if ((bits and mask) == mask) {
                clearMask = clearMask or mask
                clearedColBits = clearedColBits or (1 shl c)
                colCount++
            }
        }

        return ClearResult(
            board = Bitboard(bits and clearMask.inv()),
            clearedRowsCount = rowCount,
            clearedColsCount = colCount,
            clearedRowBits = clearedRowBits,
            clearedColBits = clearedColBits,
            clearedMask = clearMask
        )
    }

    data class ClearResult(
        val board: Bitboard,
        val clearedRowsCount: Int,
        val clearedColsCount: Int,
        val clearedRowBits: Int,
        val clearedColBits: Int,
        val clearedMask: ULong
    ) {
        val totalLines: Int get() = clearedRowsCount + clearedColsCount
    }

    companion object {
        val EMPTY = Bitboard(0UL)

        val ROW_MASKS = ulongArrayOf(
            0x00000000000000FFUL,
            0x000000000000FF00UL,
            0x0000000000FF0000UL,
            0x00000000FF000000UL,
            0x000000FF00000000UL,
            0x0000FF0000000000UL,
            0x00FF000000000000UL,
            0xFF00000000000000UL
        )

        val COL_MASKS = ulongArrayOf(
            0x0101010101010101UL,
            0x0202020202020202UL,
            0x0404040404040404UL,
            0x0808080808080808UL,
            0x1010101010101010UL,
            0x2020202020202020UL,
            0x4040404040404040UL,
            0x8080808080808080UL
        )
    }
}
