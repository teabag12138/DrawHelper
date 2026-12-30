package com.example.drawhelper.overlay

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.example.drawhelper.R
import com.google.android.material.button.MaterialButton

/**
 * 封装一次圈画结果，包含带颜色的路径、线宽以及画板在屏幕上的位置偏移
 */
data class DrawingResult(
    val strokes: List<ColoredStroke>,
    val strokeWidthPx: Float,
    val offsetX: Int,
    val offsetY: Int,
    val viewWidth: Int,
    val viewHeight: Int
)

/**
 * 全屏透明画板控制器：管理双色切换与底部按钮事件
 */
class DrawingOverlayController(
    private val context: Context,
    private val onCancel: () -> Unit,
    private val onConfirm: (DrawingResult) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var isAdded = false

    fun show() {
        if (isAdded) return

        val themedContext = ContextThemeWrapper(context, R.style.Theme_DrawHelper)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.view_drawing_overlay, null)

        val drawingView = view.findViewById<DrawingOverlayView>(R.id.drawingView)
        val btnColorRed = view.findViewById<MaterialButton>(R.id.btnColorRed)
        val btnColorBlue = view.findViewById<MaterialButton>(R.id.btnColorBlue)
        val btnUndo = view.findViewById<MaterialButton>(R.id.btnUndo)
        val btnClear = view.findViewById<MaterialButton>(R.id.btnClear)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnCancel)
        val btnNext = view.findViewById<MaterialButton>(R.id.btnNext)

        val borderPx = (3 * context.resources.displayMetrics.density).toInt()
        val whiteColor = ColorStateList.valueOf(Color.WHITE)

        fun updateColorButtons(isRedSelected: Boolean) {
            btnColorRed.strokeWidth = if (isRedSelected) borderPx else 0
            btnColorRed.strokeColor = whiteColor
            btnColorRed.alpha = if (isRedSelected) 1.0f else 0.55f

            btnColorBlue.strokeWidth = if (!isRedSelected) borderPx else 0
            btnColorBlue.strokeColor = whiteColor
            btnColorBlue.alpha = if (!isRedSelected) 1.0f else 0.55f
        }

        // 默认使用红笔（圈出参考整体）
        drawingView.setStrokeColor(DrawingOverlayView.COLOR_RED)
        updateColorButtons(isRedSelected = true)

        btnColorRed.setOnClickListener {
            drawingView.setStrokeColor(DrawingOverlayView.COLOR_RED)
            updateColorButtons(isRedSelected = true)
        }
        btnColorBlue.setOnClickListener {
            drawingView.setStrokeColor(DrawingOverlayView.COLOR_BLUE)
            updateColorButtons(isRedSelected = false)
        }

        btnUndo.setOnClickListener { drawingView.undo() }
        btnClear.setOnClickListener { drawingView.clear() }
        btnCancel.setOnClickListener {
            remove()
            onCancel()
        }
        btnNext.setOnClickListener {
            if (!drawingView.hasStrokes()) {
                Toast.makeText(context, "请先用红笔或蓝笔圈出画面区域", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val loc = IntArray(2)
            drawingView.getLocationOnScreen(loc)
            val result = DrawingResult(
                strokes = drawingView.exportStrokes(),
                strokeWidthPx = drawingView.strokeWidthPx,
                offsetX = loc[0],
                offsetY = loc[1],
                viewWidth = drawingView.width,
                viewHeight = drawingView.height
            )
            remove()
            onConfirm(result)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        windowManager.addView(view, params)
        rootView = view
        isAdded = true
    }

    fun remove() {
        if (isAdded && rootView != null) {
            runCatching { windowManager.removeView(rootView) }
        }
        rootView = null
        isAdded = false
    }
}
