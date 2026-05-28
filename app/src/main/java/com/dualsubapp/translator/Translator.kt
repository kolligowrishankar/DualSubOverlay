package com.dualsubapp.translator

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class Translator {
    companion object {
        private const val TAG = "DualSubTrans"
        private const val BASE = "https://translate.googleapis.com/translate_a/single"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"
    }

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun translate(text: String, sl: String = "auto", tl: String = "en"): String =
        withContext(Dispatchers.IO) {
            if (text.isBlank() || sl == tl) return@withContext text
            val key = "$sl|$tl|$text"
            cache[key]?.let { return@withContext it }
            try {
                val encoded = URLEncoder.encode(text, "UTF-8")
                val url = "$BASE?client=gtx&sl=$sl&tl=$tl&dt=t&q=$encoded"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", UA)
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode != 200) return@withContext text
                val raw = conn.inputStream.bufferedReader().readText()
                conn.disconnect()
                val arr = JSONArray(raw).getJSONArray(0)
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    sb.append(arr.optJSONArray(i)?.optString(0) ?: "")
                }
                val result = sb.toString().ifEmpty { text }
                cache[key] = result
                result
            } catch (e: Exception) {
                Log.w(TAG, "Translation failed: ${e.message}")
                text
            }
        }

    fun clearCache() = cache.clear()
}
