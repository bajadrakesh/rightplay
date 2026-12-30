package com.example.rightplayer

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private var service: MusicService? = null
    private var pendingUri: Uri? = null
    private var volume = 0.6f
    private val pickCode = 101

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as MusicService.LocalBinder).getService()
            service?.setRightVolume(volume)
            pendingUri?.let {
                service?.play(it)
                pendingUri = null
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        findViewById<Button>(R.id.pickButton).setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
            }
            startActivityForResult(intent, pickCode)
        }

        findViewById<Button>(R.id.playPauseButton).setOnClickListener {
            service?.togglePause()
        }

        findViewById<SeekBar>(R.id.volumeBar).setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    volume = value / 100f
                    service?.setRightVolume(volume)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            }
        )
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val serviceIntent = Intent(this, MusicService::class.java)
            startForegroundService(serviceIntent)
            if (service != null) {
                service?.play(uri)
            } else {
                pendingUri = uri
                bindService(serviceIntent, connection, Context.BIND_AUTO_CREATE)
            }
            findViewById<TextView>(R.id.songName).text = "Playing in right ear"
        }
    }

    override fun onDestroy() {
        if (service != null) unbindService(connection)
        super.onDestroy()
    }
}
