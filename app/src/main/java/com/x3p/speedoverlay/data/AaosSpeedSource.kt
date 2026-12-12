package com.x3p.speedoverlay.data

import android.car.Car
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.Context
import android.content.pm.PackageManager
import kotlin.math.max

/**
 * 奇瑞 X3P 实时车速数据源：通过 AAOS CarPropertyManager 读取 VHAL
 * PERF_VEHICLE_SPEED = 0x11600207（CSV 中 VirtualCarId=1025，FLOAT，单位 m/s）。
 *
 * 只显示真实车速：状态不可用时丢弃、无平台签名权限时明确报错，不静默回退 Demo。
 */
class AaosSpeedSource(private val context: Context) : SpeedSource {

    override val label: String = "奇瑞 X3P VHAL 0x11600207"

    private var car: Car? = null
    private var propMgr: CarPropertyManager? = null
    private var onSpeedCb: ((Float) -> Unit)? = null
    private var onErrorCb: ((String) -> Unit)? = null

    private val callback = object : CarPropertyManager.CarPropertyEventCallback {
        override fun onChangeEvent(value: CarPropertyValue<*>) {
            if (value.propertyId != SignalIds.PERF_VEHICLE_SPEED) return
            // 状态不可用/错误时绝不显示旧值或伪造值
            if (value.status != CarPropertyValue.STATUS_AVAILABLE) return
            val ms = when (val v = value.value) {
                is Float -> v
                is Number -> v.toFloat()
                else -> return
            }
            if (ms.isNaN() || ms < 0f) return
            val kmh = max(0f, ms * SignalIds.MS_TO_KMH)
            onSpeedCb?.invoke(kmh)
        }

        override fun onErrorEvent(propId: Int, zone: Int) {
            onErrorCb?.invoke("VHAL 读取错误 prop=0x${propId.toString(16)} zone=$zone")
        }
    }

    override fun start(onSpeed: (Float) -> Unit, onError: (String) -> Unit) {
        onSpeedCb = onSpeed
        onErrorCb = onError

        // 读取动态车速需平台签名权限；缺失时明确告知，不用模拟数据冒充实时车速
        if (context.checkSelfPermission(PERMISSION_CAR_DYNAMICS) != PackageManager.PERMISSION_GRANTED) {
            onError("缺少 $PERMISSION_CAR_DYNAMICS（需平台签名），无法读取奇瑞 X3P 实时车速")
            return
        }

        try {
            car = Car.createCar(context)
            propMgr = car?.getCarManager(Car.PROPERTY_SERVICE) as? CarPropertyManager
            if (propMgr == null) {
                onError("无法获取 CarPropertyManager（当前系统未提供 android.car 服务）")
                return
            }
            propMgr?.registerCallback(
                callback,
                SignalIds.PERF_VEHICLE_SPEED,
                CarPropertyManager.SENSOR_RATE_ONCHANGE
            )
            // 主动读一次初值（注册回调前车辆静止也能立即显示）
            try {
                val initial = propMgr?.getFloatProperty(SignalIds.PERF_VEHICLE_SPEED, 0)
                if (initial != null && initial >= 0f && !initial.isNaN()) {
                    onSpeed(max(0f, initial * SignalIds.MS_TO_KMH))
                }
            } catch (e: Throwable) {
                onError("读取车速初值失败：${e.javaClass.simpleName}: ${e.message}")
            }
        } catch (e: Throwable) {
            onError("AAOS 数据源启动失败：${e.javaClass.simpleName}: ${e.message}")
        }
    }

    override fun stop() {
        try {
            propMgr?.unregisterCallback(callback)
        } catch (_: Throwable) {
        }
        try {
            car?.disconnect()
        } catch (_: Throwable) {
        }
        propMgr = null
        car = null
        onSpeedCb = null
        onErrorCb = null
    }

    companion object {
        const val PERMISSION_CAR_DYNAMICS = "android.car.permission.CAR_DYNAMICS_STATE"
    }
}
