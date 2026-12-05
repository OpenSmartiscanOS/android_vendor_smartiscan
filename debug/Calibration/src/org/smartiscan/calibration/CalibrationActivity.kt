package org.smartiscan.calibration

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager

private const val TAG = "SmtCalibration"

/**
 * Full-screen calibration page drawn in 1080-wide design pixels (scale = short side / 1080):
 * a 10/100 design-px grid with labels, plus the system bar, gesture and cutout areas the system
 * reports. The same numbers go to logcat (tag SmtCalibration) for a geometry table.
 */
class CalibrationActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        setContentView(GridView(this))
    }
}

private class GridView(context: Context) : View(context) {
    private val thin = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 1f }
    private val bold = Paint().apply { color = 0xFF888888.toInt(); strokeWidth = 2f }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val statusFill = Paint().apply { color = 0x55FF0000 }
    private val navFill = Paint().apply { color = 0x550000FF }
    private val gestureFill = Paint().apply { color = 0x33FFAA00 }
    private val cutoutFill = Paint().apply { color = 0x8800AA00.toInt() }
    private var insets: WindowInsets? = null

    init {
        setOnApplyWindowInsetsListener { _, wi ->
            insets = wi
            if (width > 0) log(wi)
            invalidate()
            wi
        }
    }

    private fun scale() = minOf(width, height) / 1080f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        insets?.let(::log)
    }

    private fun log(wi: WindowInsets) {
        val dm = resources.displayMetrics
        val sb = wi.getInsets(WindowInsets.Type.statusBars())
        val nb = wi.getInsets(WindowInsets.Type.navigationBars())
        val sg = wi.getInsets(WindowInsets.Type.systemGestures())
        val cut = wi.displayCutout
        Log.i(TAG, "view=${width}x$height densityDpi=${dm.densityDpi} density=${dm.density} " +
            "scale=${scale()} statusBars=$sb navigationBars=$nb systemGestures=$sg " +
            "cutout=${cut?.boundingRects} safeInsets=${cut?.let { "${it.safeInsetLeft},${it.safeInsetTop},${it.safeInsetRight},${it.safeInsetBottom}" }}")
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val s = scale()
        label.textSize = 24f * s
        var d = 0
        while (d * s <= maxOf(width, height)) {
            val p = if (d % 100 == 0) bold else thin
            val x = d * s
            if (x <= width) canvas.drawLine(x, 0f, x, height.toFloat(), p)
            if (x <= height) canvas.drawLine(0f, x, width.toFloat(), x, p)
            d += 10
        }
        d = 100
        while (d * s <= maxOf(width, height)) {
            val x = d * s
            if (x < width) canvas.drawText("$d", x + 4 * s, 330f * s, label)
            if (x < height) canvas.drawText("$d", 4 * s, x - 4 * s, label)
            d += 100
        }
        val wi = insets ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val sb = wi.getInsets(WindowInsets.Type.statusBars())
        val nb = wi.getInsets(WindowInsets.Type.navigationBars())
        val sg = wi.getInsets(WindowInsets.Type.systemGestures())
        canvas.drawRect(0f, h - sg.bottom, w, h, gestureFill)
        canvas.drawRect(0f, 0f, sg.left.toFloat(), h, gestureFill)
        canvas.drawRect(w - sg.right, 0f, w, h, gestureFill)
        canvas.drawRect(0f, 0f, w, sb.top.toFloat(), statusFill)
        canvas.drawRect(0f, h - nb.bottom, w, h, navFill)
        wi.displayCutout?.boundingRects?.forEach { r: Rect -> canvas.drawRect(r, cutoutFill) }
        val dm = resources.displayMetrics
        val lines = listOf(
            "view ${width}x$height  ${dm.densityDpi}dpi  scale ${"%.4f".format(s)}",
            "statusBars top ${sb.top}px  navigationBars bottom ${nb.bottom}px",
            "gestures L${sg.left} R${sg.right} B${sg.bottom}px",
            "cutout ${wi.displayCutout?.boundingRects ?: "none"}",
        )
        label.textSize = 32f * s
        lines.forEachIndexed { i, t -> canvas.drawText(t, 120f * s, (1000f + i * 50f) * s, label) }
    }
}
