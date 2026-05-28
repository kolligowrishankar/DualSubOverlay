package com.dualsubapp

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.dualsubapp.overlay.OverlayManager
import com.dualsubapp.service.SubtitleAccessibilityService

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    // UI Status components
    private lateinit var tvA11yStatus: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var btnA11yRow: LinearLayout
    private lateinit var btnOverlayRow: LinearLayout
    private lateinit var readyCard: LinearLayout
    private lateinit var masterSwitch: Switch
    private lateinit var sliderY: SeekBar
    private lateinit var tvSliderHint: TextView
    private lateinit var spnSrc: LinearLayout
    private lateinit var spnTgt: LinearLayout

    private val languages = listOf(
        "auto" to "🌐 Auto-detect", "de" to "🇩🇪 German", "en" to "🇬🇧 English",
        "fr" to "🇫🇷 French", "es" to "🇪🇸 Spanish", "it" to "🇮🇹 Italian",
        "pt" to "🇵🇹 Portuguese", "nl" to "🇳🇱 Dutch", "pl" to "🇵🇱 Polish",
        "ru" to "🇷🇺 Russian", "ja" to "🇯🇵 Japanese", "zh-CN" to "🇨🇳 Chinese",
        "ko" to "🇰🇷 Korean", "ar" to "🇸🇦 Arabic", "hi" to "🇮🇳 Hindi"
    )

    // Colors mimicking a premium dark theme
    private val colorBg = 0xFF12121A.toInt()
    private val colorCard = 0xFF1C1C26.toInt()
    private val colorTextPrimary = 0xFFF0F0F5.toInt()
    private val colorTextSecondary = 0xFF8F8F9D.toInt()
    private val colorAccent = 0xFFFFD700.toInt()
    private val colorGreen = 0xFF4CAF50.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(OverlayManager.PREFS_NAME, MODE_PRIVATE)
        setContentView(buildProUI())
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    private fun buildProUI(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(colorBg)
            isVerticalScrollBarEnabled = false
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(40))
        }
        scroll.addView(root)

        // ── CUSTOM TOP APP BAR WITH 'FREE' BADGE ─────────────────────────
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(24))
        }
        
        // App Title
        val title = TextView(this).apply {
            text = "DualSub"
            textSize = 22f
            setTextColor(colorTextPrimary)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(title)

        // FREE Badge
        val freeBadge = TextView(this).apply {
            text = "FREE"
            textSize = 10f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedBg(0xFF2E7D32.toInt(), 12, 0, 0)
        }
        topBar.addView(freeBadge)
        root.addView(topBar)

        // ── MASTER SWITCH CARD ────────────────────────────────────────────
        val cardMaster = createCardContainer()
        val masterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val masterTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(0, 0, dp(16), 0)
        }
        masterTexts.addView(createLabel("Enable DualSub Overlay", 16f, colorTextPrimary))
        masterTexts.addView(createLabel("When ON: overlay appears in Netflix, YouTube, Prime, etc.\nWhen OFF: overlay never shows.", 12f, colorTextSecondary).apply { setPadding(0, dp(4), 0, 0) })
        
        masterSwitch = Switch(this).apply {
            isChecked = prefs.getBoolean(OverlayManager.KEY_ENABLED, true)
            thumbTintList = android.content.res.ColorStateList.valueOf(if (isChecked) colorAccent else 0xFF7A7A9A.toInt())
            trackTintList = android.content.res.ColorStateList.valueOf(if (isChecked) 0xFF665500.toInt() else 0xFF3A3A4A.toInt())
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean(OverlayManager.KEY_ENABLED, on).apply()
                thumbTintList = android.content.res.ColorStateList.valueOf(if (on) colorAccent else 0xFF7A7A9A.toInt())
                trackTintList = android.content.res.ColorStateList.valueOf(if (on) 0xFF665500.toInt() else 0xFF3A3A4A.toInt())
                SubtitleAccessibilityService.instance?.forceHide()
            }
        }
        masterRow.addView(masterTexts)
        masterRow.addView(masterSwitch)
        cardMaster.addView(masterRow)
        root.addView(cardMaster)
        root.addView(spacer(16))

        // ── PERMISSIONS CARDS ─────────────────────────────────────────────
        // Permission 1
        val cardA11y = createCardContainer()
        cardA11y.addView(createSectionHeader("Step 1 — Subtitle Reader Permission"))
        cardA11y.addView(createLabel("Allows DualSub to read subtitle text from Netflix, YouTube, Prime Video, etc.", 12f, colorTextSecondary).apply { setPadding(0, 0, 0, dp(8)) })
        tvA11yStatus = createStatusBadge()
        cardA11y.addView(tvA11yStatus)
        
        btnA11yRow = createSettingsRow("Open Accessibility Settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        cardA11y.addView(btnA11yRow)
        root.addView(cardA11y)
        root.addView(spacer(16))

        // Permission 2
        val cardOverlay = createCardContainer()
        cardOverlay.addView(createSectionHeader("Step 2 — Overlay Permission"))
        cardOverlay.addView(createLabel("Allows DualSub to draw the translated overlay above streaming apps.", 12f, colorTextSecondary).apply { setPadding(0, 0, 0, dp(8)) })
        tvOverlayStatus = createStatusBadge()
        cardOverlay.addView(tvOverlayStatus)
        
        btnOverlayRow = createSettingsRow("Grant Overlay Permission") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        cardOverlay.addView(btnOverlayRow)
        root.addView(cardOverlay)
        root.addView(spacer(16))

        // ── READY ALERT CARD ──────────────────────────────────────────────
        readyCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = roundedBg(0xFF14321A.toInt(), 8, 0xFF1E5B3A.toInt(), 1)
            visibility = View.GONE
        }
        readyCard.addView(createLabel("✓ DualSub is ready!", 15f, colorGreen, true))
        readyCard.addView(createLabel("Open Netflix, YouTube, Prime Video or any other streaming app. The overlay will appear automatically above the native subtitles.", 13f, 0xFF99C7A7.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        root.addView(readyCard)
        root.addView(spacer(16))

        // ── TRANSLATION ENGINE CONFIG CARD ────────────────────────────────
        val cardEngine = createCardContainer()
        cardEngine.addView(createSectionHeader("Language Pair"))

        cardEngine.addView(createLabel("Subtitle language (source)", 12f, colorTextSecondary).apply { setPadding(0, dp(4), 0, dp(4)) })
        spnSrc = createStyledSpinner(languages.map { it.second }, prefs.getString(OverlayManager.KEY_SOURCE, "auto"), languages) { code ->
            prefs.edit().putString(OverlayManager.KEY_SOURCE, code).apply()
            notifyChanged()
        }
        cardEngine.addView(spnSrc)

        cardEngine.addView(createLabel("Your language (target)", 12f, colorTextSecondary).apply { setPadding(0, dp(12), 0, dp(4)) })
        val tgtLangs = languages.filter { it.first != "auto" }
        spnTgt = createStyledSpinner(tgtLangs.map { it.second }, prefs.getString(OverlayManager.KEY_TARGET, "en"), tgtLangs) { code ->
            prefs.edit().putString(OverlayManager.KEY_TARGET, code).apply()
            notifyChanged()
        }
        cardEngine.addView(spnTgt)
        root.addView(cardEngine)
        root.addView(spacer(16))

        // ── CUSTOMIZATION CARD ────────────────────────────────────────────
        val cardCustom = createCardContainer()
        cardCustom.addView(createSectionHeader("Overlay Position"))
        cardCustom.addView(createLabel("Drag the slider to set the vertical position of the overlay on screen.\n0% = top of screen · 100% = bottom of screen\nYou can also drag the overlay directly while a video is playing.", 12f, colorTextSecondary).apply { setPadding(0, 0, 0, dp(12)) })

        val screenH = resources.displayMetrics.heightPixels
        val currentY = prefs.getInt(OverlayManager.KEY_Y_POS, (screenH * 0.72).toInt())
        val pct = ((currentY.toFloat() / screenH) * 100).toInt().coerceIn(0, 100)
        
        tvSliderHint = createLabel("Position: $pct% from top", 13f, colorAccent, true)
        cardCustom.addView(tvSliderHint)

        sliderY = SeekBar(this).apply {
            max = 100
            progress = pct
            progressTintList = android.content.res.ColorStateList.valueOf(colorAccent)
            thumbTintList = android.content.res.ColorStateList.valueOf(colorAccent)
            setPadding(0, dp(12), 0, dp(20))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    tvSliderHint.text = "Position: $p% from top"
                    if (fromUser) {
                        prefs.edit().putInt(OverlayManager.KEY_Y_POS, ((p / 100f) * screenH).toInt()).apply()
                        notifyChanged()
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        cardCustom.addView(sliderY)

        cardCustom.addView(createSectionHeader("Font Size"))
        val fontSizes = listOf(14, 16, 18, 20, 22, 24, 26, 28)
        val rg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        val savedFont = prefs.getInt(OverlayManager.KEY_FONT, 20)
        fontSizes.forEach { size ->
            rg.addView(RadioButton(this).apply {
                text = "$size "
                id = size
                setTextColor(colorTextPrimary)
                textSize = 13f
                isChecked = (size == savedFont)
                buttonTintList = android.content.res.ColorStateList.valueOf(colorAccent)
                setPadding(0, 0, dp(6), 0)
            })
        }
        val hScrollView = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        hScrollView.addView(rg)
        cardCustom.addView(hScrollView)
        root.addView(cardCustom)
        root.addView(spacer(16))

        // ── WHITELISTED APPS CHIPS ────────────────────────────────────────
        val cardApps = createCardContainer()
        cardApps.addView(createSectionHeader("Supported Apps"))
        
        val flexGrid = GridLayout(this).apply {
            columnCount = 2
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
            setPadding(0, dp(8), 0, 0)
        }
        
        val platforms = listOf("Netflix", "YouTube", "Amazon Prime Video", "Disney+", "Max (HBO)", "Apple TV+", "MX Player", "VLC")
        platforms.forEach { name ->
            val chipRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(0xFF232332.toInt(), 6, 0, 0)
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
            chipRow.addView(createLabel("✓", 12f, colorGreen, true).apply { setPadding(0, 0, dp(6), 0) })
            chipRow.addView(createLabel(name, 13f, colorTextPrimary))

            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            flexGrid.addView(chipRow, params)
        }
        cardApps.addView(flexGrid)
        root.addView(cardApps)

        return scroll
    }

    // ── UI HELPERS ─────────────────────────────────────────────────────────

    private fun createCardContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = roundedBg(colorCard, 12, 0, 0)
    }

    private fun createLabel(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun createSectionHeader(text: String) = createLabel(text, 11f, colorTextSecondary, true).apply {
        isAllCaps = false
        letterSpacing = 0.05f
        setPadding(0, 0, 0, dp(8))
    }

    private fun createStatusBadge() = TextView(this).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
            bottomMargin = dp(12)
        }
    }

    // Creates the clickable "Settings" row with the chevron
    private fun createSettingsRow(title: String, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(0xFF282836.toInt(), 8, 0, 0)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(createLabel(title, 14f, colorTextPrimary).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(createLabel(">", 16f, colorTextSecondary, true))
        return row
    }

    // Wraps the spinner to look like a proper dropdown field
    private fun createStyledSpinner(labels: List<String>, savedCode: String?, fullList: List<Pair<String, String>>, onSelect: (String) -> Unit): LinearLayout {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(0xFF282836.toInt(), 8, 0, 0)
            setPadding(dp(4), dp(2), dp(12), dp(2))
        }
        val spinner = Spinner(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
            val savedIdx = fullList.indexOfFirst { it.first == savedCode }.coerceAtLeast(0)
            setSelection(savedIdx)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(colorTextPrimary) // Force text color in spinner
                    onSelect(fullList[pos].first)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        wrapper.addView(spinner)
        wrapper.addView(createLabel("v", 12f, colorTextSecondary, true)) // Fake dropdown arrow
        return wrapper
    }

    private fun refreshPermissionStatus() {
        val a11y = SubtitleAccessibilityService.instance != null
        val overlay = Settings.canDrawOverlays(this)

        tvA11yStatus.text = if (a11y) "✓ Granted" else "✕ Not granted"
        tvA11yStatus.setTextColor(if (a11y) colorGreen else 0xFFE53935.toInt())
        btnA11yRow.visibility = if (a11y) View.GONE else View.VISIBLE

        tvOverlayStatus.text = if (overlay) "✓ Granted" else "✕ Not granted"
        tvOverlayStatus.setTextColor(if (overlay) colorGreen else 0xFFE53935.toInt())
        btnOverlayRow.visibility = if (overlay) View.GONE else View.VISIBLE

        readyCard.visibility = if (a11y && overlay) View.VISIBLE else View.GONE
    }

    private fun notifyChanged() {
        SubtitleAccessibilityService.instance?.forceHide()
    }

    private fun spacer(dpH: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(dpH))
    }

    private fun roundedBg(fill: Int, radius: Int, strokeColor: Int, strokeW: Int) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (strokeW > 0) setStroke(dp(strokeW), strokeColor)
        }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}