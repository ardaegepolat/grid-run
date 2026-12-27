package com.kriagames.gridrun.theme

/**
 * Refined high-contrast color palettes and gradients for Modern Dark, Neon Cyber, and Classic.
 * Includes swatch colors for theme picker previews (A5).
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
    val playBtnBevel: Int,
    val swatchColors: IntArray
) {
    companion object {
        val MODERN_DARK = GameTheme(
            id = "modern-dark",
            displayName = "Modern Dark",
            bgPrimary = 0xFF070B14.toInt(),
            bgGradientCenter = 0xFF1A2942.toInt(),
            bgGradientMid = 0xFF0E1626.toInt(),
            bgGradientEdge = 0xFF050810.toInt(),
            bgSecondary = 0xFF121A2B.toInt(),
            bgCard = 0xFF172238.toInt(),
            bgSlot = 0xFF131D30.toInt(),
            boardBg = 0xFF0B1220.toInt(),
            cellEmpty = 0xFF131C2E.toInt(),
            cellEmptyBorder = 0xFF22314D.toInt(),
            textMain = 0xFFF8FAFC.toInt(),
            textMuted = 0xFF94A3B8.toInt(),
            textSubtle = 0xFF64748B.toInt(),
            accentGold = 0xFFFBBF24.toInt(),
            borderGold = 0x66F59E0B,
            accentBlue = 0xFF3B82F6.toInt(),
            borderSubtle = 0x1AFFFFFF,
            borderMedium = 0x30FFFFFF,
            titleGradStart = 0xFF38BDF8.toInt(),
            titleGradMid = 0xFF818CF8.toInt(),
            titleGradEnd = 0xFFC084FC.toInt(),
            playBtnTop = 0xFF3B82F6.toInt(),
            playBtnBottom = 0xFF1D4ED8.toInt(),
            playBtnBevel = 0xFF1E3A8A.toInt(),
            swatchColors = intArrayOf(0xFF1A2942.toInt(), 0xFF38BDF8.toInt(), 0xFFFBBF24.toInt())
        )

        val NEON_ARCADE = GameTheme(
            id = "neon-arcade",
            displayName = "Neon Cyber",
            bgPrimary = 0xFF080412.toInt(),
            bgGradientCenter = 0xFF34105A.toInt(),
            bgGradientMid = 0xFF130728.toInt(),
            bgGradientEdge = 0xFF05020C.toInt(),
            bgSecondary = 0xFF190C30.toInt(),
            bgCard = 0xFF231040.toInt(),
            bgSlot = 0xFF1C0C35.toInt(),
            boardBg = 0xFF100622.toInt(),
            cellEmpty = 0xFF1A0B33.toInt(),
            cellEmptyBorder = 0xFF3B1A6B.toInt(),
            textMain = 0xFFFAF5FF.toInt(),
            textMuted = 0xFFD8B4FE.toInt(),
            textSubtle = 0xFFA855F7.toInt(),
            accentGold = 0xFFFB7185.toInt(),
            borderGold = 0x66F43F5E,
            accentBlue = 0xFFE879F9.toInt(),
            borderSubtle = 0x24D8B4FE,
            borderMedium = 0x42D8B4FE,
            titleGradStart = 0xFFFB7185.toInt(),
            titleGradMid = 0xFFE879F9.toInt(),
            titleGradEnd = 0xFF22D3EE.toInt(),
            playBtnTop = 0xFFE879F9.toInt(),
            playBtnBottom = 0xFFA21CAF.toInt(),
            playBtnBevel = 0xFF581C87.toInt(),
            swatchColors = intArrayOf(0xFF34105A.toInt(), 0xFFE879F9.toInt(), 0xFF22D3EE.toInt())
        )

        val CLASSIC_BLUE = GameTheme(
            id = "classic-blue",
            displayName = "Classic",
            bgPrimary = 0xFF09101D.toInt(),
            bgGradientCenter = 0xFF162A4A.toInt(),
            bgGradientMid = 0xFF0D1729.toInt(),
            bgGradientEdge = 0xFF060B14.toInt(),
            bgSecondary = 0xFF111C30.toInt(),
            bgCard = 0xFF16243D.toInt(),
            bgSlot = 0xFF132036.toInt(),
            boardBg = 0xFF0C1526.toInt(),
            cellEmpty = 0xFF132038.toInt(),
            cellEmptyBorder = 0xFF22375E.toInt(),
            textMain = 0xFFF1F5F9.toInt(),
            textMuted = 0xFF93C5FD.toInt(),
            textSubtle = 0xFF60A5FA.toInt(),
            accentGold = 0xFF60A5FA.toInt(),
            borderGold = 0x663B82F6,
            accentBlue = 0xFF3B82F6.toInt(),
            borderSubtle = 0x1AFFFFFF,
            borderMedium = 0x3093C5FD,
            titleGradStart = 0xFF93C5FD.toInt(),
            titleGradMid = 0xFF3B82F6.toInt(),
            titleGradEnd = 0xFF1D4ED8.toInt(),
            playBtnTop = 0xFF60A5FA.toInt(),
            playBtnBottom = 0xFF2563EB.toInt(),
            playBtnBevel = 0xFF1E40AF.toInt(),
            swatchColors = intArrayOf(0xFF162A4A.toInt(), 0xFF60A5FA.toInt(), 0xFF1D4ED8.toInt())
        )

        val ALL = listOf(MODERN_DARK, NEON_ARCADE, CLASSIC_BLUE)

        fun fromId(id: String?): GameTheme = when (id) {
            NEON_ARCADE.id -> NEON_ARCADE
            CLASSIC_BLUE.id -> CLASSIC_BLUE
            else -> MODERN_DARK
        }
    }
}
