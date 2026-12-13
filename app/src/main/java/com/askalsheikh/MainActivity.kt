package com.askalsheikh

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvIpAddress: TextView
    private lateinit var ivQrCode: ImageView
    private lateinit var btnToggleServer: Button
    private lateinit var btnOpenQuestions: Button
    private lateinit var btnOpenSettings: Button
    private lateinit var btnOpenPrint: Button
    private lateinit var btnHotspotSettings: Button

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvIpAddress = findViewById(R.id.tvIpAddress)
        ivQrCode = findViewById(R.id.ivQrCode)
        btnToggleServer = findViewById(R.id.btnToggleServer)
        btnOpenQuestions = findViewById(R.id.btnOpenQuestions)
        btnOpenSettings = findViewById(R.id.btnOpenSettings)
        btnOpenPrint = findViewById(R.id.btnOpenPrint)
        btnHotspotSettings = findViewById(R.id.btnHotspotSettings)

        requestNotificationPermissionIfNeeded()

        btnToggleServer.setOnClickListener {
            if (WebServerService.isRunning) {
                stopService(Intent(this, WebServerService::class.java))
            } else {
                val intent = Intent(this, WebServerService::class.java)
                ContextCompat.startForegroundService(this, intent)
            }
        }

        btnOpenQuestions.setOnClickListener {
            openLocalUrl("http://127.0.0.1:${WebServerService.PORT}/questions.html")
        }

        btnOpenSettings.setOnClickListener {
            openLocalUrl("http://127.0.0.1:${WebServerService.PORT}/settings.html")
        }

        btnOpenPrint.setOnClickListener {
            openLocalUrl("http://127.0.0.1:${WebServerService.PORT}/print.html")
        }

        btnHotspotSettings.setOnClickListener {
            HotspotHelper.openHotspotSettings(this)
        }

        updateUi()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(WebServerService.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, filter)
        }
        updateUi()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(stateReceiver)
    }

    private fun updateUi() {
        val running = WebServerService.isRunning
        val url = if (running) WebServerService.currentUrl else "http://${HotspotHelper.getLocalIpAddress()}:${WebServerService.PORT}"

        tvStatus.text = if (running) "الحالة: الخادم يعمل الآن" else "الحالة: الخادم متوقف"
        tvIpAddress.text = url
        btnToggleServer.text = if (running) getString(R.string.stop_server) else getString(R.string.start_server)

        btnOpenQuestions.isEnabled = running
        btnOpenSettings.isEnabled = running
        btnOpenPrint.isEnabled = running

        ivQrCode.setImageBitmap(QrGenerator.generateBitmap(url, 480))
    }

    private fun openLocalUrl(url: String) {
        if (!WebServerService.isRunning) {
            Toast.makeText(this, "شغّل الخادم أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }
}
