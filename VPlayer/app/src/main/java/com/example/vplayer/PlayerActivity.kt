package com.example.vplayer

import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

@UnstableApi
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var gestures: PlayerGestureController
    private lateinit var speedButton: Button
    private var resumePositionMs = C.TIME_UNSET
    private var resumePlayWhenReady = true
    private var retries = 0
    private var resizeMode = 0
    private var recordedCurrentItem = false

    private val subtitlePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addExternalSubtitle(uri)
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                retries = 0
                if (!recordedCurrentItem) {
                    intent.data?.let { uri ->
                        val title = player?.mediaMetadata?.title?.toString()
                            ?: uri.lastPathSegment ?: getString(R.string.app_name)
                        RecentStore.add(this@PlayerActivity, uri, title)
                    }
                    recordedCurrentItem = true
                }
            }
        }
        override fun onMediaMetadataChanged(metadata: androidx.media3.common.MediaMetadata) {
            findViewById<TextView>(R.id.player_title).text =
                metadata.title ?: intent.data?.lastPathSegment ?: getString(R.string.app_name)
        }
        override fun onPlaybackParametersChanged(parameters: androidx.media3.common.PlaybackParameters) {
            speedButton.text = "%.2g×".format(parameters.speed)
        }
        override fun onPlayerError(error: PlaybackException) {
            val p = player ?: return
            when {
                error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                    p.seekToDefaultPosition()
                    p.prepare()
                }
                error.errorCode in 2000..2999 && retries < 3 -> {
                    retries++
                    p.prepare()
                }
                else -> Toast.makeText(this@PlayerActivity,
                    getString(R.string.playback_error, error.errorCodeName), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        playerView = findViewById(R.id.player_view)
        speedButton = findViewById(R.id.btn_speed)
        gestures = PlayerGestureController(this, playerView, findViewById(R.id.feedback)) { player }
        gestures.attach()
        findViewById<Button>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_audio).setOnClickListener { showTrackPicker(C.TRACK_TYPE_AUDIO) }
        findViewById<Button>(R.id.btn_subtitles).setOnClickListener { showTrackPicker(C.TRACK_TYPE_TEXT) }
        findViewById<Button>(R.id.btn_external_subtitle).setOnClickListener {
            subtitlePicker.launch(arrayOf("application/x-subrip", "text/*", "application/octet-stream"))
        }
        speedButton.setOnClickListener { showSpeedPicker() }
        findViewById<Button>(R.id.btn_fit).setOnClickListener { cycleResizeMode() }
        savedInstanceState?.let {
            resumePositionMs = it.getLong(KEY_POSITION, C.TIME_UNSET)
            resumePlayWhenReady = it.getBoolean(KEY_PLAY, true)
            resizeMode = it.getInt(KEY_RESIZE, 0)
        }
        if (intent.data == null) finish()
    }

    override fun onStart() { super.onStart(); initPlayer() }
    override fun onStop() { releasePlayer(); super.onStop() }
    override fun onDestroy() { gestures.detach(); super.onDestroy() }

    override fun onSaveInstanceState(outState: Bundle) {
        player?.let(::captureState)
        outState.putLong(KEY_POSITION, resumePositionMs)
        outState.putBoolean(KEY_PLAY, resumePlayWhenReady)
        outState.putInt(KEY_RESIZE, resizeMode)
        super.onSaveInstanceState(outState)
    }

    private fun initPlayer() {
        val uri = intent.data ?: return
        if (player != null) return
        val p = PlayerFactory.create(this)
        player = p
        p.addListener(listener)
        playerView.player = p
        applyResizeMode()
        recordedCurrentItem = false
        p.setMediaItem(MediaItem.fromUri(uri), resumePositionMs)
        p.playWhenReady = resumePlayWhenReady
        p.prepare()
    }

    private fun releasePlayer() {
        val p = player ?: return
        captureState(p)
        p.removeListener(listener)
        playerView.player = null
        player = null
        p.release()
    }

    private fun captureState(p: ExoPlayer) {
        resumePositionMs = if (p.isCurrentMediaItemLive) C.TIME_UNSET else p.currentPosition
        resumePlayWhenReady = p.playWhenReady
    }

    private fun showTrackPicker(type: Int) {
        val p = player ?: return
        val labels = mutableListOf(if (type == C.TRACK_TYPE_AUDIO) "Auto / default" else "Subtitles off")
        val actions = mutableListOf<() -> Unit>({
            val b = p.trackSelectionParameters.buildUpon()
            b.clearOverridesOfType(type)
            b.setTrackTypeDisabled(type, type == C.TRACK_TYPE_TEXT)
            p.trackSelectionParameters = b.build()
        })
        p.currentTracks.groups.filter { it.type == type }.forEach { group ->
            for (i in 0 until group.length) {
                val f = group.getTrackFormat(i)
                val lang = f.language?.takeIf { it.isNotBlank() } ?: "Unknown language"
                labels += f.label?.takeIf { it.isNotBlank() } ?: lang
                actions += {
                    val b = p.trackSelectionParameters.buildUpon()
                    b.clearOverridesOfType(type)
                    b.setTrackTypeDisabled(type, false)
                    b.addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                    p.trackSelectionParameters = b.build()
                }
            }
        }
        AlertDialog.Builder(this)
            .setTitle(if (type == C.TRACK_TYPE_AUDIO) "Audio track" else "Subtitles")
            .setItems(labels.toTypedArray()) { _, which -> actions[which].invoke() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun addExternalSubtitle(uri: Uri) {
        val p = player ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) { }
        val mime = contentResolver.getType(uri)
            ?: if (uri.lastPathSegment?.endsWith(".vtt", true) == true) MimeTypes.TEXT_VTT
            else MimeTypes.APPLICATION_SUBRIP
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime).setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        val item = p.currentMediaItem ?: return
        val position = p.currentPosition
        val playing = p.playWhenReady
        val updated = item.buildUpon().setSubtitleConfigurations(
            item.localConfiguration?.subtitleConfigurations.orEmpty() + subtitle
        ).build()
        p.setMediaItem(updated, position)
        p.playWhenReady = playing
        p.prepare()
    }

    private fun showSpeedPicker() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val labels = speeds.map { "%.2g×".format(it) }.toTypedArray()
        val selected = speeds.indices.minByOrNull {
            kotlin.math.abs(speeds[it] - (player?.playbackParameters?.speed ?: 1f))
        } ?: 2
        AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                player?.setPlaybackSpeed(speeds[which]); dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun cycleResizeMode() {
        resizeMode = (resizeMode + 1) % 3
        applyResizeMode()
    }

    private fun applyResizeMode() {
        playerView.resizeMode = when (resizeMode) {
            1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        findViewById<Button>(R.id.btn_fit).text = when (resizeMode) {
            1 -> "Zoom"
            2 -> "Stretch"
            else -> "Fit"
        }
    }

    private companion object {
        const val KEY_POSITION = "position"
        const val KEY_PLAY = "play_when_ready"
        const val KEY_RESIZE = "resize_mode"
    }
}
