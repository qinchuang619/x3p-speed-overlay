package com.x3p.speedoverlay.data

import android.os.Handler
import android.os.Looper

/**
 * 无车机环境的演示数据源：模拟加速/减速循环，用于验证 UI 与交互。
 */
class DemoSpeedSource : SpeedSource {

    override val label: String = "Demo 模拟数据"

    private val handler = Handler(Looper.getMainLooper())
    private var speed = 0f
    private var dir = 1
    private var onSpeedCb: ((Float) -> Unit)? = null

    private val tick = object : Runnable {
        override fun run() {
            speed += dir * (0.6f + speed * 0.02f)
            if (speed >= 128f) { speed = 128f; dir = -1 }
            if (speed <= 0f) { speed = 0f; dir = 1 }
            onSpeedCb?.invoke(speed)
            handler.postDelayed(this, 100L)
        }
    }

    override fun start(onSpeed: (Float) -> Unit, onError: (String) -> Unit) {
        onSpeedCb = onSpeed
        handler.post(tick)
    }

    override fun stop() {
        handler.removeCallbacks(tick)
        onSpeedCb = null
    }
}
