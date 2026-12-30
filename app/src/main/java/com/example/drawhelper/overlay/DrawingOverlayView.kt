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
 * 全屏透明红线画板 View，支持触控笔和手指流畅圈画
 */
class DrawingOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // 线宽：约 5dp，平板高分屏上红圈清晰醒目
    val strokeWidthPx: Float = 5f * resources.displayMetrics.density

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFF2D2D")
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // 已经画完的每一笔（用列表模拟栈，方便撤销）
    private val strokes = mutableListOf<Path>()

    // 正在画的当前这一笔
    private var currentPath: Path? = null
    private var lastX = 0f
    private var lastY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (path in strokes) {
            canvas.drawPath(path, strokePaint)
        }
        currentPath?.let { canvas.drawPath(it, strokePaint) }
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
                // 使用二阶贝塞尔曲线让触控笔线条更顺滑
                currentPath?.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f)
                lastX = x
                lastY = y
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                currentPath?.let { path ->
                    path.lineTo(x, y)
                    strokes.add(path)
                }
                currentPath = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 撤销最后一笔 */
    fun undo() {
        if (strokes.isNotEmpty()) {
            strokes.removeAt(strokes.lastIndex)
            invalidate()
        }
    }

    /** 清除全部线条 */
    fun clear() {
        strokes.clear()
        currentPath = null
        invalidate()
    }

    /** 是否已经画了至少一笔 */
    fun hasStrokes(): Boolean = strokes.isNotEmpty()

    /** 导出当前所有红线路径的副本，供截屏合成使用 */
    fun exportStrokes(): List<Path> = strokes.map { Path(it) }
}
