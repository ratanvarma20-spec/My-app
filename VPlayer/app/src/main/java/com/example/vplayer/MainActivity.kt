package com.example.vplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) play(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = getColor(R.color.orbit_background)
        window.navigationBarColor = getColor(R.color.orbit_background)

        urlInput = findViewById(R.id.url_input)

        findViewById<Button>(R.id.btn_play_url).setOnClickListener {
            playEnteredUrl()
        }

        findViewById<Button>(R.id.btn_pick_file).setOnClickListener {
            filePicker.launch(arrayOf("video/*", "audio/*", "application/octet-stream"))
        }

        findViewById<Button>(R.id.btn_sample_mp4).setOnClickListener {
            play(Uri.parse(SAMPLE_MP4))
        }

        findViewById<Button>(R.id.btn_sample_hls).setOnClickListener {
            play(Uri.parse(SAMPLE_HLS))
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
        startActivity(
            Intent(this, PlayerActivity::class.java).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
    }

    private companion object {
        const val SAMPLE_MP4 =
            "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"
        const val SAMPLE_HLS =
            "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/bipbop_4x3_variant.m3u8"
    }
}
