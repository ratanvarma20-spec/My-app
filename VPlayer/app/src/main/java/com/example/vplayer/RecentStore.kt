package com.example.vplayer

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class RecentItem(val uri: String, val title: String, val playedAt: Long)

object RecentStore {
    private const val PREFS = "orbit_library"
    private const val KEY_RECENTS = "recent_items"
    private const val MAX_ITEMS = 30

    fun add(context: Context, uri: Uri, title: String) {
        val items = get(context).filterNot { it.uri == uri.toString() }.toMutableList()
        items.add(0, RecentItem(uri.toString(), title.ifBlank { "Untitled media" }, System.currentTimeMillis()))
        save(context, items.take(MAX_ITEMS))
    }

    fun get(context: Context): List<RecentItem> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENTS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                val uri = item.optString("uri")
                if (uri.isBlank()) null else RecentItem(uri, item.optString("title", "Untitled media"), item.optLong("playedAt"))
            }.sortedByDescending { it.playedAt }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_RECENTS).apply()
    }

    private fun save(context: Context, items: List<RecentItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("uri", item.uri).put("title", item.title).put("playedAt", item.playedAt))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_RECENTS, array.toString()).apply()
    }
}