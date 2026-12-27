package com.kriagames.gridrun.ui

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.kriagames.gridrun.R
import com.kriagames.gridrun.engine.ChangelogData
import com.kriagames.gridrun.engine.GameState
import com.kriagames.gridrun.theme.GameTheme

/**
 * D3: Modular Main Menu & Settings overlay with:
 * - A2: Continue / New Game split when saved game has active progress
 * - A5: Color swatch preview dots on theme selector buttons
 * - C6: Lifetime stats summary strip (Lines Cleared / Best Combo / Games)
 * - B1: Haptic Feedback toggle in Settings
 * - Changelog viewer (v1.2.0, v1.1.0, v1.0.0)
 */
class MenuOverlayView(
    context: Context,
    private val listener: Listener
) : FrameLayout(context) {

    interface Listener {
        fun onContinueGame()
        fun onNewGame()
        fun onMusicChanged(level: Int)
        fun onSfxChanged(level: Int)
        fun onHapticsToggled(enabled: Boolean)
        fun onThemeSelected(theme: GameTheme)
        fun onButtonPop()
    }

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int): Int = (v * density).toInt()
    private fun dpf(v: Float): Float = v * density

    private var currentTheme: GameTheme = GameTheme.MODERN_DARK
    private var currentChangelogIndex = 0

    val mainView: LinearLayout
    val settingsView: LinearLayout

    // Main Menu widgets
    private val titleText: TextView
    private val subtitleText: TextView
    private val statBox: LinearLayout
    private val statLabel: TextView
    private val highScoreText: TextView
    private val statsStripText: TextView
    private val continueBtn: TextView
    private val newGameBtn: TextView
    private val settingsBtn: TextView
    private val footerText: TextView
    private val changelogCard: LinearLayout
    private val changelogVersionText: TextView
    private val changelogPrevBtn: TextView
    private val changelogNextBtn: TextView
    private val changelogList: LinearLayout

    // Settings widgets
    private val settingsTitleText: TextView
    private val settingsSubtitleText: TextView
    private val musicPill: TextView
    private val sfxPill: TextView
    private val musicSlider: SeekBar
    private val sfxSlider: SeekBar
    private val hapticsToggleBtn: TextView
    private val themeButtons = LinkedHashMap<String, LinearLayout>()
    private val settingsBackBtn: TextView
    private val settingsCards = mutableListOf<LinearLayout>()

    var hapticsEnabled: Boolean = true
        set(value) {
            field = value
            updateHapticsToggleUi()
        }

    init {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        isClickable = true

        // ---- MAIN VIEW ----
        mainView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        val mainContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        titleText = TextView(context).apply {
            text = context.getString(R.string.app_name)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 52f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = -0.03f
            gravity = Gravity.CENTER
        }
        subtitleText = TextView(context).apply {
            text = context.getString(R.string.subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.25f
            gravity = Gravity.CENTER
        }
        mainContent.addView(titleText)
        mainContent.addView(subtitleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(20) })

        // High Score + C6 Lifetime Stats Box
        statBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(14), dp(20), dp(12))
        }
        statLabel = TextView(context).apply {
            text = context.getString(R.string.highest_score)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.16f
        }
        highScoreText = TextView(context).apply {
            text = "0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        statsStripText = TextView(context).apply {
            text = "Lines: 0  •  Best Combo: x0  •  Games: 0"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        statBox.addView(statLabel)
        statBox.addView(highScoreText)
        statBox.addView(statsStripText)
        mainContent.addView(statBox, maxWidthParams(dp(340), bottomMargin = dp(12)))

        // A2: Primary Continue/Play button
        continueBtn = TextView(context).apply {
            text = context.getString(R.string.play)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(24), dp(15), dp(24), dp(17))
            setOnClickListener {
                listener.onButtonPop()
                listener.onContinueGame()
            }
        }
        mainContent.addView(continueBtn, maxWidthParams(dp(340), bottomMargin = dp(10)))

        // A2: Secondary New Game button (visible when an active game exists)
        newGameBtn = TextView(context).apply {
            text = "New Game"
            gravity = Gravity.CENTER
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(24), dp(12), dp(24), dp(12))
            setOnClickListener {
                listener.onButtonPop()
                listener.onNewGame()
            }
        }
        mainContent.addView(newGameBtn, maxWidthParams(dp(340), bottomMargin = dp(10)))

        settingsBtn = TextView(context).apply {
            text = context.getString(R.string.settings)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(24), dp(14), dp(24), dp(14))
            setOnClickListener {
                listener.onButtonPop()
                openSettings()
            }
        }
        mainContent.addView(settingsBtn, maxWidthParams(dp(340), bottomMargin = dp(12)))

        // Changelog Card
        changelogCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val clHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        changelogPrevBtn = makeMiniNavBtn("‹").apply {
            setOnClickListener {
                if (currentChangelogIndex > 0) {
                    currentChangelogIndex--
                    listener.onButtonPop()
                    renderChangelog()
                }
            }
        }
        changelogVersionText = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        changelogNextBtn = makeMiniNavBtn("›").apply {
            setOnClickListener {
                if (currentChangelogIndex < ChangelogData.VERSIONS.lastIndex) {
                    currentChangelogIndex++
                    listener.onButtonPop()
                    renderChangelog()
                }
            }
        }
        clHeader.addView(changelogPrevBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        clHeader.addView(changelogVersionText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        clHeader.addView(changelogNextBtn, LinearLayout.LayoutParams(dp(30), dp(30)))
        changelogCard.addView(clHeader)

        val clScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(104))
        }
        changelogList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        clScroll.addView(changelogList)
        changelogCard.addView(clScroll)
        mainContent.addView(changelogCard, maxWidthParams(dp(340), bottomMargin = dp(16)))

        footerText = TextView(context).apply {
            text = context.getString(R.string.by_studio)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        mainContent.addView(footerText)
        mainView.addView(mainContent)

        // ---- SETTINGS VIEW ----
        settingsView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        val settingsContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        settingsTitleText = TextView(context).apply {
            text = context.getString(R.string.settings)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        settingsSubtitleText = TextView(context).apply {
            text = context.getString(R.string.settings_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.22f
            gravity = Gravity.CENTER
        }
        settingsContent.addView(settingsTitleText)
        settingsContent.addView(settingsSubtitleText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(20) })

        musicPill = makePill("8")
        musicSlider = SeekBar(context).apply {
            max = 10
            progress = 8
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    musicPill.text = value.toString()
                    listener.onMusicChanged(value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { listener.onButtonPop() }
            })
        }
        settingsContent.addView(makeSliderCard(context.getString(R.string.music), musicPill, musicSlider), maxWidthParams(dp(340), dp(12)))

        sfxPill = makePill("8")
        sfxSlider = SeekBar(context).apply {
            max = 10
            progress = 8
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    sfxPill.text = value.toString()
                    listener.onSfxChanged(value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { listener.onButtonPop() }
            })
        }
        settingsContent.addView(makeSliderCard(context.getString(R.string.effects), sfxPill, sfxSlider), maxWidthParams(dp(340), dp(12)))

        // B1: Haptics Toggle Card
        val hapticCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val hapticLabel = TextView(context).apply {
            text = "Haptics"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        hapticsToggleBtn = TextView(context).apply {
            text = "ON"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(16), dp(6), dp(16), dp(6))
            setOnClickListener {
                hapticsEnabled = !hapticsEnabled
                listener.onHapticsToggled(hapticsEnabled)
                listener.onButtonPop()
            }
        }
        hapticCard.addView(hapticLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hapticCard.addView(hapticsToggleBtn)
        settingsCards.add(hapticCard)
        settingsContent.addView(hapticCard, maxWidthParams(dp(340), dp(12)))

        // A5: Theme Card with Swatch Dots
        val themeCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val themeHeader = TextView(context).apply {
            text = context.getString(R.string.theme)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        themeCard.addView(themeHeader, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val themeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        GameTheme.ALL.forEachIndexed { idx, th ->
            val btn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(10))
                setOnClickListener {
                    if (currentTheme.id != th.id) {
                        listener.onButtonPop()
                        listener.onThemeSelected(th)
                    }
                }
            }
            val dotsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            th.swatchColors.forEachIndexed { dIdx, col ->
                val dot = View(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(col)
                        setStroke(dp(1), 0x55FFFFFF)
                    }
                }
                dotsRow.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    if (dIdx < th.swatchColors.lastIndex) marginEnd = dp(4)
                })
            }
            val label = TextView(context).apply {
                text = th.displayName
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            btn.addView(dotsRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) })
            btn.addView(label)
            btn.tag = label

            themeRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx < GameTheme.ALL.lastIndex) marginEnd = dp(8)
            })
            themeButtons[th.id] = btn
        }
        themeCard.addView(themeRow)
        settingsCards.add(themeCard)
        settingsContent.addView(themeCard, maxWidthParams(dp(340), dp(20)))

        settingsBackBtn = TextView(context).apply {
            text = context.getString(R.string.back)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(24), dp(14), dp(24), dp(14))
            setOnClickListener {
                listener.onButtonPop()
                closeSettings()
            }
        }
        settingsContent.addView(settingsBackBtn, maxWidthParams(dp(340), 0))
        settingsView.addView(settingsContent)

        addView(mainView)
        addView(settingsView)
        renderChangelog()
        updateHapticsToggleUi()
    }

    fun syncState(state: GameState, musicLevel: Int, sfxLevel: Int, haptics: Boolean) {
        highScoreText.text = state.highScore.toString()
        statsStripText.text = "Lines: ${state.totalLinesCleared}  •  Best: x${state.bestCombo}  •  Games: ${state.gamesPlayed}"

        if (state.hasActiveProgress) {
            continueBtn.text = "Continue (${state.currentScore})"
            newGameBtn.visibility = View.VISIBLE
        } else {
            continueBtn.text = context.getString(R.string.play)
            newGameBtn.visibility = View.GONE
        }

        musicSlider.progress = musicLevel
        musicPill.text = musicLevel.toString()
        sfxSlider.progress = sfxLevel
        sfxPill.text = sfxLevel.toString()
        hapticsEnabled = haptics
    }

    fun openSettings() {
        mainView.visibility = View.GONE
        settingsView.visibility = View.VISIBLE
    }

    fun closeSettings() {
        settingsView.visibility = View.GONE
        mainView.visibility = View.VISIBLE
    }

    fun isSettingsOpen(): Boolean = settingsView.visibility == View.VISIBLE

    fun applyTheme(t: GameTheme) {
        currentTheme = t
        background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = resources.displayMetrics.heightPixels * 0.72f
            setGradientCenter(0.5f, 0.28f)
            colors = intArrayOf(t.bgGradientCenter, t.bgGradientMid, t.bgGradientEdge)
        }

        titleText.post {
            val w = titleText.width.toFloat().coerceAtLeast(100f)
            titleText.paint.shader = LinearGradient(
                0f, 0f, w, titleText.height.toFloat(),
                intArrayOf(t.titleGradStart, t.titleGradMid, t.titleGradEnd),
                null,
                Shader.TileMode.CLAMP
            )
            titleText.invalidate()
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

        subtitleText.setTextColor(t.textMuted)
        settingsSubtitleText.setTextColor(t.textMuted)
        statsStripText.setTextColor(t.textMuted)
        footerText.setTextColor(t.textSubtle)

        statBox.background = roundBg(t.bgCard, 18f, t.borderGold, 1.2f)
        statLabel.setTextColor(t.accentGold)

        continueBtn.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(t.playBtnTop, t.playBtnBottom)
        ).apply {
            cornerRadius = dpf(16f)
            setStroke(dp(2), t.playBtnBevel)
        }

        newGameBtn.background = roundBg(t.bgCard, 16f, t.borderGold, 1f)
        newGameBtn.setTextColor(t.accentGold)

        settingsBtn.background = roundBg(t.bgCard, 16f, t.borderMedium, 1f)
        settingsBtn.setTextColor(t.textMain)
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
                roundBg(BlockRenderer.withAlpha(t.accentGold, 0.20f), 12f, t.accentGold, 1.4f)
            } else {
                roundBg(0x0AFFFFFF, 12f, t.borderSubtle, 1f)
            }
            (btn.tag as? TextView)?.setTextColor(if (selected) Color.WHITE else t.textMuted)
        }

        updateHapticsToggleUi()
        renderChangelog()
    }

    private fun updateHapticsToggleUi() {
        if (hapticsEnabled) {
            hapticsToggleBtn.text = "ON"
            hapticsToggleBtn.setTextColor(Color.WHITE)
            hapticsToggleBtn.background = roundBg(0x3310B981, 10f, 0xFF10B981.toInt(), 1.2f)
        } else {
            hapticsToggleBtn.text = "OFF"
            hapticsToggleBtn.setTextColor(currentTheme.textMuted)
            hapticsToggleBtn.background = roundBg(0x14FFFFFF, 10f, currentTheme.borderSubtle, 1f)
        }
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
            val row = LinearLayout(context).apply {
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

            val tagView = TextView(context).apply {
                text = item.tag.uppercase()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(tagText)
                setPadding(dp(6), dp(2), dp(6), dp(2))
                background = roundBg(tagBg, 5f, tagBorder, 1f)
            }

            val textView = TextView(context).apply {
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

    private fun makeSliderCard(title: String, pill: TextView, slider: SeekBar): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val nameText = TextView(context).apply {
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
        ).apply { bottomMargin = dp(8) })
        card.addView(slider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        settingsCards.add(card)
        return card
    }

    private fun makePill(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(0xFF3B82F6.toInt())
        setPadding(dp(10), dp(2), dp(10), dp(2))
        background = roundBg(0x203B82F6, 8f, 0x4D3B82F6, 1f)
    }

    private fun makeMiniNavBtn(symbol: String): TextView = TextView(context).apply {
        text = symbol
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = roundBg(0x0DFFFFFF, 8f, 0x18FFFFFF, 1f)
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
}
