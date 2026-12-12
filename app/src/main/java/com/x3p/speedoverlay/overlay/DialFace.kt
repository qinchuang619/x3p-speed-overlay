package com.x3p.speedoverlay.overlay

/**
 * 可切换的表盘款式（共 8 款）。
 * 前 4 款与参考仓库 Pan-wh/esp32-car-dashboard 的 ui_pages.c 注册表一致
 * （analog / digital / speed / color）；已移除导航卡片，新增 3 款自研时速表
 * （ring / sport / bar），最后为照片。
 * 顺序必须与 res/values/arrays.xml 的 face_labels 一致（MainActivity 用下标取值）。
 */
enum class DialFace(
    val id: String,
    val label: String,
    val group: String
) {
    ANALOG("analog", "模拟时钟", "时钟"),
    DIGITAL("digital", "数字时钟", "时钟"),
    SPEED("speed", "驾驶员车速表", "速度表"),
    COLOR("color", "多彩时钟", "时钟"),
    RING("ring", "环形时速表", "速度表"),
    SPORT("sport", "赛道时速表", "速度表"),
    BAR("bar", "光带时速表", "速度表"),
    PHOTO("photo", "照片", "照片");

    companion object {
        const val PREF_KEY = "dial_face"

        fun fromId(id: String?): DialFace = values().find { it.id == id } ?: SPEED

        /** 需要每秒刷新的表盘（含秒针的模拟时钟与数字/多彩时钟） */
        fun needsClockTick(face: DialFace): Boolean = when (face) {
            ANALOG, DIGITAL, COLOR -> true
            else -> false
        }

        /** 读取真实 VHAL 车速的表盘（其余款式为时钟/照片） */
        fun usesVehicleSpeed(face: DialFace): Boolean = when (face) {
            SPEED, RING, SPORT, BAR -> true
            else -> false
        }
    }
}
