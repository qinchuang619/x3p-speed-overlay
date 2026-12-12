package com.x3p.speedoverlay.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import com.x3p.speedoverlay.R

/**
 * 可切换表盘视图（共 8 款）：
 *  analog   Apple StandBy 模拟时钟（黑底刻度 + 白时分针 + 橙秒针）
 *  digital  iPhone 息屏数字时钟（中文日期 + 无前导零大字 + TIME SYNC）
 *  speed    V5 驾驶员车速表（白底 0-200 刻度 + 三态驾驶员 + 子仪表）
 *  color    多彩四位时钟（紫/粉/紫/紫 + 双圆点冒号）
 *  ring     环形时速表（浅底 270° 进度弧 + 中央大字，读真实 VHAL 车速）
 *  sport    赛道时速表（黑底刻度 + 红线区 + 橙指针 + 数字读数，读真实 VHAL 车速）
 *  bar      光带时速表（黑底大字 + 20 段彩色光带，读真实 VHAL 车速）
 *  photo    照片表盘（渐变靶心占位，可替换为自定义照片）
 *
 * 前 4 款设计参数来自参考仓库 Pan-wh/esp32-car-dashboard 的 simulator/ui 目录
 * 与 design/wireframes、design/assets/images；导航卡片已移除。
 * 后 3 款时速表为自研，沿用同一 466×466 基准与 200 km/h 量程。
 */
class SpeedDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var face = DialFace.SPEED
    private var displaySpeed = 0f
    private var targetSpeed = 0f
    private var valid = true
    private var statusText = "LIVE"
    private var animator: ValueAnimator? = null
    private var photoBitmap: Bitmap? = null

    private val dialSpeedBitmap: Bitmap
    private val dialAnalogBitmap: Bitmap
    private val drivers: Array<Bitmap>

    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            if (DialFace.needsClockTick(face)) invalidate()
            clockHandler.postDelayed(this, 1000L)
        }
    }

    // ---- 通用画笔 ----
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF9500")
        strokeCap = Paint.Cap.ROUND
    }
    private val subdialBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val subdialBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#D7D7DC")
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3A3A40")
        textAlign = Paint.Align.CENTER
    }
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6A6A70")
        textAlign = Paint.Align.CENTER
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B0B0B6")
        textAlign = Paint.Align.CENTER
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val discOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3A3A40")
    }

    private val startAngle = 135f
    private val sweepAngle = 270f
    private val speedMax = 200f

    init {
        dialSpeedBitmap = BitmapFactory.decodeResource(resources, R.drawable.dial_speed_466)
        dialAnalogBitmap = BitmapFactory.decodeResource(resources, R.drawable.dial_analog_466)
        drivers = arrayOf(
            BitmapFactory.decodeResource(resources, R.drawable.driver_calm),
            BitmapFactory.decodeResource(resources, R.drawable.driver_frown),
            BitmapFactory.decodeResource(resources, R.drawable.driver_shout)
        )
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        clockHandler.post(clockTick)
    }

    /** 切换表盘；选择会由 MainActivity 持久化，服务重启后自动恢复。 */
    fun setFace(newFace: DialFace) {
        if (face == newFace) return
        face = newFace
        invalidate()
    }

    fun currentFace(): DialFace = face

    /** 替换照片表盘的图片；传 null 恢复参考仓库的渐变靶心占位。 */
    fun setPhotoBitmap(bitmap: Bitmap?) {
        photoBitmap = bitmap
        if (face == DialFace.PHOTO) invalidate()
    }

    /** 设置车速（km/h）。valid=false 时显示 "--"，指针归零。 */
    fun setSpeed(kmh: Float, isValid: Boolean = true) {
        valid = isValid
        targetSpeed = if (isValid) kmh.coerceIn(0f, speedMax) else 0f
        animator?.cancel()
        animator = ValueAnimator.ofFloat(displaySpeed, targetSpeed).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { displaySpeed = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    /** 链路状态文案：LIVE / NO FIX / STALE / DEMO / BT OFF */
    fun setStatus(text: String) {
        statusText = text
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val s = minOf(width, height) / 466f   // 参考设计基准 466×466
        when (face) {
            DialFace.SPEED -> drawSpeed(canvas, cx, cy, s)
            DialFace.ANALOG -> drawAnalog(canvas, cx, cy, s)
            DialFace.DIGITAL -> drawDigital(canvas, cx, cy, s)
            DialFace.COLOR -> drawColor(canvas, cx, cy, s)
            DialFace.RING -> drawRing(canvas, cx, cy, s)
            DialFace.SPORT -> drawSport(canvas, cx, cy, s)
            DialFace.BAR -> drawBar(canvas, cx, cy, s)
            DialFace.PHOTO -> drawPhoto(canvas, cx, cy, s)
        }
    }

    // ==================== 1) 驾驶员车速表（已移植的 V5） ====================
    private fun drawSpeed(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        canvas.save()
        clipDisc(canvas, cx, cy, 233f * s)   // 圆形显示：去掉白底方形四角，与其他 5 款统一
        val dialRect = RectF(cx - 233f * s, cy - 233f * s, cx + 233f * s, cy + 233f * s)
        canvas.drawBitmap(dialSpeedBitmap, null, dialRect, null)

        val driver = drivers[moodIndex(displaySpeed)]
        val half = 150f * s
        val dy = 10f * s
        canvas.drawBitmap(
            driver, null,
            RectF(cx - half, cy - half + dy, cx + half, cy + half + dy), null
        )

        val angle = Math.toRadians((startAngle + sweepAngle * (displaySpeed / speedMax)).toDouble())
        val innerR = 168f * s
        val outerR = 214f * s
        needlePaint.strokeWidth = 7f * s
        if (valid) {
            canvas.drawLine(
                cx + innerR * cos(angle).toFloat(), cy + innerR * sin(angle).toFloat(),
                cx + outerR * cos(angle).toFloat(), cy + outerR * sin(angle).toFloat(),
                needlePaint
            )
        }

        val r = 43f * s
        val scy = cy + 233f * s - 8f * s - r
        canvas.drawCircle(cx, scy, r, subdialBg)
        subdialBorder.strokeWidth = 2f * s
        canvas.drawCircle(cx, scy, r, subdialBorder)

        numberPaint.textSize = 26f * s
        centeredText(canvas, if (valid) displaySpeed.toInt().toString() else "--", cx, scy - 5f * s, numberPaint)
        badgePaint.textSize = 12f * s
        centeredText(canvas, "km/h", cx, scy + 9f * s, badgePaint)
        canvas.drawRect(cx - 22f * s, scy + 15f * s, cx + 22f * s, scy + 16f * s, badgePaint)
        dotPaint.color = statusColor(statusText)
        canvas.drawCircle(cx - 31f * s, scy + 29f * s, 3.5f * s, dotPaint)
        dimPaint.textSize = 12f * s
        centeredText(canvas, statusText, cx + 5f * s, scy + 29f * s, dimPaint)
        canvas.restore()
        outline(canvas, cx, cy, 233f * s, "#D7D7DC")
    }

    // ==================== 2) 模拟时钟 ====================
    private fun drawAnalog(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        canvas.save()
        clipDisc(canvas, cx, cy, 233f * s)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(
            dialAnalogBitmap, null,
            RectF(cx - 233f * s, cy - 233f * s, cx + 233f * s, cy + 233f * s), null
        )

        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY) % 12
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)

        // 角度 0° = 12 点，顺时针递增；参考 ui_analog.c：时针 106 / 分针 150 / 秒针 166
        hand(canvas, cx, cy, s, hour * 30f + minute * 0.5f + second / 120f, 106f, 9f, "#F5F5F7")
        hand(canvas, cx, cy, s, minute * 6f + second * 0.1f, 150f, 5f, "#F5F5F7")
        hand(canvas, cx, cy, s, second * 6f, 166f, 3f, "#FF9500")
        canvas.restore()

        // 中心轴：18px 白底 + 8px 橙轴心（还原参考样式）
        dotPaint.color = Color.parseColor("#F5F5F7")
        canvas.drawCircle(cx, cy, 9f * s, dotPaint)
        dotPaint.color = Color.parseColor("#FF9500")
        canvas.drawCircle(cx, cy, 4f * s, dotPaint)
        outline(canvas, cx, cy, 233f * s)
    }

    private fun hand(
        canvas: Canvas, cx: Float, cy: Float, s: Float,
        deg: Float, length: Float, width: Float, color: String
    ) {
        val a = Math.toRadians((deg - 90f).toDouble())
        strokePaint.color = Color.parseColor(color)
        strokePaint.strokeWidth = width * s
        canvas.drawLine(
            cx, cy,
            cx + length * s * cos(a).toFloat(), cy + length * s * sin(a).toFloat(),
            strokePaint
        )
    }

    // ==================== 3) 数字时钟 ====================
    private fun drawDigital(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        disc(canvas, cx, cy, s)
        val cal = Calendar.getInstance()
        val wd = arrayOf("日", "一", "二", "三", "四", "五", "六")
        val dateStr = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 星期" +
                wd[(cal.get(Calendar.DAY_OF_WEEK) + 6) % 7]
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)

        textPaint.color = Color.parseColor("#98989E")
        textPaint.textSize = 26f * s
        centeredText(canvas, dateStr, cx, cy - 78f * s, textPaint)

        textPaint.color = Color.parseColor("#F5F5F7")
        textPaint.textSize = 132f * s
        centeredText(canvas, "$h:${m.toString().padStart(2, '0')}", cx, cy, textPaint)

        val synced = statusText == "LIVE"
        textPaint.color = Color.parseColor(if (synced) "#3ABF6E" else "#98989E")
        textPaint.textSize = 26f * s
        centeredText(canvas, if (synced) "SYNCED" else statusText, cx, cy + 82f * s, textPaint)
        outline(canvas, cx, cy, 233f * s)
    }

    // ==================== 4) 多彩时钟 ====================
    private fun drawColor(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        disc(canvas, cx, cy, s, "#09090D")
        val cal = Calendar.getInstance()
        val digits = "%02d%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val offsets = floatArrayOf(-145f, -49f, 49f, 145f)
        val colors = intArrayOf(
            Color.parseColor("#A291EE"), Color.parseColor("#F1A9ED"),
            Color.parseColor("#7868EF"), Color.parseColor("#8187EE")
        )
        textPaint.textSize = 224f * s
        for (i in 0..3) {
            textPaint.color = colors[i]
            centeredText(canvas, digits[i].toString(), cx + offsets[i] * s, cy - 4f * s, textPaint)
        }
        dotPaint.color = Color.parseColor("#E8DAF9")
        canvas.drawCircle(cx, cy - 45f * s, 20f * s, dotPaint)
        canvas.drawCircle(cx, cy + 45f * s, 20f * s, dotPaint)
        outline(canvas, cx, cy, 233f * s)
    }

    // ==================== 5) 环形时速表 ====================
    private fun drawRing(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        disc(canvas, cx, cy, s, "#F5F6F8")
        val r = 172f * s
        val arcRect = RectF(cx - r, cy - r, cx + r, cy + r)

        // 底环 + 进度环（135° 起扫 270°）
        strokePaint.color = Color.parseColor("#E1E5EA")
        strokePaint.strokeWidth = 20f * s
        canvas.drawArc(arcRect, startAngle, sweepAngle, false, strokePaint)
        if (valid && displaySpeed > 0f) {
            strokePaint.color = speedColor(displaySpeed)
            canvas.drawArc(arcRect, startAngle, sweepAngle * (displaySpeed / speedMax), false, strokePaint)
        }

        // 外圈刻度：0/20/.../200，其中 0/100/200 加长
        for (i in 0..10) {
            val a = Math.toRadians((startAngle + sweepAngle * i / 10f).toDouble())
            val r1 = 192f * s
            val r2 = (if (i % 5 == 0) 204f else 198f) * s
            strokePaint.color = Color.parseColor(
                if (i >= 8) "#FF3B30" else if (i % 5 == 0) "#6B7280" else "#B4BCC7"
            )
            strokePaint.strokeWidth = (if (i % 5 == 0) 3f else 1.5f) * s
            canvas.drawLine(
                cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(),
                cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat(), strokePaint
            )
        }

        textPaint.color = Color.parseColor("#1C2028")
        textPaint.textSize = 132f * s
        centeredText(canvas, if (valid) displaySpeed.toInt().toString() else "--", cx, cy - 12f * s, textPaint)
        badgePaint.color = Color.parseColor("#8B95A3")
        badgePaint.textSize = 26f * s
        centeredText(canvas, "km/h", cx, cy + 66f * s, badgePaint)

        dotPaint.color = statusColor(statusText)
        canvas.drawCircle(cx - 46f * s, cy + 132f * s, 5f * s, dotPaint)
        textPaint.color = Color.parseColor("#6A6A70")
        textPaint.textSize = 22f * s
        centeredText(canvas, statusText, cx + 8f * s, cy + 132f * s, textPaint)
        outline(canvas, cx, cy, 233f * s, "#D7D7DC")
    }

    // ==================== 6) 赛道时速表 ====================
    private fun drawSport(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        disc(canvas, cx, cy, s, "#080A0E")

        // 红线区：160–200 km/h（后 20% 弧段）
        strokePaint.color = Color.parseColor("#FF3B30")
        strokePaint.strokeWidth = 12f * s
        val rr = RectF(cx - 190f * s, cy - 190f * s, cx + 190f * s, cy + 190f * s)
        canvas.drawArc(rr, startAngle + sweepAngle * 0.8f, sweepAngle * 0.2f, false, strokePaint)

        // 刻度 0..200，每 20 一大格
        for (i in 0..20) {
            val a = Math.toRadians((startAngle + sweepAngle * i / 20f).toDouble())
            val major = i % 2 == 0
            val r1 = 162f * s
            val r2 = (if (major) 184f else 174f) * s
            strokePaint.color = Color.parseColor(
                if (i >= 16) "#FF3B30" else if (major) "#F5F5F7" else "#6B7280"
            )
            strokePaint.strokeWidth = (if (major) 4f else 2f) * s
            canvas.drawLine(
                cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(),
                cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat(), strokePaint
            )
        }

        textPaint.textSize = 24f * s
        for (i in intArrayOf(0, 4, 8, 12, 16, 20)) {
            val a = Math.toRadians((startAngle + sweepAngle * i / 20f).toDouble())
            textPaint.color = Color.parseColor(if (i >= 16) "#FF3B30" else "#C7CDD6")
            centeredText(canvas, (i * 10).toString(), cx + 132f * s * cos(a).toFloat(), cy + 132f * s * sin(a).toFloat(), textPaint)
        }

        if (valid) {
            val a = Math.toRadians((startAngle + sweepAngle * (displaySpeed / speedMax)).toDouble())
            strokePaint.color = Color.parseColor("#FF9500")
            strokePaint.strokeWidth = 8f * s
            canvas.drawLine(
                cx + 26f * s * cos(a).toFloat(), cy + 26f * s * sin(a).toFloat(),
                cx + 158f * s * cos(a).toFloat(), cy + 158f * s * sin(a).toFloat(), strokePaint
            )
        }
        dotPaint.color = Color.parseColor("#FF9500")
        canvas.drawCircle(cx, cy, 12f * s, dotPaint)
        dotPaint.color = Color.parseColor("#1C2028")
        canvas.drawCircle(cx, cy, 5f * s, dotPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = 74f * s
        centeredText(canvas, if (valid) displaySpeed.toInt().toString() else "--", cx, cy + 62f * s, textPaint)
        badgePaint.color = Color.parseColor("#8A919E")
        badgePaint.textSize = 20f * s
        centeredText(canvas, "km/h", cx, cy + 112f * s, badgePaint)

        dotPaint.color = statusColor(statusText)
        canvas.drawCircle(cx - 38f * s, cy + 152f * s, 4f * s, dotPaint)
        textPaint.color = Color.parseColor("#8A919E")
        textPaint.textSize = 20f * s
        centeredText(canvas, statusText, cx + 6f * s, cy + 152f * s, textPaint)
        outline(canvas, cx, cy, 233f * s, "#2A2E35")
    }

    // ==================== 7) 光带时速表 ====================
    private fun drawBar(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        disc(canvas, cx, cy, s, "#0A0D13")

        textPaint.color = Color.parseColor("#F5F5F7")
        textPaint.textSize = 150f * s
        centeredText(canvas, if (valid) displaySpeed.toInt().toString() else "--", cx, cy - 78f * s, textPaint)
        badgePaint.color = Color.parseColor("#8A919E")
        badgePaint.textSize = 24f * s
        centeredText(canvas, "km/h", cx, cy + 6f * s, badgePaint)

        val segs = 20
        val segW = 14f * s
        val gap = 4f * s
        val totalW = segs * segW + (segs - 1) * gap
        val x0 = cx - totalW / 2f
        val yTop = cy + 56f * s
        val h = 26f * s
        // 向上取整：让当前速度所在的那一段（含 160+ 红线段）点亮
        val lit = if (valid) Math.ceil((displaySpeed / speedMax * segs).toDouble()).toInt().coerceAtMost(segs) else 0
        for (i in 0 until segs) {
            val on = i < lit
            fillPaint.color = Color.parseColor(
                when {
                    !on -> "#1B212B"
                    i >= 16 -> "#FF3B30"
                    i >= 10 -> "#FF9500"
                    else -> "#34C759"
                }
            )
            val left = x0 + i * (segW + gap)
            canvas.drawRect(left, yTop, left + segW, yTop + h, fillPaint)
        }

        badgePaint.textSize = 18f * s
        centeredText(canvas, "0", x0 + segW / 2f, yTop + h + 22f * s, badgePaint)
        centeredText(canvas, "100", cx, yTop + h + 22f * s, badgePaint)
        centeredText(canvas, "200", x0 + totalW - segW / 2f, yTop + h + 22f * s, badgePaint)

        dotPaint.color = statusColor(statusText)
        canvas.drawCircle(cx - 52f * s, cy + 178f * s, 4.5f * s, dotPaint)
        textPaint.color = Color.parseColor("#8A919E")
        textPaint.textSize = 20f * s
        centeredText(canvas, statusText, cx + 4f * s, cy + 178f * s, textPaint)
        outline(canvas, cx, cy, 233f * s, "#2A2E35")
    }

    /** 各款时速表共用的速度分段配色：<100 绿 / 100–159 橙 / ≥160 红 */
    private fun speedColor(v: Float): Int = when {
        v >= 160f -> Color.parseColor("#FF3B30")
        v >= 100f -> Color.parseColor("#FF9500")
        else -> Color.parseColor("#34C759")
    }

    // ==================== 8) 照片 ====================
    private fun drawPhoto(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        canvas.save()
        clipDisc(canvas, cx, cy, 233f * s)
        val bitmap = photoBitmap
        if (bitmap != null) {
            val dst = RectF(cx - 233f * s, cy - 233f * s, cx + 233f * s, cy + 233f * s)
            canvas.drawBitmap(bitmap, null, dst, null)
        } else {
            // 参考仓库 all-faces-v2.png 右下角：青 → 黄 → 红渐变 + 黄色圆环 + 橙心
            fillPaint.shader = LinearGradient(
                cx - 233f * s, cy - 233f * s, cx + 233f * s, cy + 233f * s,
                intArrayOf(
                    Color.parseColor("#2E8C99"), Color.parseColor("#F5D76E"),
                    Color.parseColor("#C05A4E")
                ),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawPaint(fillPaint)
            fillPaint.shader = null
            dotPaint.color = Color.parseColor("#F7DD72")
            canvas.drawCircle(cx, cy, 88f * s, dotPaint)
            dotPaint.color = Color.parseColor("#FF7A29")
            canvas.drawCircle(cx, cy, 44f * s, dotPaint)
        }
        canvas.restore()
        outline(canvas, cx, cy, 233f * s)
    }

    // ==================== 辅助 ====================
    private fun disc(canvas: Canvas, cx: Float, cy: Float, s: Float, bg: String = "#000000") {
        canvas.save()
        clipDisc(canvas, cx, cy, 233f * s)
        canvas.drawColor(Color.parseColor(bg))
        canvas.restore()
    }

    private fun clipDisc(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val path = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        canvas.clipPath(path)
    }

    private fun outline(canvas: Canvas, cx: Float, cy: Float, r: Float, color: String = "#3A3A40") {
        discOutline.strokeWidth = 1.5f * (minOf(width, height) / 466f)
        discOutline.color = Color.parseColor(color)
        canvas.drawCircle(cx, cy, r - 1f, discOutline)
    }

    private fun centeredText(canvas: Canvas, text: String, x: Float, yCenter: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, x, yCenter - (fm.ascent + fm.descent) / 2f, paint)
    }

    private fun moodIndex(speed: Float): Int = when {
        speed > 100f -> 2   // 咬牙（2026-10-20 定稿阈值）
        speed > 80f -> 1    // 皱眉
        else -> 0           // 平静
    }

    private fun statusColor(text: String): Int = when (text) {
        "LIVE" -> Color.parseColor("#34C759")
        "DEMO" -> Color.parseColor("#FFB020")
        "STALE" -> Color.parseColor("#FF3B30")
        "NO FIX" -> Color.parseColor("#FF9500")
        else -> Color.parseColor("#6A6A70")
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        clockHandler.removeCallbacks(clockTick)
        super.onDetachedFromWindow()
    }
}
