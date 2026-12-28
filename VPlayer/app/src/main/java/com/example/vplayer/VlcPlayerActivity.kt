package com.example.vplayer

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

class VlcPlayerActivity : AppCompatActivity() {
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var videoLayout: VLCVideoLayout
    private lateinit var titleView: TextView
    private lateinit var playButton: Button
    private lateinit var seekBar: SeekBar
    private lateinit var timeView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var userSeeking = false
    private var subtitleDelayUs = 0L
    private var speedIndex = 0
    private val speeds = floatArrayOf(1f, 1.25f, 1.5f, 2f, 0.75f)

    private val subtitlePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = runCatching { mediaPlayer?.addSlave(IMedia.Slave.Type.Subtitle, uri, true) ?: false }.getOrDefault(false)
            Toast.makeText(this, if (ok) "Subtitle added" else "Could not add subtitle", Toast.LENGTH_SHORT).show()
        }
    }

    private val progressTask = object : Runnable {
        override fun run() {
            val mp = mediaPlayer ?: return
            val length = mp.length
            val time = mp.time.coerceAtLeast(0)
            if (length > 0 && !userSeeking) seekBar.progress = ((time.toDouble() / length) * seekBar.max).toInt()
            timeView.text = "${format(time)} / ${format(length.coerceAtLeast(0))}"
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        intent.data?.lastPathSegment?.let { titleView.text = it }
    }

    override fun onStart() {
        super.onStart()
        startVlc()
    }

    override fun onStop() {
        handler.removeCallbacks(progressTask)
        releaseVlc()
        super.onStop()
    }

    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(0xff081321.toInt()) }
        videoLayout = VLCVideoLayout(this)
        root.addView(videoLayout, FrameLayout.LayoutParams(-1, -1))
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xb0081321.toInt())
        }
        top.addView(Button(this).apply { text = "‹"; setOnClickListener { finish() } })
        titleView = TextView(this).apply {
            text = "Orbit • VLC engine"; setTextColor(-1); textSize = 14f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        top.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(Button(this).apply { text = "Audio"; setOnClickListener { showTracks(audio = true) } })
        top.addView(Button(this).apply { text = "CC"; setOnClickListener { showTracks(audio = false) } })
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(14))
            setBackgroundColor(0xb0081321.toInt())
        }
        val seekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        timeView = TextView(this).apply { text = "00:00 / 00:00"; setTextColor(-1); textSize = 11f }
        seekRow.addView(timeView)
        seekBar = SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(seekBar: SeekBar?) { userSeeking = true }
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val mp = mediaPlayer ?: return
                    val length = mp.length
                    if (length > 0) mp.time = (length * (this@VlcPlayerActivity.seekBar.progress / 1000f)).toLong()
                    userSeeking = false
                }
            })
        }
        seekRow.addView(seekBar, LinearLayout.LayoutParams(0, dp(42), 1f))
        bottom.addView(seekRow)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        playButton = Button(this).apply { text = "Pause"; setOnClickListener { togglePlay() } }
        controls.addView(playButton)
        controls.addView(Button(this).apply { text = "Subtitle file"; setOnClickListener {
            subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/*", "application/octet-stream"))
        } })
        controls.addView(Button(this).apply { text = "Subtitle sync"; setOnClickListener { adjustSubtitleDelay() } })
        controls.addView(Button(this).apply { text = "Speed"; setOnClickListener { cycleSpeed() } })
        bottom.addView(controls)
        root.addView(bottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
    }

    private fun startVlc() {
        val uri = intent.data ?: run { finish(); return }
        if (mediaPlayer != null) return
        try {
            val options = arrayListOf("--network-caching=1500", "--http-reconnect", "--no-drop-late-frames")
            val vlc = LibVLC(this, options)
            val mp = MediaPlayer(vlc)
            libVlc = vlc
            mediaPlayer = mp
            mp.attachViews(videoLayout, null, true, false)
            mp.setEventListener(MediaPlayer.EventListener { event ->
                if (event.type == MediaPlayer.Event.EncounteredError) runOnUiThread {
                    Toast.makeText(this, "VLC could not decode this media", Toast.LENGTH_LONG).show()
                }
                if (event.type == MediaPlayer.Event.Playing || event.type == MediaPlayer.Event.Paused) runOnUiThread {
                    playButton.text = if (mp.isPlaying) "Pause" else "Play"
                }
            })
            val media = Media(vlc, uri)
            media.addOption(":network-caching=1500")
            mp.media = media
            media.release()
            mp.play()
            handler.post(progressTask)
        } catch (error: Exception) {
            Toast.makeText(this, "Could not start VLC: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun togglePlay() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) mp.pause() else mp.play()
        playButton.text = if (mp.isPlaying) "Pause" else "Play"
    }

    private fun showTracks(audio: Boolean) {
        val mp = mediaPlayer ?: return
        val tracks = if (audio) mp.audioTracks else mp.spuTracks
        if (tracks.isNullOrEmpty()) {
            Toast.makeText(this, if (audio) "No audio tracks found" else "No subtitles found", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = tracks.map { it.name ?: "Track ${it.id}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle(if (audio) "Audio tracks" else "Subtitle tracks")
            .setItems(labels) { _, which ->
                if (audio) mp.setAudioTrack(tracks[which].id) else mp.setSpuTrack(tracks[which].id)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun adjustSubtitleDelay() {
        val choices = arrayOf("−0.5 s", "−0.25 s", "0 s", "+0.25 s", "+0.5 s")
        AlertDialog.Builder(this).setTitle("Subtitle synchronization")
            .setItems(choices) { _, which ->
                subtitleDelayUs = (which - 2) * 250_000L
                mediaPlayer?.setSpuDelay(subtitleDelayUs)
            }.show()
    }

    private fun cycleSpeed() {
        speedIndex = (speedIndex + 1) % speeds.size
        mediaPlayer?.setRate(speeds[speedIndex])
        Toast.makeText(this, "Playback ${speeds[speedIndex]}×", Toast.LENGTH_SHORT).show()
    }

    private fun releaseVlc() {
        mediaPlayer?.let { mp ->
            runCatching { mp.setEventListener(null); mp.stop(); mp.detachViews(); mp.release() }
        }
        mediaPlayer = null
        libVlc?.release()
        libVlc = null
    }

    private fun format(ms: Long): String {
        val sec = ms / 1000
        return "%02d:%02d".format(sec / 60, sec % 60)
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
