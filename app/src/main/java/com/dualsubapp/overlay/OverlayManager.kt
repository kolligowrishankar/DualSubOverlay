package com.dualsubapp.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.dualsubapp.translator.Translator
import kotlinx.coroutines.*

class OverlayManager(private val context: Context) {

    companion object {
        private const val TAG = "DualSubOverlay"
        const val PREFS_NAME   = "dualsub_prefs"
        const val KEY_SOURCE   = "source_lang"
        const val KEY_TARGET   = "target_lang"
        const val KEY_FONT     = "font_size"
        const val KEY_OPACITY  = "opacity"
        const val KEY_Y_POS    = "y_position"
        const val KEY_ENABLED  = "enabled"
    }

    private val wm      = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val translator = Translator()
    private val scope   = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var container: LinearLayout? = null
    private var originalTv: TextView?    = null
    private var translatedTv: TextView?  = null
    private var isAttached = false
    private var lastOriginal = ""
    private var translateJob: Job? = null
    private var wmlp: WindowManager.LayoutParams? = null

    private val sourceLang get() = prefs.getString(KEY_SOURCE, "auto") ?: "auto"
    private val targetLang get() = prefs.getString(KEY_TARGET, "en")   ?: "en"
    private val fontSize   get() = prefs.getInt(KEY_FONT, 20)
    private val opacity    get() = prefs.getFloat(KEY_OPACITY, 0.85f)
    private val yPosition  get() = prefs.getInt(KEY_Y_POS, -1)

    fun show(original: String) {
        if (!prefs.getBoolean(KEY_ENABLED, true)) return
        if (original == lastOriginal) return
        lastOriginal = original

        if (container == null) handler.post { buildViews() }

        handler.post {
            originalTv?.text   = original
            translatedTv?.text = "…"
            if (!isAttached) attach()
        }

        translateJob?.cancel()
        translateJob = scope.launch {
            val result = try { translator.translate(original, sourceLang, targetLang) }
                         catch (_: Exception) { original }
            withContext(Dispatchers.Main) {
                if (lastOriginal == original) translatedTv?.text = result
            }
        }
    }

    fun hide() {
        lastOriginal = ""
        translateJob?.cancel()
        handler.post { detach() }
    }

    fun destroy() {
        hide()
        scope.cancel()
        container = null
    }

    fun onSettingsChanged() {
        translator.clearCache()
        val prev = lastOriginal
        handler.post {
            detach()
            container = null; originalTv = null; translatedTv = null
            wmlp = null
        }
        lastOriginal = ""
        if (prev.isNotEmpty()) show(prev)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildViews() {
        val bgAlpha = (opacity * 255).toInt().coerceIn(0, 255)
        val screenW = context.resources.displayMetrics.widthPixels

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.argb(bgAlpha, 0, 0, 0))
                cornerRadius = dp(10).toFloat()
            }
        }

        val origTv = TextView(context).apply {
            textSize      = fontSize.toFloat()
            setTextColor(Color.parseColor("#FFD700"))
            typeface      = Typeface.DEFAULT_BOLD
            gravity       = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines      = 2
            setShadowLayer(6f, 0f, 1f, Color.BLACK)
        }

        val transTv = TextView(context).apply {
            textSize      = fontSize * 0.85f
            setTextColor(Color.WHITE)
            gravity       = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines      = 2
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
            (layoutParams ?: LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = dp(3) }).let { layoutParams = it }
        }

        pill.addView(origTv)
        pill.addView(transTv)

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        outer.addView(pill)

        var touchStartY   = 0f
        var layoutStartY  = 0

        outer.setOnTouchListener { _, ev ->
            val lp = wmlp ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartY  = ev.rawY
                    layoutStartY = lp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy   = (ev.rawY - touchStartY).toInt()
                    lp.y     = layoutStartY + dy
                    wmlp     = lp
                    if (isAttached) try { wm.updateViewLayout(outer, lp) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt(KEY_Y_POS, lp.y).apply()
                    true
                }
                else -> false
            }
        }

        container    = outer
        originalTv   = origTv
        translatedTv = transTv
    }

    private fun attach() {
        val view = container ?: return
        if (isAttached) return

        val screenH = context.resources.displayMetrics.heightPixels
        val screenW = context.resources.displayMetrics.widthPixels
        val defaultY = (screenH * 0.72).toInt()
        val savedY   = yPosition.takeIf { it != -1 } ?: defaultY

        val lp = WindowManager.LayoutParams(
            (screenW * 0.90).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = savedY
        }
        wmlp = lp

        try {
            wm.addView(view, lp)
            isAttached = true
        } catch (e: Exception) {
            Log.e(TAG, "Attach failed: ${e.message}")
        }
    }

    private fun detach() {
        val view = container ?: return
        if (!isAttached) return
        try { wm.removeView(view) } catch (_: Exception) {}
        isAttached = false
    }

    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()
}