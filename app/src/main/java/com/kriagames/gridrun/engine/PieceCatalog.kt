@file:OptIn(ExperimentalUnsignedTypes::class)

package com.kriagames.gridrun.engine

enum class PieceTier {
    TINY,   // 1-2 cells
    SMALL,  // 3 cells
    MEDIUM, // 4 cells
    LARGE   // 5-9 cells
}

/**
 * Immutable polyomino template with precomputed base bitmask and coordinates.
 */
class PieceTemplate(
    val id: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val cellRows: IntArray,
    val cellCols: IntArray,
    val colorInt: Int
) {
    val cellCount: Int = cellRows.size

    val tier: PieceTier = when (cellCount) {
        in 1..2 -> PieceTier.TINY
        3 -> PieceTier.SMALL
        4 -> PieceTier.MEDIUM
        else -> PieceTier.LARGE
    }

    /**
     * Bitmask positioned at origin (0, 0). Shifting by (row * 8 + col) yields the mask at (row, col)
     * as long as row + height <= 8 && col + width <= 8.
     */
    val baseMask: ULong = run {
        var mask = 0UL
        for (i in 0 until cellCount) {
            mask = mask or (1UL shl (cellRows[i] * 8 + cellCols[i]))
        }
        mask
    }

    fun toMask(originRow: Int, originCol: Int): ULong {
        if (originRow < 0 || originCol < 0 || originRow + height > 8 || originCol + width > 8) {
            return 0UL
        }
        return baseMask shl (originRow * 8 + originCol)
    }

    fun canFitAt(board: Bitboard, originRow: Int, originCol: Int): Boolean {
        if (originRow < 0 || originCol < 0 || originRow + height > 8 || originCol + width > 8) {
            return false
        }
        val mask = baseMask shl (originRow * 8 + originCol)
        return !board.collidesWith(mask)
    }

    fun canFitOnBoard(board: Bitboard): Boolean {
        val maxR = 8 - height
        val maxC = 8 - width
        for (r in 0..maxR) {
            val rowShift = r * 8
            for (c in 0..maxC) {
                if (!board.collidesWith(baseMask shl (rowShift + c))) {
                    return true
                }
            }
        }
        return false
    }

    fun canClearAnyLine(board: Bitboard): Boolean {
        val maxR = 8 - height
        val maxC = 8 - width
        for (r in 0..maxR) {
            val rowShift = r * 8
            for (c in 0..maxC) {
                val mask = baseMask shl (rowShift + c)
                if (!board.collidesWith(mask)) {
                    val placed = board.bits or mask
                    for (row in 0..7) {
                        val rm = Bitboard.ROW_MASKS[row]
                        if ((placed and rm) == rm) return true
                    }
                    for (col in 0..7) {
                        val cm = Bitboard.COL_MASKS[col]
                        if ((placed and cm) == cm) return true
                    }
                }
            }
        }
        return false
    }
}

/**
 * Complete catalog of all 39 Grid Run polyomino shapes (exact match to original catalog IDs 0..17, 19..39).
 */
object PieceCatalog {

    private fun p(id: Int, name: String, width: Int, height: Int, colorHex: Long, vararg rc: Int): PieceTemplate {
        val count = rc.size / 2
        val rows = IntArray(count) { rc[it * 2] }
        val cols = IntArray(count) { rc[it * 2 + 1] }
        return PieceTemplate(id, name, width, height, rows, cols, colorHex.toInt())
    }

