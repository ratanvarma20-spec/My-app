package com.example.vplayer
import android.content.Context
import android.content.Intent
import android.net.Uri
object PlaybackLauncher {
    private const val PREFS = "orbit_settings"
    private const val KEY_ENGINE = "playback_engine"
    const val ENGINE_MEDIA3 = "media3"
    const val ENGINE_VLC = "vlc"
    fun engine(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ENGINE, ENGINE_MEDIA3) ?: ENGINE_MEDIA3
    fun setEngine(context: Context, engine: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ENGINE, engine).apply() }
    fun toggleEngine(context: Context): String {
        val next = if (engine(context) == ENGINE_MEDIA3) ENGINE_VLC else ENGINE_MEDIA3
        setEngine(context, next)
        return next
    }
    fun play(context: Context, uri: Uri) {
        val target = if (engine(context) == ENGINE_VLC) VlcPlayerActivity::class.java else PlayerActivity::class.java
        context.startActivity(Intent(context, target).apply { data = uri; addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
    }
}
