package com.kriagames.gridrun.ui

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.kriagames.gridrun.R
import com.kriagames.gridrun.audio.SoundEngine
import com.kriagames.gridrun.engine.ChangelogData
import com.kriagames.gridrun.engine.GameState
import com.kriagames.gridrun.engine.PieceTemplate
import com.kriagames.gridrun.engine.StorageManager
import com.kriagames.gridrun.theme.GameTheme
import kotlin.math.floor

class MainActivity : AppCompatActivity() {

    private lateinit var storage: StorageManager
    private lateinit var soundEngine: SoundEngine
    private lateinit var gameState: GameState
    private var currentTheme: GameTheme = GameTheme.MODERN_DARK

    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }

    // Root & background
    private lateinit var rootContainer: FrameLayout
    private lateinit var gameScreen: LinearLayout
    private lateinit var menuOverlay: FrameLayout
    private lateinit var menuMainView: LinearLayout
    private lateinit var menuSettingsView: LinearLayout
    private lateinit var splashScreen: FrameLayout
    private lateinit var splashPhaseLogo: FrameLayout
    private lateinit var splashLogoImg: ImageView
    private lateinit var splashPhaseLoading: FrameLayout
    private lateinit var splashProgressFill: View
    private lateinit var splashProgressTrack: FrameLayout

    // Game Views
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

    // Menu Views
    private lateinit var menuTitleText: TextView
    private lateinit var menuSubtitleText: TextView
    private lateinit var menuStatBox: LinearLayout
    private lateinit var menuStatLabel: TextView
    private lateinit var menuHighScoreText: TextView
    private lateinit var menuPlayBtn: TextView
    private lateinit var menuSettingsBtn: TextView
    private lateinit var menuFooterText: TextView
    private lateinit var changelogCard: LinearLayout
    private lateinit var changelogVersionText: TextView
    private lateinit var changelogPrevBtn: TextView
    private lateinit var changelogNextBtn: TextView
    private lateinit var changelogList: LinearLayout
    private var currentChangelogIndex = 0

    // Settings Views
    private lateinit var settingsTitleText: TextView
    private lateinit var settingsSubtitleText: TextView
    private lateinit var musicPillText: TextView
    private lateinit var sfxPillText: TextView
    private lateinit var musicSlider: SeekBar
    private lateinit var sfxSlider: SeekBar
    private lateinit var themeButtons: Map<String, TextView>
    private lateinit var settingsBackBtn: TextView
    private lateinit var settingsCards: MutableList<LinearLayout>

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
        gameState = storage.loadGameState()
        settingsCards = mutableListOf()

        buildUi()
        applyTheme(currentTheme)
        updateScoreAndTrayUi()
        renderChangelog()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    splashScreen.visibility == View.VISIBLE -> finish()
                    menuOverlay.visibility == View.VISIBLE && menuSettingsView.visibility == View.VISIBLE -> closeSettings()
                    menuOverlay.visibility == View.VISIBLE -> finish()
                    else -> openMainMenu()
                }
            }
        })

        // Start music gently on first resume
        if (storage.musicLevel > 0) {
            soundEngine.startMusic()
        }

        runSplashSequence()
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

        // 1. Game Screen
        gameScreen = buildGameScreen()
        rootContainer.addView(gameScreen)

        // 2. Full-screen Drag & FX Overlay
        dragOverlay = DragOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootContainer.addView(dragOverlay)

        // 3. Menu Overlay (Main + Settings)
        menuOverlay = buildMenuOverlay()
        rootContainer.addView(menuOverlay)

        // 4. Splash Screen
        splashScreen = buildSplashScreen()
        rootContainer.addView(splashScreen)

        // Safe area insets for game screen & menu overlay
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            gameScreen.setPadding(dp(16), bars.top + dp(10), dp(16), bars.bottom + dp(14))
            menuMainView.setPadding(dp(24), bars.top + dp(18), dp(24), bars.bottom + dp(20))
            menuSettingsView.setPadding(dp(24), bars.top + dp(18), dp(24), bars.bottom + dp(20))
            insets
        }

        setContentView(rootContainer)
    }

    private fun buildGameScreen(): LinearLayout {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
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
                openMainMenu()
            }
        }
        restartBtn = makeIconButton("↻", 20f).apply {
            setOnClickListener {
                soundEngine.playSoftPop()
                resetGame()
            }
        }

        leftGroup.addView(backBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginEnd = dp(8)
        })
        leftGroup.addView(restartBtn, LinearLayout.LayoutParams(dp(44), dp(44)))

        val spacer = View(this)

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
            setTextColor(0xFFF59E0B.toInt())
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
        topBar.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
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
            background = roundBg(0xFFF59E0B.toInt(), 8f)
        }

        heroWrap.addView(scoreHeroContainer)
        heroWrap.addView(comboBadgeText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) })
        screen.addView(heroWrap)

        // Board Center Area
        val boardArea = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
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

    private fun handleTrayTouch(slot: TraySlotView, event: MotionEvent): Boolean {
        if (isGameOverAnimating || gameState.isGameOver) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = gameState.tray[slot.slotIndex] ?: return false
                soundEngine.playSoftPop()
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

        val col = floor(relX / cs).toInt()
        val row = floor(relY / cs).toInt()

        if (row in 0..(8 - piece.height) && col in 0..(8 - piece.width)) {
            if (row != dragTargetRow || col != dragTargetCol) {
                dragTargetRow = row
                dragTargetCol = col
                dragIsValid = gameState.canPlace(piece, row, col)
                boardView.setGhost(piece, row, col, dragIsValid)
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

        if (outcome.linesCleared > 0) {
            soundEngine.playLineClearExplosion(outcome.linesCleared, outcome.comboCount)
            boardView.spawnLineClearFx(outcome.clearedCells)
            boardView.triggerShake()

            // Calculate overlay coordinates for flying energy orbs
            boardView.getGridScreenOrigin(tmpBoardOrigin)
            dragOverlay.getLocationOnScreen(tmpOverlayOrigin)
            scoreValueText.getLocationOnScreen(tmpScoreLoc)

            val gridOx = (tmpBoardOrigin[0] - tmpOverlayOrigin[0]).toFloat()
            val gridOy = (tmpBoardOrigin[1] - tmpOverlayOrigin[1]).toFloat()
            val targetX = (tmpScoreLoc[0] - tmpOverlayOrigin[0]) + scoreValueText.width / 2f
            val targetY = (tmpScoreLoc[1] - tmpOverlayOrigin[1]) + scoreValueText.height / 2f

            dragOverlay.spawnScoreFlyEffect(
                outcome.clearedCells,
                gridOx,
                gridOy,
                boardView.cellSize,
                targetX,
                targetY,
                outcome.scoreDelta,
                outcome.comboCount
            )

            // Keep old score briefly, then punch & count up when orbs arrive
            scoreValueText.text = outcome.previousScore.toString()
            highScoreValueText.text = outcome.highScore.toString()
            menuHighScoreText.text = outcome.highScore.toString()
            updateComboBadge(outcome.comboCount)
            boardView.gameState = gameState
            updateTrayPieces()

            handler.postDelayed({
                soundEngine.playScoreAbsorb()
                animateScorePunchAndCount(outcome.previousScore, outcome.newScore)
            }, 340L)
        } else {
            soundEngine.playSoftPop()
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
        menuHighScoreText.text = gameState.highScore.toString()

        soundEngine.playGameOverCrumble()
        gameOverBanner.visibility = View.VISIBLE
        gameOverBanner.alpha = 0f
        gameOverBanner.scaleX = 0.9f
        gameOverBanner.scaleY = 0.9f
        gameOverBanner.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(400)
            .start()

        handler.postDelayed({
            gameOverBanner.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(400)
                .withEndAction { gameOverBanner.visibility = View.GONE }
                .start()
        }, 3200L)

        handler.postDelayed({
            resetGame()
            isGameOverAnimating = false
        }, 3650L)
    }

    private fun resetGame() {
        cancelDrag()
        gameState.resetKeepHighScore()
        storage.saveGameState(gameState)
        updateScoreAndTrayUi()
    }

    private fun updateScoreAndTrayUi() {
        scoreValueText.text = gameState.currentScore.toString()
        highScoreValueText.text = gameState.highScore.toString()
        menuHighScoreText.text = gameState.highScore.toString()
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

    // ---- Menu & Settings Overlay ----

    private fun buildMenuOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.VISIBLE
            isClickable = true
        }

        menuMainView = buildMainMenuView()
        menuSettingsView = buildSettingsView().apply { visibility = View.GONE }

        overlay.addView(menuMainView)
        overlay.addView(menuSettingsView)
        return overlay
    }

    private fun buildMainMenuView(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Brand
        menuTitleText = TextView(this).apply {
            text = getString(R.string.app_name)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 52f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = -0.03f
            gravity = Gravity.CENTER
        }
        menuSubtitleText = TextView(this).apply {
            text = getString(R.string.subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.25f
            gravity = Gravity.CENTER
        }
        content.addView(menuTitleText)
        content.addView(menuSubtitleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(24) })

        // High Score Box
        menuStatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        menuStatLabel = TextView(this).apply {
            text = getString(R.string.highest_score)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.16f
        }
        menuHighScoreText = TextView(this).apply {
            text = "0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        menuStatBox.addView(menuStatLabel)
        menuStatBox.addView(menuHighScoreText)
        content.addView(menuStatBox, maxWidthParams(dp(340), bottomMargin = dp(14)))

        // Play Button
        menuPlayBtn = TextView(this).apply {
            text = getString(R.string.play)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(24), dp(16), dp(24), dp(18))
            setOnClickListener {
                soundEngine.playSoftPop()
                startGameFromMenu()
            }
        }
        content.addView(menuPlayBtn, maxWidthParams(dp(340), bottomMargin = dp(12)))

        // Settings Button
        menuSettingsBtn = TextView(this).apply {
            text = getString(R.string.settings)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(24), dp(15), dp(24), dp(15))
            setOnClickListener {
                soundEngine.playSoftPop()
                openSettings()
            }
        }
        content.addView(menuSettingsBtn, maxWidthParams(dp(340), bottomMargin = dp(14)))

        // Changelog Card
        changelogCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val clHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        changelogPrevBtn = makeMiniNavBtn("‹").apply {
            setOnClickListener {
                if (currentChangelogIndex > 0) {
                    currentChangelogIndex--
                    soundEngine.playSoftPop()
                    renderChangelog()
                }
            }
        }
        changelogVersionText = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        changelogNextBtn = makeMiniNavBtn("›").apply {
            setOnClickListener {
                if (currentChangelogIndex < ChangelogData.VERSIONS.lastIndex) {
                    currentChangelogIndex++
                    soundEngine.playSoftPop()
                    renderChangelog()
                }
            }
        }
        clHeader.addView(changelogPrevBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        clHeader.addView(changelogVersionText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clHeader.addView(changelogNextBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        changelogCard.addView(clHeader)

        val clScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(106)
            )
        }
        changelogList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        clScroll.addView(changelogList)
        changelogCard.addView(clScroll)

        content.addView(changelogCard, maxWidthParams(dp(340), bottomMargin = dp(20)))

        menuFooterText = TextView(this).apply {
            text = getString(R.string.by_studio)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        content.addView(menuFooterText)

        container.addView(content)
        return container
    }

    private fun buildSettingsView(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        settingsTitleText = TextView(this).apply {
            text = getString(R.string.settings)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        settingsSubtitleText = TextView(this).apply {
            text = getString(R.string.settings_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.22f
            gravity = Gravity.CENTER
        }
        content.addView(settingsTitleText)
        content.addView(settingsSubtitleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(24) })

        // Music Card
        musicPillText = makePillText(soundEngine.musicLevel.toString())
        musicSlider = SeekBar(this).apply {
            max = 10
            progress = soundEngine.musicLevel
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    soundEngine.setMusicVolume(value)
                    storage.musicLevel = value
                    musicPillText.text = value.toString()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    soundEngine.playSoftPop()
                }
            })
        }
        content.addView(makeSettingCard(getString(R.string.music), musicPillText, musicSlider), maxWidthParams(dp(340), bottomMargin = dp(14)))

        // SFX Card
        sfxPillText = makePillText(soundEngine.sfxLevel.toString())
        sfxSlider = SeekBar(this).apply {
            max = 10
            progress = soundEngine.sfxLevel
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    soundEngine.setSfxVolume(value)
                    storage.sfxLevel = value
                    sfxPillText.text = value.toString()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    soundEngine.playSoftPop()
                }
            })
        }
        content.addView(makeSettingCard(getString(R.string.effects), sfxPillText, sfxSlider), maxWidthParams(dp(340), bottomMargin = dp(14)))

        // Theme Card
        val themeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val themeHeader = TextView(this).apply {
            text = getString(R.string.theme)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        themeCard.addView(themeHeader, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val map = LinkedHashMap<String, TextView>()
        GameTheme.ALL.forEachIndexed { idx, th ->
            val btn = TextView(this).apply {
                text = th.displayName
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setPadding(dp(6), dp(11), dp(6), dp(11))
                setOnClickListener {
                    if (currentTheme.id != th.id) {
                        soundEngine.playSoftPop()
                        storage.themeId = th.id
                        applyTheme(th)
                    }
                }
            }
            themeRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < GameTheme.ALL.lastIndex) marginEnd = dp(8)
            })
            map[th.id] = btn
        }
        themeButtons = map
        themeCard.addView(themeRow)
        settingsCards.add(themeCard)
        content.addView(themeCard, maxWidthParams(dp(340), bottomMargin = dp(22)))

        // Back Button
        settingsBackBtn = TextView(this).apply {
            text = getString(R.string.back)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(24), dp(15), dp(24), dp(15))
            setOnClickListener {
                soundEngine.playSoftPop()
                closeSettings()
            }
        }
        content.addView(settingsBackBtn, maxWidthParams(dp(340), bottomMargin = 0))

        container.addView(content)
        return container
    }

    private fun makeSettingCard(title: String, pill: TextView, slider: SeekBar): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val nameText = TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        header.addView(nameText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(pill)
        card.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })
        card.addView(slider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        settingsCards.add(card)
        return card
    }

    private fun makePillText(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(0xFF3B82F6.toInt())
        setPadding(dp(10), dp(2), dp(10), dp(2))
        background = GradientDrawable().apply {
            setColor(0x203B82F6)
            cornerRadius = dpf(8f)
            setStroke(dp(1), 0x4D3B82F6)
        }
    }

    private fun makeIconButton(symbol: String, sizeSp: Float): TextView = TextView(this).apply {
        text = symbol
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
    }

    private fun makeMiniNavBtn(symbol: String): TextView = TextView(this).apply {
        text = symbol
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(0x0DFFFFFF)
            cornerRadius = dpf(8f)
            setStroke(dp(1), 0x18FFFFFF)
        }
    }

    private fun maxWidthParams(widthPx: Int, bottomMargin: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            minOf(widthPx, resources.displayMetrics.widthPixels - dp(48)),
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            this.bottomMargin = bottomMargin
        }

    private fun roundBg(color: Int, radiusDp: Float, strokeColor: Int = 0, strokeWidthDp: Float = 1f): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dpf(radiusDp)
            if (strokeColor != 0) setStroke(dpf(strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
        }

    private fun renderChangelog() {
        val current = ChangelogData.VERSIONS[currentChangelogIndex]
        changelogVersionText.text = current.version
        changelogPrevBtn.alpha = if (currentChangelogIndex > 0) 1f else 0.25f
        changelogPrevBtn.isEnabled = currentChangelogIndex > 0
        changelogNextBtn.alpha = if (currentChangelogIndex < ChangelogData.VERSIONS.lastIndex) 1f else 0.25f
        changelogNextBtn.isEnabled = currentChangelogIndex < ChangelogData.VERSIONS.lastIndex

        changelogList.removeAllViews()
        current.items.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
            }

            val (tagBg, tagBorder, tagText) = when (item.tag) {
                "feature" -> Triple(0x2610B981, 0x5910B981, 0xFF34D399.toInt())
                "fix" -> Triple(0x26F59E0B, 0x59F59E0B, 0xFFFBBF24.toInt())
                else -> Triple(0x263B82F6, 0x593B82F6, 0xFF60A5FA.toInt())
            }

            val tagView = TextView(this).apply {
                text = item.tag.uppercase()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(tagText)
                setPadding(dp(6), dp(2), dp(6), dp(2))
                background = roundBg(tagBg, 5f, tagBorder, 1f)
            }

            val textView = TextView(this).apply {
                text = item.text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(currentTheme.textMuted)
            }

            row.addView(tagView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(1)
                marginEnd = dp(8)
            })
            row.addView(textView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            changelogList.addView(row)
        }
    }

    // ---- Splash Sequence ----

    private fun buildSplashScreen(): FrameLayout {
        val splash = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
        }

        // Phase 1: Kria Games Logo
        splashPhaseLogo = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        splashLogoImg = ImageView(this).apply {
            setImageResource(R.drawable.kria_games_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(dp(290), dp(290), Gravity.CENTER)
        }
        splashPhaseLogo.addView(splashLogoImg)

        // Phase 2: Fullscreen loading art + elevated progress bar
        splashPhaseLoading = FrameLayout(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val bgImg = ImageView(this).apply {
            setImageResource(R.drawable.gridrun_loading)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        splashPhaseLoading.addView(bgImg)

        splashProgressTrack = FrameLayout(this).apply {
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = GradientDrawable().apply {
                setColor(0xB30F172A.toInt())
                cornerRadius = dpf(999f)
                setStroke(dp(1), 0x38FFFFFF)
            }
            layoutParams = FrameLayout.LayoutParams(dp(280), dp(10), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(86)
            }
        }
        splashProgressFill = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF2563EB.toInt(), 0xFF3B82F6.toInt(), 0xFF60A5FA.toInt())
            ).apply {
                cornerRadius = dpf(999f)
            }
            layoutParams = FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        splashProgressTrack.addView(splashProgressFill)
        splashPhaseLoading.addView(splashProgressTrack)

        splash.addView(splashPhaseLogo)
        splash.addView(splashPhaseLoading)
        return splash
    }

    private fun runSplashSequence() {
        // Phase 1: Fade in Kria Games logo
        handler.postDelayed({
            splashLogoImg.animate().alpha(1f).setDuration(900).start()
        }, 180L)

        // Fade out Kria Games logo
        handler.postDelayed({
            splashLogoImg.animate().alpha(0f).setDuration(600).start()
        }, 1850L)

        // Phase 2: Switch to Loading Screen
        handler.postDelayed({
            splashPhaseLogo.visibility = View.GONE
            splashPhaseLoading.visibility = View.VISIBLE
            animateLoadingBar(0.28f, 380L, 120L)
            animateLoadingBar(0.58f, 450L, 760L)
            animateLoadingBar(0.88f, 450L, 1450L)
            animateLoadingBar(1.00f, 350L, 2000L)

            handler.postDelayed({ openMainMenu(fromSplash = true) }, 2450L)
        }, 2550L)
    }

    private fun animateLoadingBar(fraction: Float, durationMs: Long, delayMs: Long) {
        handler.postDelayed({
            val maxW = (splashProgressTrack.width - dp(4)).coerceAtLeast(1)
            val startW = splashProgressFill.layoutParams.width
            val targetW = (maxW * fraction).toInt()
            ValueAnimator.ofInt(startW, targetW).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    val lp = splashProgressFill.layoutParams
                    lp.width = anim.animatedValue as Int
                    splashProgressFill.layoutParams = lp
                }
                start()
            }
        }, delayMs)
    }

    private fun openMainMenu(fromSplash: Boolean = false) {
        menuHighScoreText.text = gameState.highScore.toString()
        menuMainView.visibility = View.VISIBLE
        menuSettingsView.visibility = View.GONE
        menuOverlay.visibility = View.VISIBLE
        menuOverlay.alpha = 1f

        if (fromSplash) {
            splashScreen.animate().alpha(0f).setDuration(420).withEndAction {
                splashScreen.visibility = View.GONE
            }.start()
        }
    }

    private fun startGameFromMenu() {
        menuOverlay.animate().alpha(0f).setDuration(300).withEndAction {
            menuOverlay.visibility = View.GONE
        }.start()
    }

    private fun openSettings() {
        musicSlider.progress = soundEngine.musicLevel
        musicPillText.text = soundEngine.musicLevel.toString()
        sfxSlider.progress = soundEngine.sfxLevel
        sfxPillText.text = soundEngine.sfxLevel.toString()
        menuMainView.visibility = View.GONE
        menuSettingsView.visibility = View.VISIBLE
    }

    private fun closeSettings() {
        menuSettingsView.visibility = View.GONE
        menuMainView.visibility = View.VISIBLE
    }

    // ---- Theme Application ----

    private fun applyTheme(t: GameTheme) {
        currentTheme = t
        val bgGradient = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = resources.displayMetrics.heightPixels * 0.72f
            setGradientCenter(0.5f, 0.28f)
            colors = intArrayOf(t.bgGradientCenter, t.bgGradientMid, t.bgGradientEdge)
        }
        rootContainer.background = bgGradient
        menuOverlay.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = resources.displayMetrics.heightPixels * 0.72f
            setGradientCenter(0.5f, 0.28f)
            colors = intArrayOf(t.bgGradientCenter, t.bgGradientMid, t.bgGradientEdge)
        }

        // Gradient title shaders
        menuTitleText.post {
            val w = menuTitleText.width.toFloat().coerceAtLeast(100f)
            menuTitleText.paint.shader = LinearGradient(
                0f, 0f, w, menuTitleText.height.toFloat(),
                intArrayOf(t.titleGradStart, t.titleGradMid, t.titleGradEnd),
                null,
                Shader.TileMode.CLAMP
            )
            menuTitleText.invalidate()
        }
        settingsTitleText.post {
            val w = settingsTitleText.width.toFloat().coerceAtLeast(100f)
            settingsTitleText.paint.shader = LinearGradient(
                0f, 0f, w, settingsTitleText.height.toFloat(),
                intArrayOf(t.titleGradStart, t.titleGradMid, t.titleGradEnd),
                null,
                Shader.TileMode.CLAMP
            )
            settingsTitleText.invalidate()
        }

        menuSubtitleText.setTextColor(t.textMuted)
        settingsSubtitleText.setTextColor(t.textMuted)
        menuFooterText.setTextColor(t.textSubtle)

        menuStatBox.background = roundBg(t.bgCard, 18f, t.borderGold, 1f)
        menuStatLabel.setTextColor(t.accentGold)

        menuPlayBtn.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(t.playBtnTop, t.playBtnBottom)
        ).apply {
            cornerRadius = dpf(16f)
            setStroke(dp(2), t.playBtnBevel)
        }

        menuSettingsBtn.background = roundBg(t.bgCard, 16f, t.borderMedium, 1f)
        menuSettingsBtn.setTextColor(t.textMain)
        settingsBackBtn.background = roundBg(t.bgCard, 16f, t.borderMedium, 1f)
        settingsBackBtn.setTextColor(t.textMain)

        changelogCard.background = roundBg(t.bgSecondary, 16f, t.borderSubtle, 1f)
        changelogVersionText.setTextColor(t.textMain)

        settingsCards.forEach { card ->
            card.background = roundBg(t.bgCard, 16f, t.borderSubtle, 1f)
        }

        themeButtons.forEach { (id, btn) ->
            val selected = id == t.id
            btn.background = if (selected) {
                roundBg(BlockRenderer.withAlpha(t.accentGold, 0.18f), 12f, t.accentGold, 1.2f)
            } else {
                roundBg(0x0AFFFFFF, 12f, t.borderSubtle, 1f)
            }
            btn.setTextColor(if (selected) Color.WHITE else t.textMuted)
        }

        backBtn.background = roundBg(t.bgSecondary, 12f, t.borderSubtle, 1f)
        restartBtn.background = roundBg(t.bgSecondary, 12f, t.borderSubtle, 1f)
        restartBtn.setTextColor(t.textMuted)

        bestBadgeContainer.background = roundBg(t.bgCard, 16f, t.borderGold, 1f)
        scoreHeroContainer.background = roundBg(t.bgCard, 18f, t.borderMedium, 1f)
        (scoreHeroContainer.tag as? TextView)?.setTextColor(t.textMuted)

        boardView.theme = t
        traySlots.forEach { it.theme = t }
        renderChangelog()
    }
}
