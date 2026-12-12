package com.x3p.speedoverlay.data

/**
 * 车速信号源抽象。所有实现返回 km/h。
 * 生命周期：start() 后通过 onSpeed 回调推送；stop() 后必须停止回调。
 */
interface SpeedSource {
    fun start(onSpeed: (Float) -> Unit, onError: (String) -> Unit)
    fun stop()
    val label: String
}

data class SpeedReading(
    val kmh: Float,
    val valid: Boolean,
    val gear: Int = 0,
)
