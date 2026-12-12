package com.x3p.speedoverlay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.x3p.speedoverlay.overlay.DialFace
import com.x3p.speedoverlay.overlay.OverlayService

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvSource: TextView
    private lateinit var spinnerFace: Spinner

    private var overlayStarted = false
    private var suppressFaceEvent = true
    private val prefs by lazy { getSharedPreferences("x3p_overlay", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvSource = findViewById(R.id.tvSource)
        spinnerFace = findViewById(R.id.spinnerFace)

        // 表盘选择：保存偏好；悬浮窗已启动时立即切换到新表盘
        spinnerFace.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (suppressFaceEvent) return
                val face = DialFace.values()[position]
                prefs.edit().putString(DialFace.PREF_KEY, face.id).apply()
                if (overlayStarted) {
                    val intent = Intent(this@MainActivity, OverlayService::class.java)
                        .putExtra(OverlayService.EXTRA_FACE, face.id)
                    startService(intent)
                    Toast.makeText(this@MainActivity, "已切换表盘：${face.label}", Toast.LENGTH_SHORT).show()
                }
                updateStatus()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        val savedFace = DialFace.fromId(prefs.getString(DialFace.PREF_KEY, DialFace.SPEED.id))
        spinnerFace.setSelection(DialFace.values().indexOf(savedFace))
        spinnerFace.post { suppressFaceEvent = false }

        findViewById<Button>(R.id.btnPermission).setOnClickListener {
            requestOverlayPermission()
        }
        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
                requestOverlayPermission()
                return@setOnClickListener
            }
            startOverlay()
        }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            overlayStarted = false
            updateStatus()
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } else {
            Toast.makeText(this, "悬浮窗权限已授予", Toast.LENGTH_SHORT).show()
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001
            )
        }
    }

    private fun startOverlay() {
        val intent = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        overlayStarted = true
        Toast.makeText(this, "悬浮表盘已启动", Toast.LENGTH_SHORT).show()
        updateStatus()
    }

    private fun updateStatus() {
        val granted = Settings.canDrawOverlays(this)
        tvStatus.text = if (granted) "悬浮窗权限：已授予" else "悬浮窗权限：等待授予"
        val face = DialFace.fromId(prefs.getString(DialFace.PREF_KEY, DialFace.SPEED.id))
        tvSource.text = "奇瑞 X3P 实时车速 · VHAL 0x11600207 (PERF_VEHICLE_SPEED)\n当前表盘：${face.label}"
    }
}
