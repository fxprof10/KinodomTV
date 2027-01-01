package space.manus.kinodom

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var status: TextView
    private lateinit var view: PlayerView
    private var titleText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val url = intent.getStringExtra("url").orEmpty()
        titleText = intent.getStringExtra("title").orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF000000.toInt())
        view = PlayerView(this)
        view.useController = true
        view.controllerShowTimeoutMs = 4000
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        root.addView(view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        status = TextView(this).apply {
            text = titleText
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
            setPadding(28, 20, 28, 20)
            setBackgroundColor(0x88000000.toInt())
        }
        root.addView(status, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))
        setContentView(root)

        val exo = ExoPlayer.Builder(this).build()
        player = exo
        view.player = exo
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    jumpToLive()
                    return
                }
                status.text = "Плеер: ${error.errorCodeName}"
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val live = exo.isCurrentMediaItemLive
                    view.setShowRewindButton(!live)
                    view.setShowFastForwardButton(!live)
                    view.setShowPreviousButton(false)
                    view.setShowNextButton(false)
                    status.text = if (live) "$titleText · эфир" else titleText.ifBlank { "Воспроизведение" }
                }
                if (playbackState == Player.STATE_BUFFERING) status.text = "Буферизация…"
            }
        })
        val item = MediaItem.Builder()
            .setUri(url)
            .setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(3_000)
                    .build()
            )
            .build()
        exo.setMediaItem(item)
        exo.prepare()
        exo.playWhenReady = true
        view.requestFocus()
    }

    private fun jumpToLive() {
        val p = player ?: return
        p.seekToDefaultPosition()
        p.prepare()
        p.playWhenReady = true
        status.text = "Возврат к прямому эфиру"
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val p = player
        if (p != null) {
            val live = p.isCurrentMediaItemLive
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (p.isPlaying) p.pause() else p.play()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    if (live) jumpToLive()
                    else if (p.duration != C.TIME_UNSET) p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0))
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    if (live) jumpToLive()
                    else if (p.duration != C.TIME_UNSET) p.seekTo(p.currentPosition + 10_000)
                    return true
                }
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    finish()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
