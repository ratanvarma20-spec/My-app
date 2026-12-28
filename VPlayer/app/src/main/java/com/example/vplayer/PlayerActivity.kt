package com.example.vplayer

import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

@UnstableApi
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var gestures: PlayerGestureController
    private var resumePositionMs = C.TIME_UNSET
    private var resumePlayWhenReady = true
    private var retries = 0

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) retries = 0
        }

        override fun onPlayerError(error: PlaybackException) {
            val currentPlayer = player ?: return
            when {
                error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                    currentPlayer.seekToDefaultPosition()
                    currentPlayer.prepare()
                }
                error.errorCode in 2000..2999 && retries < MAX_NETWORK_RETRIES -> {
                    retries++
                    currentPlayer.prepare()
                }
                else -> Toast.makeText(
                    this@PlayerActivity,
                    getString(R.string.playback_error, error.errorCodeName),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enterImmersiveMode()
        playerView = findViewById(R.id.player_view)
        gestures = PlayerGestureController(
            this, playerView, findViewById<TextView>(R.id.feedback)
        ) { player }
        gestures.attach()
        savedInstanceState?.let {
            resumePositionMs = it.getLong(KEY_POSITION, C.TIME_UNSET)
            resumePlayWhenReady = it.getBoolean(KEY_PLAY, true)
        }
        if (intent.data == null) finish()
    }

    override fun onStart() {
        super.onStart()
        initPlayer()
    }

    override fun onStop() {
        releasePlayer()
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
        super.onSaveInstanceState(outState)
    }

    private fun initPlayer() {
        val uri = intent.data ?: return
        if (player != null) return
        val exo = PlayerFactory.create(this)
        player = exo
        exo.addListener(listener)
        playerView.player = exo
        exo.setMediaItem(MediaItem.fromUri(uri), resumePositionMs)
        exo.playWhenReady = resumePlayWhenReady
        exo.prepare()
    }

    private fun releasePlayer() {
        val currentPlayer = player ?: return
        captureState(currentPlayer)
        currentPlayer.removeListener(listener)
        playerView.player = null
        player = null
        currentPlayer.release()
    }

    private fun captureState(p: ExoPlayer) {
        resumePositionMs = if (p.isCurrentMediaItemLive) C.TIME_UNSET else p.currentPosition
        resumePlayWhenReady = p.playWhenReady
    }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private companion object {
        const val KEY_POSITION = "position"
        const val KEY_PLAY = "play_when_ready"
        const val MAX_NETWORK_RETRIES = 3
    }
}
