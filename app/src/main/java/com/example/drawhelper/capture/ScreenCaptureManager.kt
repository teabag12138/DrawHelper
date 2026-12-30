package com.example.drawhelper.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 屏幕捕捉管理器：复用已授权的 MediaProjection 按需截取单帧画面
 */
class ScreenCaptureManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private fun ensureCaptureHandler(): Handler {
        if (captureThread == null || captureThread?.isAlive != true) {
            captureThread = HandlerThread("DrawHelperCaptureThread").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
        }
        return captureHandler!!
    }

    /**
     * 截取一帧当前屏幕
     */
    fun captureOnce(
        mediaProjection: MediaProjection,
        onSuccess: (Bitmap) -> Unit,
        onError: (String) -> Unit
    ) {
        val (width, height, densityDpi) = getRealScreenMetrics()
        if (width <= 0 || height <= 0) {
            onError("无法获取屏幕尺寸")
            return
        }

        val bgHandler = ensureCaptureHandler()
        val captured = AtomicBoolean(false)
        var imageReader: ImageReader? = null
        var virtualDisplay: VirtualDisplay? = null

        fun cleanup() {
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.setOnImageAvailableListener(null, null) }
            runCatching { imageReader?.close() }
            virtualDisplay = null
            imageReader = null
        }

        // 超时兜底（3 秒内没拿到画面就释放资源并提示）
        val timeoutRunnable = Runnable {
            if (captured.compareAndSet(false, true)) {
                cleanup()
                mainHandler.post { onError("截屏超时，请重新点击悬浮球重试") }
            }
        }
        bgHandler.postDelayed(timeoutRunnable, 3000L)

        try {
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                if (!captured.compareAndSet(false, true)) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                bgHandler.removeCallbacks(timeoutRunnable)

                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width

                    val rawBitmap = Bitmap.createBitmap(
                        width + rowPadding / pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    image.close()

                    val finalBitmap = if (rowPadding == 0) {
                        rawBitmap
                    } else {
                        Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also {
                            rawBitmap.recycle()
                        }
                    }

                    cleanup()
                    mainHandler.post { onSuccess(finalBitmap) }
                } catch (e: Exception) {
                    runCatching { image.close() }
                    cleanup()
                    mainHandler.post { onError("截屏解析失败：${e.message}") }
                }
            }, bgHandler)

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "DrawHelperCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                bgHandler
            )
        } catch (e: Exception) {
            if (captured.compareAndSet(false, true)) {
                bgHandler.removeCallbacks(timeoutRunnable)
                cleanup()
                mainHandler.post { onError("启动截屏失败：${e.message}") }
            }
        }
    }

    /** 释放后台线程 */
    fun release() {
        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
    }

    private fun getRealScreenMetrics(): Triple<Int, Int, Int> {
        val densityDpi = context.resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), densityDpi)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Triple(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
        }
    }
}
