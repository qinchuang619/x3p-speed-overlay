package com.x3p.speedoverlay.data

import android.content.Context

/**
 * VirtualCar SDK 预留数据源。
 *
 * 当前只有信号映射表（CSV），没有 SDK 的 AAR/JAR 与 API 文档。
 * 本类作为适配占位：当 SDK 到位后，只需在 readSpeedKmh() 中替换为真实调用，
 * 其余（单位换算、有效性、UI）全部不变。
 *
 * 信号表依据：PERF_VEHICLE_SPEED，propertyID 0x11600207，VirtualCarId 1025 (0x401)。
 * SDK 到位后典型形态（伪代码）：
 *   val vc = VirtualCar.getInstance(context)
 *   val mps = vc.getFloatProperty(SignalIds.VIRTUAL_CAR_ID_SPEED)  // m/s
 *   return mps * SignalIds.MS_TO_KMH
 */
class VirtualCarSpeedSource(private val context: Context) : SpeedSource {

    override val label: String = "VirtualCar SDK (0x11600207 / VC 0x401) [未接入]"

    @Volatile
    private var running = false
    private var onSpeedCb: ((Float) -> Unit)? = null
    private var onErrorCb: ((String) -> Unit)? = null

    override fun start(onSpeed: (Float) -> Unit, onError: (String) -> Unit) {
        onSpeedCb = onSpeed
        onErrorCb = onError
        running = true
        // SDK 未提供时，明确告知，不静默降级
        onError("VirtualCar SDK 未接入：请在 VirtualCarSpeedSource.readSpeedKmh() 填入 SDK 调用")
    }

    override fun stop() {
        running = false
        onSpeedCb = null
        onErrorCb = null
    }

    /** SDK 到位后实现此方法并返回 km/h */
    private fun readSpeedKmh(): Float {
        // TODO: 替换为真实 SDK 调用，返回 km/h
        return 0f
    }
}
