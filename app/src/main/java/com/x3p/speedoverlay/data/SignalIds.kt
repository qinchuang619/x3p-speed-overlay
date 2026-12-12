package com.x3p.speedoverlay.data

/** 从 S56 VHAL 信号映射总表提取的常量，详见 docs/signal-mapping.md */
object SignalIds {
    /** 主车速信号：PERF_VEHICLE_SPEED
     *  VHAL propertyID = 0x11600207，VirtualCarId = 1025 (0x401)
     *  类型 FLOAT，单位 m/s，显示需 ×3.6 */
    const val PERF_VEHICLE_SPEED = 0x11600207
    const val PERF_VEHICLE_SPEED_VALID = 0x11400208 // INT32, 1 有效 / 2 无效, VirtualCarId 1026
    const val GEAR_SELECTION = 0x11400400           // INT32, VirtualCarId 597
    const val ICM_VEHSPEED_DISP_RESPONE = 0x21600C6F // FLOAT, 显示车速, VirtualCarId 680
    const val AP_NAVI_SPEED_LIMIT_VALUE = 0x214000A3 // INT32, VirtualCarId 1551

    /** PERF_VEHICLE_SPEED 的 VirtualCar 信号 ID：1025 = 0x401 */
    const val VIRTUAL_CAR_ID_SPEED = 0x401
    const val MS_TO_KMH = 3.6f
}
