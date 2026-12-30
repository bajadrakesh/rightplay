package com.example.rightplayer

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.MediaStore
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private var service: MusicService? = null
    private var bound = false
    private var songs: List<Song> = emptyList()
    private var startIndex = -1

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as MusicService.LocalBinder).getService()
            service = s
            s.songs = songs
            s.onSongChanged = { runOnUiThread { showTitle() } }
            if (startIndex >= 0) {
                s.playAt(startIndex)
                startIndex = -1
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)

            val perms = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= 33) {
                perms.add(Manifest.permission.READ_MEDIA_AUDIO)
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            val missing = perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) loadSongs() else requestPermissions(missing.toTypedArray(), 7)

            findViewById<Button>(R.id.playPauseButton)?.setOnClickListener { service?.togglePause() }
            findViewById<Button>(R.id.nextButton)?.setOnClickListener { service?.next() }
            findViewById<Button>(R.id.prevButton)?.setOnClickListener { service?.prev() }

            findViewById<SeekBar>(R.id.volumeBar)?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    service?.setVolume(value / 100f)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })

            findViewById<SeekBar>(R.id.panBar)?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    service?.setPan(value / 100f)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        } catch (e: Throwable) {
            val errorView = TextView(this)
            errorView.text = "Crash: ${e::class.java.simpleName}\n${e.message}"
            errorView.setPadding(32, 64, 32, 32)
            setContentView(errorView)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        loadSongs()
    }

    private fun loadSongs() {
        val list = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE)
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        try {
            contentResolver.query(collection, projection, selection, null, MediaStore.Audio.Media.TITLE)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                while (c.moveToNext()) {
                    val title = c.getString(titleCol) ?: "Unknown"
                    list.add(Song(title, ContentUris.withAppendedId(collection, c.getLong(idCol))))
                }
            }
        } catch (e: SecurityException) {
            findViewById<TextView>(R.id.songName)?.text = "Music permission needed"
        }
        songs = list
        service?.songs = list

        val listView = findViewById<ListView>(R.id.songList) ?: return
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, list.map { it.title })
        listView.setOnItemClickListener { _, _, position, _ -> startSong(position) }
    }

    private fun startSong(position: Int) {
        val serviceIntent = Intent(this, MusicService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        val s = service
        if (s != null) {
            s.songs = songs
            s.playAt(position)
        } else {
            startIndex = position
            bound = bindService(serviceIntent, connection, Context.BIND_AUTO_CREATE)
        }
    }

    private fun showTitle() {
        val s = service ?: return
        if (s.index in songs.indices) {
            findViewById<TextView>(R.id.songName)?.text = songs[s.index].title
        }
    }

    override fun onDestroy() {
        if (bound) {
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }
}
