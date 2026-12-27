package com.kriagames.gridrun.ui

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.kriagames.gridrun.R
import com.kriagames.gridrun.audio.SoundEngine
import com.kriagames.gridrun.engine.GameState
import com.kriagames.gridrun.engine.PieceTemplate
import com.kriagames.gridrun.engine.StorageManager
import com.kriagames.gridrun.theme.GameTheme
import kotlin.math.abs
import kotlin.math.floor

/**
 * Clean, modular game coordinator uniting:
 * - A4: New high-score bounce/gold pulse
 * - A6: Max 440dp centered layout for tablets/foldables
 * - B1: Haptic feedback
 * - B2/B3/B4/B5/B6: Placement pop, beam sweep, crumble, praise banners, drop shadow
 * - D3: Modular SplashView & MenuOverlayView
 * - D4: Magnetic edge snap tolerance on drag & drop
 */
class MainActivity : AppCompatActivity(), MenuOverlayView.Listener {

    private lateinit var storage: StorageManager
    private lateinit var soundEngine: SoundEngine
    private lateinit var haptics: HapticHelper
    private lateinit var gameState: GameState
    private var currentTheme: GameTheme = GameTheme.MODERN_DARK

    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }

    // Views
    private lateinit var rootContainer: FrameLayout
    private lateinit var gameFrame: LinearLayout
    private lateinit var menuOverlay: MenuOverlayView
    private lateinit var splashView: SplashView
    private lateinit var boardView: GameBoardView
    private lateinit var dragOverlay: DragOverlayView
    private lateinit var traySlots: Array<TraySlotView>
    private lateinit var scoreValueText: TextView
    private lateinit var highScoreValueText: TextView
    private lateinit var comboBadgeText: TextView
    private lateinit var gameOverBanner: TextView
    private lateinit var bestBadgeContainer: LinearLayout
    private lateinit var scoreHeroContainer: LinearLayout
    private lateinit var backBtn: TextView
    private lateinit var restartBtn: TextView

    // Drag State
    private var activeSlotIndex: Int = -1
    private var activePiece: PieceTemplate? = null
    private var dragTargetRow: Int = -1
    private var dragTargetCol: Int = -1
    private var dragIsValid: Boolean = false
    private var isGameOverAnimating: Boolean = false

    private val tmpBoardOrigin = IntArray(2)
    private val tmpOverlayOrigin = IntArray(2)
    private val tmpScoreLoc = IntArray(2)

    private fun dp(value: Int): Int = (value * density).toInt()
    private fun dpf(value: Float): Float = value * density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        storage = StorageManager(this)
        currentTheme = GameTheme.fromId(storage.themeId)
        soundEngine = SoundEngine(storage.musicLevel, storage.sfxLevel)
        haptics = HapticHelper(this, storage.hapticsEnabled)
        gameState = storage.loadGameState()

        buildUi()
        applyTheme(currentTheme)
        updateScoreAndTrayUi()
        menuOverlay.syncState(gameState, storage.musicLevel, storage.sfxLevel, storage.hapticsEnabled)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    splashView.visibility == View.VISIBLE -> finish()
                    menuOverlay.visibility == View.VISIBLE && menuOverlay.isSettingsOpen() -> menuOverlay.closeSettings()
                    menuOverlay.visibility == View.VISIBLE -> finish()
                    else -> openMainMenu()
                }
            }
        })

        if (storage.musicLevel > 0) {
            soundEngine.startMusic()
        }

        splashView.start()
    }

    override fun onResume() {
        super.onResume()
        soundEngine.resume()
    }

    override fun onPause() {
        super.onPause()
        soundEngine.pause()
        storage.saveGameState(gameState)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        splashView.cancel()
        soundEngine.release()
        super.onDestroy()
    }

    private fun buildUi() {
        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
        }

        // A6: Centered 440dp max-width game frame for phones, foldables & tablets
        val maxFrameWidth = minOf(dp(440), resources.displayMetrics.widthPixels)
        gameFrame = buildGameScreen().apply {
            layoutParams = FrameLayout.LayoutParams(
                maxFrameWidth,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER_HORIZONTAL
            )
        }
        rootContainer.addView(gameFrame)

        dragOverlay = DragOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(dragOverlay)

        menuOverlay = MenuOverlayView(this, this)
        rootContainer.addView(menuOverlay)

        splashView = SplashView(this) { openMainMenu(fromSplash = true) }
        rootContainer.addView(splashView)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            gameFrame.setPadding(dp(16), bars.top + dp(10), dp(16), bars.bottom + dp(14))
            menuOverlay.mainView.setPadding(dp(24), bars.top + dp(18), dp(24), bars.bottom + dp(20))
            menuOverlay.settingsView.setPadding(dp(24), bars.top + dp(18), dp(24), bars.bottom + dp(20))
            insets
        }

        setContentView(rootContainer)
    }

    private fun buildGameScreen(): LinearLayout {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }

        // Top nav bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val leftGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        backBtn = makeIconButton("‹", 24f).apply {
            setOnClickListener {
                soundEngine.playSoftPop()
                haptics.tick()
                openMainMenu()
            }
        }
        restartBtn = makeIconButton("↻", 20f).apply {
            setOnClickListener {
                soundEngine.playSoftPop()
                haptics.tick()
                resetGame()
            }
        }

        leftGroup.addView(backBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
        leftGroup.addView(restartBtn, LinearLayout.LayoutParams(dp(44), dp(44)))

        bestBadgeContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(6), dp(18), dp(6))
            minimumWidth = dp(98)
        }
        val bestLabel = TextView(this).apply {
            text = getString(R.string.best)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.16f
            setTextColor(0xFFFBBF24.toInt())
        }
        highScoreValueText = TextView(this).apply {
            text = "0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        bestBadgeContainer.addView(bestLabel)
        bestBadgeContainer.addView(highScoreValueText)

        topBar.addView(leftGroup)
        topBar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topBar.addView(bestBadgeContainer)
        screen.addView(topBar)

        // Hero Score Display
        val heroWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(6)
            }
        }

        scoreHeroContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(6), dp(32), dp(8))
        }
        val scoreLabel = TextView(this).apply {
            text = getString(R.string.score)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.18f
        }
        scoreValueText = TextView(this).apply {
            text = "0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            includeFontPadding = false
        }
        scoreHeroContainer.addView(scoreLabel)
        scoreHeroContainer.addView(scoreValueText)
        scoreHeroContainer.tag = scoreLabel

        comboBadgeText = TextView(this).apply {
            text = "COMBO x1"
            visibility = View.INVISIBLE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(0xFF0B0F19.toInt())
            setPadding(dp(10), dp(3), dp(10), dp(3))
            background = roundBg(0xFFFBBF24.toInt(), 8f)
        }

        heroWrap.addView(scoreHeroContainer)
        heroWrap.addView(comboBadgeText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })
        screen.addView(heroWrap)

        // Board Center Area
        val boardArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            clipChildren = false
        }

        boardView = GameBoardView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }
        boardArea.addView(boardView)

        gameOverBanner = TextView(this).apply {
            text = getString(R.string.no_spaces_left)
            visibility = View.GONE
            alpha = 0f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.06f
            setTextColor(0xFFE2E8F0.toInt())
            setPadding(dp(28), dp(14), dp(28), dp(14))
            background = GradientDrawable().apply {
                setColor(0xEB0B0F19.toInt())
                cornerRadius = dpf(14f)
                setStroke(dp(1), 0x38E2E8F0)
            }
            elevation = dpf(8f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        boardArea.addView(gameOverBanner)
        screen.addView(boardArea)

        // 3-Piece Tray
        val trayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(118)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(6)
            }
            clipChildren = false
        }

        traySlots = Array(3) { idx ->
            TraySlotView(this, idx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(12)
                }
                setOnTouchListener { v, ev -> handleTrayTouch(v as TraySlotView, ev) }
            }
        }
        traySlots.forEach { trayRow.addView(it) }
        screen.addView(trayRow)

        return screen
    }

    // ---- Drag & Drop with D4 Magnetic Snap Tolerance ----

    private fun handleTrayTouch(slot: TraySlotView, event: MotionEvent): Boolean {
        if (isGameOverAnimating || gameState.isGameOver) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = gameState.tray[slot.slotIndex] ?: return false
                soundEngine.playSoftPop()
                haptics.tick()
                activeSlotIndex = slot.slotIndex
                activePiece = p
                slot.isBeingDragged = true
                updateDragPosition(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (activeSlotIndex == slot.slotIndex && activePiece != null) {
                    updateDragPosition(event.rawX, event.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                if (activeSlotIndex == slot.slotIndex) {
                    finishDrag()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (activeSlotIndex == slot.slotIndex) {
                    cancelDrag()
                    return true
                }
            }
        }
        return false
    }

    private fun updateDragPosition(rawX: Float, rawY: Float) {
        val piece = activePiece ?: return
        val cs = boardView.cellSize
        if (cs <= 0f) return

        val liftY = dpf(70f)
        val fingerY = rawY - liftY

        dragOverlay.getLocationOnScreen(tmpOverlayOrigin)
        dragOverlay.updateDrag(
            piece,
            rawX - tmpOverlayOrigin[0],
            fingerY - tmpOverlayOrigin[1],
            cs
        )

        boardView.getGridScreenOrigin(tmpBoardOrigin)
        val halfW = (piece.width * cs) / 2f
        val halfH = (piece.height * cs) / 2f
        val relX = (rawX - halfW) - tmpBoardOrigin[0] + cs / 2f
        val relY = (fingerY - halfH) - tmpBoardOrigin[1] + cs / 2f

        val colFloat = relX / cs
        val rowFloat = relY / cs
        var col = floor(colFloat).toInt()
        var row = floor(rowFloat).toInt()

        // D4: Clamp slightly outside edges and magnetically snap to closest valid neighbor within 0.55 cell
        val maxR = 8 - piece.height
        val maxC = 8 - piece.width
        val nearBoard = rowFloat in -0.55f..(maxR + 1.55f) && colFloat in -0.55f..(maxC + 1.55f)

        if (nearBoard) {
            row = row.coerceIn(0, maxR)
            col = col.coerceIn(0, maxC)

            var valid = gameState.canPlace(piece, row, col)
            if (!valid) {
                // Search immediate 1-cell neighborhood for closest valid snap
                var bestDist = Float.MAX_VALUE
                var bestR = row
                var bestC = col
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        val nr = row + dr
                        val nc = col + dc
                        if (nr in 0..maxR && nc in 0..maxC && gameState.canPlace(piece, nr, nc)) {
                            val d = abs(rowFloat - (nr + 0.5f)) + abs(colFloat - (nc + 0.5f))
                            if (d < 1.15f && d < bestDist) {
                                bestDist = d
                                bestR = nr
                                bestC = nc
                                valid = true
                            }
                        }
                    }
                }
                if (valid) {
                    row = bestR
                    col = bestC
                }
            }

            if (row != dragTargetRow || col != dragTargetCol || valid != dragIsValid) {
                dragTargetRow = row
                dragTargetCol = col
                dragIsValid = valid
                boardView.setGhost(piece, row, col, valid)
            }
        } else {
            dragTargetRow = -1
            dragTargetCol = -1
            dragIsValid = false
            boardView.clearGhost()
        }
    }

    private fun finishDrag() {
        val slotIdx = activeSlotIndex
        val row = dragTargetRow
        val col = dragTargetCol
        val valid = dragIsValid

        cancelDrag()

        if (!valid || slotIdx !in 0..2 || row !in 0..7 || col !in 0..7) return

        val outcome = gameState.placePiece(slotIdx, row, col) ?: return
        storage.saveGameState(gameState)

        // B2: Placement snap-in squish/pop
        boardView.triggerPlacementPop(outcome.placedCells)

        // A4: New high-score bounce animation on BEST badge
        if (outcome.isNewRecord) {
            animateBestBadgePulse()
        }

        if (outcome.linesCleared > 0) {
            soundEngine.playLineClearExplosion(outcome.linesCleared, outcome.comboCount)
            haptics.lineClear(outcome.linesCleared)
            boardView.spawnLineClearFx(outcome.clearedCells, outcome.clearedRows, outcome.clearedCols)
            boardView.triggerShake()

            boardView.getGridScreenOrigin(tmpBoardOrigin)
            dragOverlay.getLocationOnScreen(tmpOverlayOrigin)
            scoreValueText.getLocationOnScreen(tmpScoreLoc)

            val gridOx = (tmpBoardOrigin[0] - tmpOverlayOrigin[0]).toFloat()
            val gridOy = (tmpBoardOrigin[1] - tmpOverlayOrigin[1]).toFloat()
            val targetX = (tmpScoreLoc[0] - tmpOverlayOrigin[0]) + scoreValueText.width / 2f
            val targetY = (tmpScoreLoc[1] - tmpOverlayOrigin[1]) + scoreValueText.height / 2f

            dragOverlay.spawnScoreFlyEffect(
                outcome.clearedCells,
                outcome.linesCleared,
                gridOx,
                gridOy,
                boardView.cellSize,
                targetX,
                targetY,
                outcome.scoreDelta,
                outcome.comboCount
            )

            scoreValueText.text = outcome.previousScore.toString()
            highScoreValueText.text = outcome.highScore.toString()
            updateComboBadge(outcome.comboCount)
            boardView.gameState = gameState
            updateTrayPieces()

            handler.postDelayed({
                soundEngine.playScoreAbsorb()
                animateScorePunchAndCount(outcome.previousScore, outcome.newScore)
            }, 340L)
        } else {
            soundEngine.playSoftPop()
            haptics.place()
            updateScoreAndTrayUi()
        }

        if (outcome.newTraySpawned) {
            traySlots.forEachIndexed { idx, slot ->
                slot.triggerSpawnAnimation(idx * 65L)
            }
        }

        if (outcome.isGameOver) {
            triggerGameOverSequence()
        }
    }

    private fun cancelDrag() {
        if (activeSlotIndex in 0..2) {
            traySlots[activeSlotIndex].isBeingDragged = false
        }
        activeSlotIndex = -1
        activePiece = null
        dragTargetRow = -1
        dragTargetCol = -1
        dragIsValid = false
        dragOverlay.clearDrag()
        boardView.clearGhost()
    }

    private fun animateBestBadgePulse() {
        bestBadgeContainer.animate().cancel()
        bestBadgeContainer.scaleX = 1f
        bestBadgeContainer.scaleY = 1f
        bestBadgeContainer.animate()
            .scaleX(1.18f)
            .scaleY(1.18f)
            .setDuration(150)
            .withEndAction {
                bestBadgeContainer.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
            }.start()
    }

    private fun animateScorePunchAndCount(startVal: Int, endVal: Int) {
        scoreValueText.animate().cancel()
        scoreValueText.scaleX = 1f
        scoreValueText.scaleY = 1f
        scoreValueText.setTextColor(0xFF60A5FA.toInt())
        scoreValueText.animate()
            .scaleX(1.28f)
            .scaleY(1.28f)
            .setDuration(140)
            .withEndAction {
                scoreValueText.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .withEndAction { scoreValueText.setTextColor(Color.WHITE) }
                    .start()
            }.start()

        ValueAnimator.ofInt(startVal, endVal).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                scoreValueText.text = (anim.animatedValue as Int).toString()
            }
            start()
        }
    }

    private fun triggerGameOverSequence() {
        if (isGameOverAnimating) return
        isGameOverAnimating = true

        soundEngine.playGameOverCrumble()
        haptics.gameOver()

        gameOverBanner.visibility = View.VISIBLE
        gameOverBanner.alpha = 0f
        gameOverBanner.scaleX = 0.9f
        gameOverBanner.scaleY = 0.9f
        gameOverBanner.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(380)
            .start()

        // B4: Trigger tumbling physics crumble mid-way through banner display
        handler.postDelayed({
            boardView.triggerGameOverCrumble()
        }, 1250L)

        handler.postDelayed({
            gameOverBanner.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(380)
                .withEndAction { gameOverBanner.visibility = View.GONE }
                .start()
        }, 3150L)

        handler.postDelayed({
            boardView.clearCrumbleState()
            resetGame()
            isGameOverAnimating = false
        }, 3600L)
    }

    private fun resetGame() {
        cancelDrag()
        boardView.clearCrumbleState()
        gameState.resetKeepHighScore()
        storage.saveGameState(gameState)
        updateScoreAndTrayUi()
        menuOverlay.syncState(gameState, storage.musicLevel, storage.sfxLevel, storage.hapticsEnabled)
    }

    private fun updateScoreAndTrayUi() {
        scoreValueText.text = gameState.currentScore.toString()
        highScoreValueText.text = gameState.highScore.toString()
        updateComboBadge(gameState.comboCount)
        boardView.gameState = gameState
        updateTrayPieces()
    }

    private fun updateTrayPieces() {
        for (i in 0..2) {
            traySlots[i].piece = gameState.tray[i]
        }
    }

    private fun updateComboBadge(combo: Int) {
        if (combo > 1) {
            comboBadgeText.text = "COMBO x$combo"
            comboBadgeText.visibility = View.VISIBLE
        } else {
            comboBadgeText.visibility = View.INVISIBLE
        }
    }

    // ---- MenuOverlayView.Listener ----

    override fun onContinueGame() {
        menuOverlay.animate().alpha(0f).setDuration(280).withEndAction {
            menuOverlay.visibility = View.GONE
        }.start()
    }

    override fun onNewGame() {
        resetGame()
        onContinueGame()
    }

    override fun onMusicChanged(level: Int) {
        soundEngine.setMusicVolume(level)
        storage.musicLevel = level
    }

    override fun onSfxChanged(level: Int) {
        soundEngine.setSfxVolume(level)
        storage.sfxLevel = level
    }

    override fun onHapticsToggled(enabled: Boolean) {
        haptics.enabled = enabled
        storage.hapticsEnabled = enabled
    }

    override fun onThemeSelected(theme: GameTheme) {
        storage.themeId = theme.id
        applyTheme(theme)
    }

    override fun onButtonPop() {
        soundEngine.playSoftPop()
        haptics.tick()
    }

    private fun openMainMenu(fromSplash: Boolean = false) {
        menuOverlay.syncState(gameState, storage.musicLevel, storage.sfxLevel, storage.hapticsEnabled)
        menuOverlay.closeSettings()
        menuOverlay.visibility = View.VISIBLE
        menuOverlay.alpha = 1f

        if (fromSplash) {
            splashView.animate().alpha(0f).setDuration(400).withEndAction {
                splashView.visibility = View.GONE
            }.start()
        }
    }

    private fun applyTheme(t: GameTheme) {
        currentTheme = t
        rootContainer.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = resources.displayMetrics.heightPixels * 0.72f
            setGradientCenter(0.5f, 0.28f)
            colors = intArrayOf(t.bgGradientCenter, t.bgGradientMid, t.bgGradientEdge)
        }

        menuOverlay.applyTheme(t)

        backBtn.background = roundBg(t.bgSecondary, 12f, t.borderSubtle, 1f)
        restartBtn.background = roundBg(t.bgSecondary, 12f, t.borderSubtle, 1f)
        restartBtn.setTextColor(t.textMuted)

        bestBadgeContainer.background = roundBg(t.bgCard, 16f, t.borderGold, 1.2f)
        scoreHeroContainer.background = roundBg(t.bgCard, 18f, t.borderMedium, 1f)
        (scoreHeroContainer.tag as? TextView)?.setTextColor(t.textMuted)

        boardView.theme = t
        traySlots.forEach { it.theme = t }
    }

    private fun makeIconButton(symbol: String, sizeSp: Float): TextView = TextView(this).apply {
        text = symbol
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
    }

    private fun roundBg(color: Int, radiusDp: Float, strokeColor: Int = 0, strokeWidthDp: Float = 1f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dpf(radiusDp)
            if (strokeColor != 0) setStroke(dpf(strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
        }
}
