package com.x3p.speedoverlay.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.x3p.speedoverlay.MainActivity
import com.x3p.speedoverlay.R
import com.x3p.speedoverlay.data.AaosSpeedSource
import com.x3p.speedoverlay.data.DemoSpeedSource
import com.x3p.speedoverlay.data.SpeedSource

/**
 * 前台服务：承载悬浮窗，管理数据源生命周期。
 * 数据源优先级：AAOS VHAL → 失败时提示并可切换 Demo。
 */
class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var overlayView: View? = null
    private var dialView: SpeedDialView? = null
    private var params: WindowManager.LayoutParams? = null
    private var source: SpeedSource? = null

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_FACE)?.let { id ->
            val face = DialFace.fromId(id)
            dialView?.setFace(face)
            startForeground(NOTIF_ID, buildNotification())
            Toast.makeText(this, "已切换表盘：${face.label}", Toast.LENGTH_SHORT).show()
        }
        return START_STICKY
    }

    private fun currentFace(): DialFace {
        val prefs = getSharedPreferences("x3p_overlay", Context.MODE_PRIVATE)
        return DialFace.fromId(prefs.getString(DialFace.PREF_KEY, DialFace.SPEED.id))
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIF_ID, buildNotification())
        addOverlay()
        startSource()
    }

    private fun addOverlay() {
        val view = View.inflate(this, R.layout.overlay_dial, null)
        overlayView = view
        dialView = view.findViewById<SpeedDialView>(R.id.dialView)
        dialView?.setFace(currentFace())   // 恢复用户上次选择的表盘

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_PHONE

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 120
        }

        view.setOnTouchListener { v, event -> handleTouch(event, v) }

        view.findViewById<View>(R.id.btnClose).setOnClickListener {
            stopSelf()
        }

        // viewBinding 未用于 overlay（inflate 布局），无需 binding 引用
        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Toast.makeText(this, "添加悬浮窗失败：${e.message}", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun handleTouch(event: MotionEvent, view: View): Boolean {
        val p = params ?: return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                initialX = p.x; initialY = p.y
                initialTouchX = event.rawX; initialTouchY = event.rawY
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                p.x = initialX + (event.rawX - initialTouchX).toInt()
                p.y = initialY + (event.rawY - initialTouchY).toInt()
                try { wm.updateViewLayout(view, p) } catch (_: Exception) {}
                return true
            }
        }
        return false
    }

    private fun startSource() {
        // 默认 AAOS；无权限/非 AAOS 时回退 Demo（保证 UI 始终可验证）
        val aaos = AaosSpeedSource(this)
        source = aaos
        dialView?.setStatus("LIVE")
        aaos.start(
            onSpeed = { kmh ->
                dialView?.setStatus("LIVE")
                dialView?.setSpeed(kmh, true)
            },
            onError = { msg ->
                // 只显示真实车速：读取失败时明确标记，不用演示数据冒充实时速度
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                dialView?.setStatus("NO VHAL")
                dialView?.setSpeed(0f, false)
            }
        )
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText("${getString(R.string.notification_text)} · ${currentFace().label}")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        source?.stop()
        overlayView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlayView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_FACE = "extra_face"
        private const val CHANNEL_ID = "x3p_speed_overlay"
        private const val NOTIF_ID = 1001
    }
}
