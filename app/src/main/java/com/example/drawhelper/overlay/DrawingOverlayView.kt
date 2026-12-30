package com.example.drawhelper.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 带颜色的单笔路径
 */
data class ColoredStroke(
    val path: Path,
    val color: Int
)

/**
 * 全屏透明双色画板 View：支持红笔（参考整体）与蓝笔（强调修改部位）
 */
class DrawingOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    val strokeWidthPx: Float = 5f * resources.displayMetrics.density

    private var currentColor: Int = COLOR_RED

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = currentColor
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val strokes = mutableListOf<ColoredStroke>()
    private var currentPath: Path? = null
    private var lastX = 0f
    private var lastY = 0f

    /** 切换当前画笔颜色 */
    fun setStrokeColor(color: Int) {
        currentColor = color
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (stroke in strokes) {
            strokePaint.color = stroke.color
            canvas.drawPath(stroke.path, strokePaint)
        }
        currentPath?.let { path ->
            strokePaint.color = currentColor
            canvas.drawPath(path, strokePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val path = Path().apply { moveTo(x, y) }
                currentPath = path
                lastX = x
                lastY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                currentPath?.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f)
                lastX = x
                lastY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                currentPath?.let { path ->
                    path.lineTo(x, y)
                    strokes.add(ColoredStroke(path, currentColor))
                }
                currentPath = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun undo() {
        if (strokes.isNotEmpty()) {
            strokes.removeAt(strokes.lastIndex)
            invalidate()
        }
    }

    fun clear() {
        strokes.clear()
        currentPath = null
        invalidate()
    }

    fun hasStrokes(): Boolean = strokes.isNotEmpty()

    /** 导出所有带颜色的线条副本，供截屏合成使用 */
    fun exportStrokes(): List<ColoredStroke> = strokes.map { ColoredStroke(Path(it.path), it.color) }

    companion object {
        val COLOR_RED: Int = Color.parseColor("#FFFF2D2D")
        val COLOR_BLUE: Int = Color.parseColor("#FF2979FF")
    }
}