    val ALL: List<PieceTemplate> = listOf(
        // 1x1 Dot
        p(0, "Dot", 1, 1, 0xFF3B82F6, 0, 0),

        // 2-blocks (Dominos)
        p(1, "DominoH", 2, 1, 0xFFF59E0B, 0, 0, 0, 1),
        p(2, "DominoV", 1, 2, 0xFFF59E0B, 0, 0, 1, 0),

        // 3-blocks (Lines & 2x2 Corners)
        p(3, "Tromino3H", 3, 1, 0xFF06B6D4, 0, 0, 0, 1, 0, 2),
        p(4, "Tromino3V", 1, 3, 0xFF06B6D4, 0, 0, 1, 0, 2, 0),
        p(5, "CornerUL", 2, 2, 0xFF8B5CF6, 0, 0, 0, 1, 1, 0),
        p(6, "CornerUR", 2, 2, 0xFF8B5CF6, 0, 0, 0, 1, 1, 1),
        p(7, "CornerDL", 2, 2, 0xFF8B5CF6, 0, 0, 1, 0, 1, 1),
        p(8, "CornerDR", 2, 2, 0xFF8B5CF6, 0, 1, 1, 0, 1, 1),

        // 4-blocks: Square 2x2
        p(9, "Square2x2", 2, 2, 0xFF10B981, 0, 0, 0, 1, 1, 0, 1, 1),

        // 4-blocks: Lines
        p(10, "Line4H", 4, 1, 0xFF3B82F6, 0, 0, 0, 1, 0, 2, 0, 3),
        p(11, "Line4V", 1, 4, 0xFF3B82F6, 0, 0, 1, 0, 2, 0, 3, 0),

        // 4-blocks: T-Shapes (4 rotations)
        p(12, "T_Up", 3, 2, 0xFFA855F7, 0, 1, 1, 0, 1, 1, 1, 2),
        p(19, "T_Down", 3, 2, 0xFFA855F7, 0, 0, 0, 1, 0, 2, 1, 1),
        p(20, "T_Left", 2, 3, 0xFFA855F7, 0, 1, 1, 0, 1, 1, 2, 1),
        p(21, "T_Right", 2, 3, 0xFFA855F7, 0, 0, 1, 0, 2, 0, 1, 1),

        // 4-blocks: L-Shapes (4 rotations)
        p(13, "L_Shape_V1", 2, 3, 0xFF6366F1, 0, 0, 1, 0, 2, 0, 2, 1),
        p(22, "L_Shape_V2", 2, 3, 0xFF6366F1, 0, 0, 0, 1, 1, 1, 2, 1),
        p(23, "L_Shape_H1", 3, 2, 0xFF6366F1, 0, 0, 0, 1, 0, 2, 1, 0),
        p(24, "L_Shape_H2", 3, 2, 0xFF6366F1, 0, 2, 1, 0, 1, 1, 1, 2),

        // 4-blocks: J-Shapes (4 rotations)
        p(14, "J_Shape_V1", 2, 3, 0xFF3B82F6, 0, 1, 1, 1, 2, 0, 2, 1),
        p(25, "J_Shape_V2", 2, 3, 0xFF3B82F6, 0, 0, 0, 1, 1, 0, 2, 0),
        p(26, "J_Shape_H1", 3, 2, 0xFF3B82F6, 0, 0, 0, 1, 0, 2, 1, 2),
        p(27, "J_Shape_H2", 3, 2, 0xFF3B82F6, 0, 0, 1, 0, 1, 1, 1, 2),

        // 4-blocks: Z & S Shapes
        p(28, "Z_Shape_H", 3, 2, 0xFFEF4444, 0, 0, 0, 1, 1, 1, 1, 2),
        p(29, "Z_Shape_V", 2, 3, 0xFFEF4444, 0, 1, 1, 0, 1, 1, 2, 0),
        p(30, "S_Shape_H", 3, 2, 0xFF10B981, 0, 1, 0, 2, 1, 0, 1, 1),
        p(31, "S_Shape_V", 2, 3, 0xFF10B981, 0, 0, 1, 0, 1, 1, 2, 1),

        // 5-blocks: Lines
        p(15, "Line5H", 5, 1, 0xFF06B6D4, 0, 0, 0, 1, 0, 2, 0, 3, 0, 4),
        p(16, "Line5V", 1, 5, 0xFF06B6D4, 0, 0, 1, 0, 2, 0, 3, 0, 4, 0),

        // Big Block: Square 3x3
        p(
            17, "Square3x3", 3, 3, 0xFFF97316,
            0, 0, 0, 1, 0, 2,
            1, 0, 1, 1, 1, 2,
            2, 0, 2, 1, 2, 2
        ),

        // 5-blocks: Big 3x3 L Corners
        p(32, "BigL_UL", 3, 3, 0xFFF59E0B, 0, 0, 0, 1, 0, 2, 1, 0, 2, 0),
        p(33, "BigL_UR", 3, 3, 0xFFF59E0B, 0, 0, 0, 1, 0, 2, 1, 2, 2, 2),
        p(34, "BigL_DL", 3, 3, 0xFFF59E0B, 0, 0, 1, 0, 2, 0, 2, 1, 2, 2),
        p(35, "BigL_DR", 3, 3, 0xFFF59E0B, 0, 2, 1, 2, 2, 0, 2, 1, 2, 2),

        // 2-blocks: Diagonal 2-Dots in 2x2 area
        p(36, "Diag2_Slash", 2, 2, 0xFFF59E0B, 0, 1, 1, 0),
        p(37, "Diag2_Backslash", 2, 2, 0xFFF59E0B, 0, 0, 1, 1),

        // 6-blocks: Rectangles (3x2 horizontal & 2x3 vertical)
        p(
            38, "Rect3x2H", 3, 2, 0xFFEC4899,
            0, 0, 0, 1, 0, 2,
            1, 0, 1, 1, 1, 2
        ),
        p(
            39, "Rect2x3V", 2, 3, 0xFFEC4899,
            0, 0, 0, 1,
            1, 0, 1, 1,
            2, 0, 2, 1
        )
    )

    private val BY_ID: Map<Int, PieceTemplate> = ALL.associateBy { it.id }

    fun findById(id: Int): PieceTemplate? = BY_ID[id]
}
