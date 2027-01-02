package com.example.vplayer
import android.content.Context
object FavoriteStore {
    private const val PREFS = "orbit_library"
    private const val KEY = "favorite_uris"
    fun all(context: Context): Set<String> = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet())?.toSet() ?: emptySet()
    fun contains(context: Context, uri: String): Boolean = all(context).contains(uri)
    fun toggle(context: Context, uri: String): Boolean {
        val next = all(context).toMutableSet()
        val added = if (next.remove(uri)) false else { next.add(uri); true }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, next).apply()
        return added
    }
}
