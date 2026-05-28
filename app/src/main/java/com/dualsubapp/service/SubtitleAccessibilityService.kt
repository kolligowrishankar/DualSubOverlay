package com.dualsubapp.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dualsubapp.overlay.OverlayManager

class SubtitleAccessibilityService : AccessibilityService() {

    companion object {
        var instance: SubtitleAccessibilityService? = null
            private set

        val WHITELISTED = setOf(
            "com.netflix.mediaclient",
            "com.amazon.avod.thirdpartyclient",
            "com.amazon.amazonvideo.livingroom",
            "com.google.android.youtube",
            "com.google.android.youtube.tv",
            "com.disney.disneyplus",
            "com.hbo.hbomax",
            "com.apple.atve.androidtv.appletv",
            "in.startv.hotstar",
            "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro",
            "org.videolan.vlc"
        )

        private const val MIN_LEN = 2
        private const val MAX_LEN = 280
    }

    private lateinit var prefs: SharedPreferences
    private var overlayManager: OverlayManager? = null
    private var lastText = ""
    private val timecodeRegex = Regex("""\b\d{1,2}:\d{2}(:\d{2})?\b""")

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = getSharedPreferences(OverlayManager.PREFS_NAME, MODE_PRIVATE)
        overlayManager = OverlayManager(applicationContext)
        startForegroundService(Intent(this, OverlayForegroundService::class.java))
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        overlayManager?.destroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return

        if (!prefs.getBoolean(OverlayManager.KEY_ENABLED, true)) {
            forceHide()
            return
        }

        val root = rootInActiveWindow
        val currentActivePackage = root?.packageName?.toString() ?: event.packageName?.toString() ?: ""

        if (currentActivePackage !in WHITELISTED) {
            forceHide()
            root?.recycle()
            return
        }

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            root?.recycle()
            return
        }

        // Split the logic: Brute-force for Netflix, Hybrid for YouTube/MX Player
        val sub = if (currentActivePackage == "com.netflix.mediaclient") {
            readNetflixAggressive(root)
        } else {
            readHybrid(root)
        }
        
        root?.recycle()

        val text = sub?.trim() ?: ""
        if (text == lastText) return
        lastText = text
        
        if (text.isEmpty()) overlayManager?.hide() else overlayManager?.show(text)
    }

    // BRUTE FORCE NETFLIX SCRAPER
    private fun readNetflixAggressive(root: AccessibilityNodeInfo?): String? {
        val hits = mutableListOf<String>()
        val screenHeight = resources.displayMetrics.heightPixels

        fun walk(n: AccessibilityNodeInfo?, depth: Int = 0) {
            if (n == null || depth > 30) return

            // Scrape EVERY possible text property aggressively
            val txt = n.text?.toString()?.trim() ?: 
                      n.contentDescription?.toString()?.trim() ?: 
                      n.tooltipText?.toString()?.trim() ?: ""

            if (txt.length in MIN_LEN..MAX_LEN) {
                val lTxt = txt.lowercase()
                
                // Aggressively ignore all known Netflix UI text
                val isJunk = timecodeRegex.matches(txt) || 
                             lTxt.contains("speed") || 
                             lTxt.contains("audio") || 
                             lTxt.contains("subtitles") ||
                             lTxt == "clip" ||
                             lTxt.contains("episodes") ||
                             lTxt.contains("skip") ||
                             lTxt.contains("next")

                if (!isJunk) {
                    val bounds = Rect()
                    n.getBoundsInScreen(bounds)
                    // If it's text, not junk, and in the bottom 50% of the screen, grab it
                    if (bounds.top > screenHeight * 0.50f) {
                        hits += txt
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        
        walk(root)
        // Return the absolute longest text string found at the bottom of the screen
        return hits.maxByOrNull { it.length }
    }

    // ORIGINAL HYBRID FOR YOUTUBE & MX PLAYER
    private fun readHybrid(root: AccessibilityNodeInfo?): String? {
        val idHits = mutableListOf<String>()
        val positionalHits = mutableListOf<String>()
        val screenHeight = resources.displayMetrics.heightPixels

        fun walk(n: AccessibilityNodeInfo?, depth: Int = 0) {
            if (n == null || depth > 20) return

            val className = n.className?.toString() ?: ""
            if (className.contains("SeekBar") || className.contains("ProgressBar")) {
                for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
                return
            }

            val txt = n.text?.toString()?.trim() ?: n.contentDescription?.toString()?.trim() ?: ""
            val id = n.viewIdResourceName?.lowercase() ?: ""

            if (txt.length in MIN_LEN..MAX_LEN) {
                val lTxt = txt.lowercase()
                val isYouTubeProgressBar = lTxt.contains("minutes") && lTxt.contains("seconds")
                val isJunk = timecodeRegex.matches(txt) || 
                             lTxt.startsWith("speed") || 
                             lTxt.contains("audio") || 
                             lTxt == "clip" || 
                             isYouTubeProgressBar

                if (!isJunk && !n.isClickable) {
                    val bounds = Rect()
                    n.getBoundsInScreen(bounds)

                    val isSubId = id.contains("subtitle") || id.contains("caption") || 
                                  id.contains("timedtext") || id.contains("nfx_player_sub") || 
                                  id.contains("sub_text")

                    if (isSubId) {
                        idHits += txt
                    } else if (bounds.top > screenHeight * 0.50f) {
                        positionalHits += txt
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        
        walk(root)
        return idHits.maxByOrNull { it.length } ?: positionalHits.maxByOrNull { it.length }
    }

    fun forceHide() {
        lastText = ""
        overlayManager?.hide()
    }
}