package com.example.rightplayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder

class MusicService : Service() {

    private var player: MediaPlayer? = null
    private var volume = 0.6f
    private var pan = 1.0f
    private val binder = LocalBinder()

    var songs: List<Song> = emptyList()
    var index = -1
    var onSongChanged: (() -> Unit)? = null

    inner class LocalBinder : Binder() {
        fun getService(): MusicService = this@MusicService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Music", NotificationManager.IMPORTANCE_LOW)
        )
        showNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> togglePause()
            ACTION_NEXT -> next()
            ACTION_PREV -> prev()
        }
        return START_NOT_STICKY
    }

    private fun actionIntent(action: String, code: Int): PendingIntent {
        val i = Intent(this, MusicService::class.java).setAction(action)
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun showNotification() {
        val title = if (index in songs.indices) songs[index].title else "RightPlayer"
        val playing = player?.isPlaying == true
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle(title)
            .setContentText(if (playing) "Playing" else "Paused")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(Notification.Action.Builder(null, "Prev", actionIntent(ACTION_PREV, 1)).build())
            .addAction(Notification.Action.Builder(null, if (playing) "Pause" else "Play", actionIntent(ACTION_TOGGLE, 2)).build())
            .addAction(Notification.Action.Builder(null, "Next", actionIntent(ACTION_NEXT, 3)).build())
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification)
        }
    }

    fun playAt(i: Int) {
        if (songs.isEmpty()) return
        index = ((i % songs.size) + songs.size) % songs.size
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(applicationContext, songs[index].uri)
            prepare()
            setOnCompletionListener { next() }
            start()
        }
        applyVolumes()
        showNotification()
        onSongChanged?.invoke()
    }

    fun next() = playAt(index + 1)
    fun prev() = playAt(index - 1)

    fun togglePause() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.start()
        showNotification()
    }

    fun setVolume(v: Float) {
        volume = v
        applyVolumes()
    }

    // pan: 0 = left only, 0.5 = both, 1 = right only
    fun setPan(p: Float) {
        pan = p
        applyVolumes()
    }

    private fun applyVolumes() {
        val left = if (pan <= 0.5f) 1f else (1f - pan) * 2f
        val right = if (pan >= 0.5f) 1f else pan * 2f
        player?.setVolume(left * volume, right * volume)
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "right_player"
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_NEXT = "next"
        const val ACTION_PREV = "prev"
    }
}

data class Song(val title: String, val uri: Uri)
