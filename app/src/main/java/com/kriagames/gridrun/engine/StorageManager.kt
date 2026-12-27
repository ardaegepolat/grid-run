package com.kriagames.gridrun.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic JSON state persistence + SharedPreferences for audio, haptics, theme, and lifetime stats.
 */
class StorageManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val saveFile = File(context.filesDir, SAVE_FILE_NAME)
    private val tempFile = File(context.filesDir, "$SAVE_FILE_NAME.tmp")

    var musicLevel: Int
        get() = prefs.getInt(KEY_MUSIC_LEVEL, 8).coerceIn(0, 10)
        set(value) = prefs.edit().putInt(KEY_MUSIC_LEVEL, value.coerceIn(0, 10)).apply()

    var sfxLevel: Int
        get() = prefs.getInt(KEY_SFX_LEVEL, 8).coerceIn(0, 10)
        set(value) = prefs.edit().putInt(KEY_SFX_LEVEL, value.coerceIn(0, 10)).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, value).apply()

    var themeId: String
        get() = prefs.getString(KEY_THEME_ID, "modern-dark") ?: "modern-dark"
        set(value) = prefs.edit().putString(KEY_THEME_ID, value).apply()

    fun loadGameState(): GameState {
        val prefHigh = prefs.getInt(KEY_HIGH_SCORE, 0)
        val totalLines = prefs.getInt(KEY_TOTAL_LINES, 0)
        val bestCombo = prefs.getInt(KEY_BEST_COMBO, 0)
        val gamesPlayed = prefs.getInt(KEY_GAMES_PLAYED, 0)

        if (!saveFile.exists()) {
            return GameState.newGame(prefHigh, totalLines, bestCombo, gamesPlayed)
        }

        return try {
            val json = JSONObject(saveFile.readText(Charsets.UTF_8))
            val boardBits = json.optString("board", "0").toULongOrNull() ?: 0UL
            val currentScore = json.optInt("current_score", 0)
            val savedHigh = json.optInt("high_score", 0)
            val highScore = maxOf(savedHigh, prefHigh)
            val comboCount = json.optInt("combo_count", 0)
            val clearedInRound = json.optBoolean("cleared_in_round", false)
            val roundCount = json.optInt("round_count", 0)
            val isGameOver = json.optBoolean("is_game_over", false)

            val colors = IntArray(64)
            val colorArr = json.optJSONArray("grid_colors")
            if (colorArr != null && colorArr.length() == 64) {
                for (i in 0..63) {
                    colors[i] = colorArr.optInt(i, 0)
                }
            } else {
                for (i in 0..63) {
                    if ((boardBits and (1UL shl i)) != 0UL) {
                        colors[i] = 0xFF3B82F6.toInt()
                    }
                }
            }

            val tray = arrayOfNulls<PieceTemplate>(3)
            val trayArr = json.optJSONArray("tray")
            var hasAnySlot = false
            if (trayArr != null && trayArr.length() == 3) {
                for (i in 0..2) {
                    if (!trayArr.isNull(i)) {
                        val id = trayArr.optInt(i, -1)
                        val p = PieceCatalog.findById(id)
                        tray[i] = p
                        if (p != null) hasAnySlot = true
                    }
                }
            }

            if (!hasAnySlot) {
                val fresh = SmartTrayGenerator.generate(Bitboard(boardBits), currentScore, roundCount)
                for (i in 0..2) tray[i] = fresh[i]
            }

            val state = GameState(
                board = Bitboard(boardBits),
                gridColors = colors,
                currentScore = currentScore,
                highScore = highScore,
                comboCount = comboCount,
                clearedInRound = clearedInRound,
                roundCount = roundCount,
                tray = tray,
                isGameOver = isGameOver,
                totalLinesCleared = totalLines,
                bestCombo = bestCombo,
                gamesPlayed = gamesPlayed
            )
            state.evaluateGameOver()
            state
        } catch (_: Exception) {
            GameState.newGame(prefHigh, totalLines, bestCombo, gamesPlayed)
        }
    }

    fun saveGameState(state: GameState) {
        prefs.edit()
            .putInt(KEY_HIGH_SCORE, state.highScore)
            .putInt(KEY_TOTAL_LINES, state.totalLinesCleared)
            .putInt(KEY_BEST_COMBO, state.bestCombo)
            .putInt(KEY_GAMES_PLAYED, state.gamesPlayed)
            .apply()

        try {
            val json = JSONObject().apply {
                put("board", state.board.bits.toString())
                put("current_score", state.currentScore)
                put("high_score", state.highScore)
                put("combo_count", state.comboCount)
                put("cleared_in_round", state.clearedInRound)
                put("round_count", state.roundCount)
                put("is_game_over", state.isGameOver)

                val colorArr = JSONArray()
                for (i in 0..63) colorArr.put(state.gridColors[i])
                put("grid_colors", colorArr)

                val trayArr = JSONArray()
                for (i in 0..2) {
                    val piece = state.tray[i]
                    if (piece != null) trayArr.put(piece.id) else trayArr.put(JSONObject.NULL)
                }
                put("tray", trayArr)
            }

            tempFile.writeText(json.toString(), Charsets.UTF_8)
            if (saveFile.exists()) saveFile.delete()
            tempFile.renameTo(saveFile)
        } catch (_: Exception) {
            // Non-fatal persistence failure
        }
    }

    companion object {
        private const val PREFS_NAME = "gridrun_prefs"
        private const val SAVE_FILE_NAME = "gridrun_save.json"
        private const val KEY_MUSIC_LEVEL = "music_level"
        private const val KEY_SFX_LEVEL = "sfx_level"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_HIGH_SCORE = "high_score"
        private const val KEY_TOTAL_LINES = "total_lines"
        private const val KEY_BEST_COMBO = "best_combo"
        private const val KEY_GAMES_PLAYED = "games_played"
    }
}
