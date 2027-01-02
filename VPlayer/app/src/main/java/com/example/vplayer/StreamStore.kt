package com.example.vplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedStream(val name: String, val url: String, val addedAt: Long = System.currentTimeMillis())

object StreamStore {
    private const val PREFS = "orbit_streams"
    private const val KEY = "saved_streams"

    fun all(context: Context): List<SavedStream> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return runCatching {
            val json = JSONArray(raw)
            (0 until json.length()).mapNotNull { i ->
                val item = json.optJSONObject(i) ?: return@mapNotNull null
                val url = item.optString("url")
                if (url.isBlank()) null else SavedStream(item.optString("name", url), url, item.optLong("addedAt"))
            }.sortedByDescending { it.addedAt }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, name: String, url: String) {
        val normalized = url.trim()
        if (normalized.isEmpty()) return
        val next = all(context).filterNot { it.url == normalized }.toMutableList()
        next.add(0, SavedStream(name.trim().ifBlank { normalized }, normalized))
        save(context, next)
    }

    fun remove(context: Context, url: String) = save(context, all(context).filterNot { it.url == url })

    fun addM3u(context: Context, contents: String): Int {
        var title: String? = null
        var added = 0
        contents.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            when {
                line.startsWith("#EXTINF", true) -> title = line.substringAfter(',', "").trim().ifBlank { "Live channel" }
                line.startsWith("#") -> Unit
                line.startsWith("http://", true) || line.startsWith("https://", true) || line.startsWith("rtsp://", true) -> {
                    add(context, title ?: line, line)
                    added++
                    title = null
                }
            }
        }
        return added
    }

    private fun save(context: Context, items: List<SavedStream>) {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("name", it.name).put("url", it.url).put("addedAt", it.addedAt)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}
