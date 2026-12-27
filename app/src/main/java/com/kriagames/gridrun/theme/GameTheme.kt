package com.kriagames.gridrun.theme

/**
 * Exact color palettes matching the original Modern Dark, Neon Cyber, and Classic themes.
 */
data class GameTheme(
    val id: String,
    val displayName: String,
    val bgPrimary: Int,
    val bgGradientCenter: Int,
    val bgGradientMid: Int,
    val bgGradientEdge: Int,
    val bgSecondary: Int,
    val bgCard: Int,
    val bgSlot: Int,
    val boardBg: Int,
    val cellEmpty: Int,
    val cellEmptyBorder: Int,
    val textMain: Int,
    val textMuted: Int,
    val textSubtle: Int,
    val accentGold: Int,
    val borderGold: Int,
    val accentBlue: Int,
    val borderSubtle: Int,
    val borderMedium: Int,
    val titleGradStart: Int,
    val titleGradMid: Int,
    val titleGradEnd: Int,
    val playBtnTop: Int,
    val playBtnBottom: Int,
    val playBtnBevel: Int
) {
    companion object {
        val MODERN_DARK = GameTheme(
            id = "modern-dark",
            displayName = "Modern Dark",
            bgPrimary = 0xFF0A0E17.toInt(),
            bgGradientCenter = 0xFF162033.toInt(),
            bgGradientMid = 0xFF0C111C.toInt(),
            bgGradientEdge = 0xFF06090F.toInt(),
            bgSecondary = 0xFF121927.toInt(),
            bgCard = 0xFF151F32.toInt(),
            bgSlot = 0xFF131B2A.toInt(),
            boardBg = 0xFF0C121E.toInt(),
            cellEmpty = 0xFF121927.toInt(),
            cellEmptyBorder = 0xFF1D283E.toInt(),
            textMain = 0xFFF8FAFC.toInt(),
            textMuted = 0xFF94A3B8.toInt(),
            textSubtle = 0xFF64748B.toInt(),
            accentGold = 0xFFF59E0B.toInt(),
            borderGold = 0x59F59E0B,
            accentBlue = 0xFF3B82F6.toInt(),
            borderSubtle = 0x14FFFFFF,
            borderMedium = 0x29FFFFFF,
            titleGradStart = 0xFF38BDF8.toInt(),
            titleGradMid = 0xFF818CF8.toInt(),
            titleGradEnd = 0xFFC084FC.toInt(),
            playBtnTop = 0xFF3B82F6.toInt(),
            playBtnBottom = 0xFF1D4ED8.toInt(),
            playBtnBevel = 0xFF1E3A8A.toInt()
        )

        val NEON_ARCADE = GameTheme(
            id = "neon-arcade",
            displayName = "Neon Cyber",
            bgPrimary = 0xFF0A0614.toInt(),
            bgGradientCenter = 0xFF280E46.toInt(),
            bgGradientMid = 0xFF0E061B.toInt(),
            bgGradientEdge = 0xFF06020C.toInt(),
            bgSecondary = 0xFF170C2A.toInt(),
            bgCard = 0xFF200F38.toInt(),
            bgSlot = 0xFF1A0C30.toInt(),
            boardBg = 0xFF10061E.toInt(),
            cellEmpty = 0xFF160A2B.toInt(),
            cellEmptyBorder = 0xFF2D1652.toInt(),
            textMain = 0xFFFAF5FF.toInt(),
            textMuted = 0xFFC084FC.toInt(),
            textSubtle = 0xFF86198F.toInt(),
            accentGold = 0xFFF43F5E.toInt(),
            borderGold = 0x59F43F5E,
            accentBlue = 0xFFD946EF.toInt(),
            borderSubtle = 0x1FD8B4FE,
            borderMedium = 0x38D8B4FE,
            titleGradStart = 0xFFF43F5E.toInt(),
            titleGradMid = 0xFFD946EF.toInt(),
            titleGradEnd = 0xFF06B6D4.toInt(),
            playBtnTop = 0xFFD946EF.toInt(),
            playBtnBottom = 0xFFA21CAF.toInt(),
            playBtnBevel = 0xFF701A75.toInt()
        )

        val CLASSIC_BLUE = GameTheme(
            id = "classic-blue",
            displayName = "Classic",
            bgPrimary = 0xFF0A0E17.toInt(),
            bgGradientCenter = 0xFF0F1626.toInt(),
            bgGradientMid = 0xFF0A0E17.toInt(),
            bgGradientEdge = 0xFF0A0E17.toInt(),
            bgSecondary = 0xFF121927.toInt(),
            bgCard = 0xFF151E2E.toInt(),
            bgSlot = 0xFF151D2E.toInt(),
            boardBg = 0xFF0F1523.toInt(),
            cellEmpty = 0xFF121827.toInt(),
            cellEmptyBorder = 0xFF1A2338.toInt(),
            textMain = 0xFFF1F5F9.toInt(),
            textMuted = 0xFF94A3B8.toInt(),
            textSubtle = 0xFF64748B.toInt(),
            accentGold = 0xFF3B82F6.toInt(),
            borderGold = 0x593B82F6,
            accentBlue = 0xFF3B82F6.toInt(),
            borderSubtle = 0x14FFFFFF,
            borderMedium = 0x26FFFFFF,
            titleGradStart = 0xFF60A5FA.toInt(),
            titleGradMid = 0xFF3B82F6.toInt(),
            titleGradEnd = 0xFF2563EB.toInt(),
            playBtnTop = 0xFF3B82F6.toInt(),
            playBtnBottom = 0xFF2563EB.toInt(),
            playBtnBevel = 0xFF1D4ED8.toInt()
        )

        val ALL = listOf(MODERN_DARK, NEON_ARCADE, CLASSIC_BLUE)

        fun fromId(id: String?): GameTheme = when (id) {
            NEON_ARCADE.id -> NEON_ARCADE
            CLASSIC_BLUE.id -> CLASSIC_BLUE
            else -> MODERN_DARK
        }
    }
}
