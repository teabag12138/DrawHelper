package com.example.drawhelper.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.example.drawhelper.R
import kotlin.math.abs

/**
 * 悬浮球控制器：负责创建、拖动、自动贴边、显示与隐藏
 */
class FloatingBallController(
    private val context: Context,
    private val onBallClick: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var ballView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var isAdded = false

    fun show() {
        if (isAdded) {
            ballView?.visibility = View.VISIBLE
            return
        }

        // Service 里加载 Material 组件时，需要包一层主题上下文
        val themedContext = ContextThemeWrapper(context, R.style.Theme_DrawHelper)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.view_floating_ball, null)

        val marginPx = dpToPx(12)
        val (screenW, screenH) = getScreenSize()
        val ballSizePx = dpToPx(56)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // 默认停靠在屏幕右侧中部
            x = screenW - ballSizePx - marginPx
            y = screenH / 2 - ballSizePx / 2
        }

        setupTouchListener(view, params)
        windowManager.addView(view, params)
        ballView = view
        layoutParams = params
        isAdded = true
    }

    /** 截屏或打开画板时暂时隐藏，不销毁位置 */
    fun setVisible(visible: Boolean) {
        ballView?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    /** 彻底移除悬浮球 */
    fun remove() {
        snapAnimator?.cancel()
        snapAnimator = null
        if (isAdded && ballView != null) {
            runCatching { windowManager.removeView(ballView) }
        }
        ballView = null
        layoutParams = null
        isAdded = false
    }

    private fun setupTouchListener(view: View, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var isDragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val (screenW, screenH) = getScreenSize()
                        val viewW = if (view.width > 0) view.width else dpToPx(56)
                        val viewH = if (view.height > 0) view.height else dpToPx(56)
                        params.x = (startX + dx).coerceIn(0, (screenW - viewW).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(0, (screenH - viewH).coerceAtLeast(0))
                        if (isAdded) {
                            windowManager.updateViewLayout(view, params)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isDragging) {
                        onBallClick()
                    } else {
                        snapToEdge(view, params)
                    }
                    true
                }

                else -> false
            }
        }
    }

    /** 松手后平滑吸附到较近的屏幕左侧或右侧 */
    private fun snapToEdge(view: View, params: WindowManager.LayoutParams) {
        val (screenW, _) = getScreenSize()
        val viewW = if (view.width > 0) view.width else dpToPx(56)
        val marginPx = dpToPx(12)
        val centerX = params.x + viewW / 2
        val targetX = if (centerX < screenW / 2) {
            marginPx
        } else {
            (screenW - viewW - marginPx).coerceAtLeast(marginPx)
        }

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 200L
            addUpdateListener { anim ->
                if (!isAdded) return@addUpdateListener
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }
}
