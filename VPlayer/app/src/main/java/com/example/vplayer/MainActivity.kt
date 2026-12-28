package com.example.vplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var urlInput: EditText
    private lateinit var recentContainer: LinearLayout

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) play(uri)
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.statusBarColor = getColor(R.color.orbit_background)
        window.navigationBarColor = getColor(R.color.orbit_background)
        urlInput = findViewById(R.id.url_input)
        recentContainer = findViewById(R.id.recent_container)
        findViewById<Button>(R.id.btn_play_url).setOnClickListener { playEnteredUrl() }
        findViewById<Button>(R.id.btn_pick_file).setOnClickListener {
            filePicker.launch(arrayOf("video/*", "audio/*", "application/octet-stream"))
        }
        findViewById<Button>(R.id.btn_sample_mp4).setOnClickListener { play(Uri.parse(SAMPLE_MP4)) }
        findViewById<Button>(R.id.btn_sample_hls).setOnClickListener { play(Uri.parse(SAMPLE_HLS)) }
        findViewById<Button>(R.id.btn_library).setOnClickListener { startActivity(Intent(this, MediaLibraryActivity::class.java)) }
        findViewById<Button>(R.id.btn_streams).setOnClickListener { startActivity(Intent(this, StreamManagerActivity::class.java)) }
        findViewById<Button>(R.id.btn_engine).setOnClickListener {
            val next = PlaybackLauncher.toggleEngine(this)
            updateEngineButton()
            Toast.makeText(this, if (next == PlaybackLauncher.ENGINE_VLC) "VLC compatibility engine selected" else "Media3 engine selected", Toast.LENGTH_SHORT).show()
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        findViewById<Button>(R.id.btn_clear_history).setOnClickListener {
            RecentStore.clear(this)
            renderRecentItems()
        }
        renderRecentItems()
        updateEngineButton()
    }

    override fun onResume() {
        super.onResume()
        if (::recentContainer.isInitialized) {
            renderRecentItems()
            updateEngineButton()
        }
    }

    private fun updateEngineButton() {
        findViewById<Button>(R.id.btn_engine).text =
            "Playback engine: " + if (PlaybackLauncher.engine(this) == PlaybackLauncher.ENGINE_VLC) "VLC" else "Media3"
    }

    private fun renderRecentItems() {
        recentContainer.removeAllViews()
        val items = RecentStore.get(this)
        findViewById<View>(R.id.recent_section).visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        items.take(8).forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(9), dp(8), dp(9))
                background = getDrawable(R.drawable.bg_button_secondary)
                isClickable = true
                isFocusable = true
                setOnClickListener { play(Uri.parse(item.uri)) }
            }
            val title = TextView(this).apply {
                text = item.title
                setTextColor(getColor(R.color.orbit_text))
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val action = TextView(this).apply {
                text = "PLAY  ›"
                setTextColor(getColor(R.color.orbit_teal))
                textSize = 11f
                setPadding(dp(12), dp(8), dp(8), dp(8))
            }
            row.addView(title)
            row.addView(action)
            recentContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }
    }

    private fun playEnteredUrl() {
        val raw = urlInput.text.toString().trim()
        if (raw.isEmpty()) {
            urlInput.error = getString(R.string.enter_stream_url)
            urlInput.requestFocus()
            return
        }
        val normalized = if (raw.contains("://")) raw else "https://$raw"
        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        if (uri == null || scheme !in setOf("http", "https", "rtsp") || uri.host.isNullOrBlank()) {
            Toast.makeText(this, R.string.invalid_stream_url, Toast.LENGTH_LONG).show()
            return
        }
        play(uri)
    }

    private fun play(uri: Uri) {
        PlaybackLauncher.play(this, uri)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val SAMPLE_MP4 = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"
        const val SAMPLE_HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/bipbop_4x3_variant.m3u8"
    }
}