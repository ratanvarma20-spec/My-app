package com.example.vplayer

import android.content.ComponentName
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

@UnstableApi
class PlayerActivity : AppCompatActivity() {
    private var player: Player? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private lateinit var playerView: PlayerView
    private lateinit var gestures: PlayerGestureController
    private lateinit var speedButton: Button
    private var resumePositionMs = C.TIME_UNSET
    private var resumePlayWhenReady = true
    private var retries = 0
    private var resizeMode = 0
    private var recordedCurrentItem = false
    private var subtitleStyleIndex = 1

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
        findViewById<Button>(R.id.btn_subtitle_style).setOnClickListener { showSubtitleStylePicker() }
        findViewById<Button>(R.id.btn_external_subtitle).setOnClickListener {
            subtitlePicker.launch(arrayOf("application/x-subrip", "text/vtt", "text/*", "application/octet-stream"))
        }
        speedButton.setOnClickListener { showSpeedPicker() }
        findViewById<Button>(R.id.btn_fit).setOnClickListener { cycleResizeMode() }
        savedInstanceState?.let {
            resumePositionMs = it.getLong(KEY_POSITION, C.TIME_UNSET)
            resumePlayWhenReady = it.getBoolean(KEY_PLAY, true)
            resizeMode = it.getInt(KEY_RESIZE, 0)
            subtitleStyleIndex = it.getInt(KEY_SUBTITLE_STYLE, 1)
        }
        if (intent.data == null) finish()
    }

    override fun onStart() {
        super.onStart()
        connectController()
    }

    override fun onStop() {
        releaseController()
        super.onStop()
    }

    override fun onDestroy() {
        gestures.detach()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        player?.let(::captureState)
        outState.putLong(KEY_POSITION, resumePositionMs)
        outState.putBoolean(KEY_PLAY, resumePlayWhenReady)
        outState.putInt(KEY_RESIZE, resizeMode)
        outState.putInt(KEY_SUBTITLE_STYLE, subtitleStyleIndex)
        super.onSaveInstanceState(outState)
    }

    private fun connectController() {
        if (controllerFuture != null) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (isFinishing || isDestroyed) {
                MediaController.releaseFuture(future)
                return@addListener
            }
            player = controller
            controller.addListener(listener)
            playerView.player = controller
            applyResizeMode()
            val uri = intent.data ?: return@addListener
            val existingUri = controller.currentMediaItem?.localConfiguration?.uri
            if (existingUri != uri) {
                recordedCurrentItem = false
                controller.setMediaItem(MediaItem.fromUri(uri), resumePositionMs)
                controller.prepare()
                controller.playWhenReady = resumePlayWhenReady
            } else {
                recordedCurrentItem = true
            }
        }, MoreExecutors.directExecutor())
    }

    private fun releaseController() {
        val future = controllerFuture ?: return
        player?.let {
            captureState(it)
            it.removeListener(listener)
        }
        playerView.player = null
        player = null
        controllerFuture = null
        MediaController.releaseFuture(future)
    }

    private fun captureState(p: Player) {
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
                val language = f.language?.takeIf { it.isNotBlank() } ?: "Unknown language"
                labels += f.label?.takeIf { it.isNotBlank() } ?: language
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
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        if (extension in setOf("ass", "ssa")) {
            Toast.makeText(this, "ASS/SSA subtitles are available with the VLC engine. Switch engines on the home screen.", Toast.LENGTH_LONG).show()
            return
        }
        val mime = when {
            extension == "vtt" -> MimeTypes.TEXT_VTT
            extension == "srt" -> MimeTypes.APPLICATION_SUBRIP
            else -> contentResolver.getType(uri) ?: MimeTypes.APPLICATION_SUBRIP
        }
        try {
            contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) { }
        val p = player ?: return
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime).setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        val item = p.currentMediaItem ?: return
        val updated = item.buildUpon().setSubtitleConfigurations(
            item.localConfiguration?.subtitleConfigurations.orEmpty() + subtitle
        ).build()
        val position = p.currentPosition
        val playing = p.playWhenReady
        p.setMediaItem(updated, position)
        p.playWhenReady = playing
        p.prepare()
    }

    private fun showSubtitleStylePicker() {
        val options = arrayOf("Small · white", "Medium · soft teal", "Large · warm yellow")
        AlertDialog.Builder(this).setTitle("Subtitle appearance")
            .setSingleChoiceItems(options, subtitleStyleIndex) { dialog, which ->
                subtitleStyleIndex = which
                val (size, color) = when (which) {
                    0 -> 16f to Color.rgb(235, 240, 245)
                    2 -> 26f to Color.rgb(255, 226, 130)
                    else -> 21f to Color.rgb(190, 241, 235)
                }
                playerView.subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setStyle(CaptionStyleCompat(color, Color.TRANSPARENT, Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_OUTLINE, Color.BLACK, Typeface.DEFAULT))
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, size)
                }
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showSpeedPicker() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val labels = speeds.map { "%.2g×".format(it) }.toTypedArray()
        val selected = speeds.indices.minByOrNull {
            kotlin.math.abs(speeds[it] - (player?.playbackParameters?.speed ?: 1f))
        } ?: 2
        AlertDialog.Builder(this).setTitle("Playback speed")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                player?.setPlaybackSpeed(speeds[which])
                dialog.dismiss()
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
        const val KEY_SUBTITLE_STYLE = "subtitle_style"
    }
}
