package com.example.vplayer

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.math.abs

/** Touch gestures for quick seeking and controller visibility. */
@UnstableApi
class PlayerGestureController(
    context: Context,
    private val playerView: PlayerView,
    private val feedback: TextView,
    private val playerProvider: () -> Player?
) {
    private companion object {
        const val SEEK_STEP_MS = 10_000L
        const val SCRUB_FULL_WIDTH_MS = 120_000L
        const val CHAIN_WINDOW_MS = 800L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val hideFeedback = Runnable { feedback.visibility = View.GONE }
    private var tapSeekTotalMs = 0L
    private var lastTapSeekAt = 0L
    private var scrubbing = false
    private var scrubStartMs = 0L
    private var scrubTargetMs = 0L

    private val detector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (SystemClock.uptimeMillis() - lastTapSeekAt < CHAIN_WINDOW_MS) {
                    seekByTap(e.x)
                    return true
                }
                return false
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (SystemClock.uptimeMillis() - lastTapSeekAt < CHAIN_WINDOW_MS) return true
                if (playerView.isControllerFullyVisible) playerView.hideController()
                else playerView.showController()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                seekByTap(e.x)
                return true
            }

            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float
            ): Boolean {
                val activePlayer = playerProvider() ?: return false
                if (e1 == null ||
                    !activePlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                ) return false

                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (!scrubbing) {
                    if (abs(dx) < abs(dy)) return false
                    scrubbing = true
                    scrubStartMs = activePlayer.currentPosition
                }

                val deltaMs = (dx / playerView.width * SCRUB_FULL_WIDTH_MS).toLong()
                scrubTargetMs = clamp(activePlayer, scrubStartMs + deltaMs)
                val sign = if (deltaMs >= 0) "+" else "−"
                show("$sign${abs(deltaMs) / 1000}s   ${format(scrubTargetMs)}", 60_000)
                return true
            }
        }
    ).apply { setIsLongpressEnabled(false) }

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        playerView.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> finishScrub(commit = true)
                MotionEvent.ACTION_CANCEL -> finishScrub(commit = false)
            }
            true
        }
    }

    fun detach() {
        playerView.setOnTouchListener(null)
        handler.removeCallbacksAndMessages(null)
    }

    private fun seekByTap(x: Float) {
        val activePlayer = playerProvider() ?: return
        if (!activePlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) return
        val forward = x > playerView.width / 2f
        val delta = if (forward) SEEK_STEP_MS else -SEEK_STEP_MS
        val now = SystemClock.uptimeMillis()
        val sameDirection = (tapSeekTotalMs > 0) == forward
        tapSeekTotalMs = if (now - lastTapSeekAt < CHAIN_WINDOW_MS && sameDirection) {
            tapSeekTotalMs + delta
        } else delta
        lastTapSeekAt = now
        activePlayer.seekTo(clamp(activePlayer, activePlayer.currentPosition + delta))
        val seconds = abs(tapSeekTotalMs) / 1000
        show(if (forward) "$seconds s  ▶▶" else "◀◀  $seconds s", 700)
    }

    private fun finishScrub(commit: Boolean) {
        if (!scrubbing) return
        scrubbing = false
        if (commit) playerProvider()?.seekTo(scrubTargetMs)
        handler.removeCallbacks(hideFeedback)
        handler.postDelayed(hideFeedback, 400)
    }

    private fun clamp(player: Player, positionMs: Long): Long {
        val duration = player.duration
        return if (duration == C.TIME_UNSET) positionMs.coerceAtLeast(0)
        else positionMs.coerceIn(0, duration)
    }

    private fun show(message: String, hideAfterMs: Long) {
        feedback.text = message
        feedback.visibility = View.VISIBLE
        handler.removeCallbacks(hideFeedback)
        handler.postDelayed(hideFeedback, hideAfterMs)
    }

    private fun format(milliseconds: Long): String {
        val totalSeconds = milliseconds / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
        else "%02d:%02d".format(minutes, seconds)
    }
}
