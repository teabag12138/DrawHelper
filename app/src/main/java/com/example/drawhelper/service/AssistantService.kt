package com.example.drawhelper.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.example.drawhelper.capture.ImageComposer
import com.example.drawhelper.capture.ScreenCaptureManager
import com.example.drawhelper.overlay.DrawingOverlayController
import com.example.drawhelper.overlay.DrawingResult
import com.example.drawhelper.overlay.FloatingBallController
import com.example.drawhelper.overlay.PromptInputDialogController
import com.example.drawhelper.share.AiShareHelper
import com.example.drawhelper.ui.MainActivity

/**
 * 核心前台服务：串联「悬浮球 -> 透明画板 -> 截屏合成 -> 悬浮输入框 -> 分享给 AI」完整流程
 */
class AssistantService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var floatingBallController: FloatingBallController? = null
    private var drawingOverlayController: DrawingOverlayController? = null
    private var promptInputController: PromptInputDialogController? = null
    private var screenCaptureManager: ScreenCaptureManager? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Toast.makeText(applicationContext, "截屏权限已停止，悬浮球已关闭", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // 1. Android 14+ 必须先调用 startForeground，再获取 MediaProjection
        createNotificationChannel()
        val notification = buildNotification()
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)

        // 2. 获取并保存 MediaProjection（整个服务期间复用）
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData = intent?.let {
            IntentCompat.getParcelableExtra(it, EXTRA_RESULT_DATA, Intent::class.java)
        }

        if (mediaProjection == null) {
            if (resultCode != Activity.RESULT_OK || resultData == null) {
                Toast.makeText(this, "未获取到截屏授权，服务已退出", Toast.LENGTH_SHORT).show()
                stopSelf()
                return START_NOT_STICKY
            }
            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                Toast.makeText(this, "初始化截屏失败，请重试", Toast.LENGTH_SHORT).show()
                stopSelf()
                return START_NOT_STICKY
            }
            projection.registerCallback(projectionCallback, mainHandler)
            mediaProjection = projection
        }

        // 3. 初始化各功能模块
        if (screenCaptureManager == null) {
            screenCaptureManager = ScreenCaptureManager(this)
        }
        if (promptInputController == null) {
            promptInputController = PromptInputDialogController(this)
        }
        if (drawingOverlayController == null) {
            drawingOverlayController = DrawingOverlayController(
                context = this,
                onCancel = {
                    floatingBallController?.setVisible(true)
                },
                onConfirm = { result ->
                    captureAndCompose(result)
                }
            )
        }

        // 4. 显示悬浮球，点击后隐藏悬浮球并打开全屏透明画板
        if (floatingBallController == null) {
            floatingBallController = FloatingBallController(this) {
                floatingBallController?.setVisible(false)
                drawingOverlayController?.show()
            }
        }
        floatingBallController?.show()
        isRunning = true

        return START_NOT_STICKY
    }

    /**
     * 隐藏画板和悬浮球后延迟 120ms 截屏，合成红圈并弹出输入框
     */
    private fun captureAndCompose(drawingResult: DrawingResult) {
        val projection = mediaProjection
        if (projection == null) {
            Toast.makeText(this, "截屏权限已失效，请重新启动服务", Toast.LENGTH_SHORT).show()
            floatingBallController?.setVisible(true)
            return
        }

        // 延迟 120ms 确保画板和按钮已经完全从屏幕上消失，再截取干净画面
        mainHandler.postDelayed({
            screenCaptureManager?.captureOnce(
                mediaProjection = projection,
                onSuccess = { screenshotBitmap ->
                    // 在子线程合成红圈并保存 PNG，避免卡顿主线程
                    Thread {
                        try {
                            val composedFile =
                                ImageComposer.composeAndSave(this, screenshotBitmap, drawingResult)
                            screenshotBitmap.recycle()

                            mainHandler.post {
                                promptInputController?.show(
                                    imageFile = composedFile,
                                    onCancel = {
                                        floatingBallController?.setVisible(true)
                                    },
                                    onSend = { userQuestion ->
                                        AiShareHelper.shareToAi(this, composedFile, userQuestion)
                                        floatingBallController?.setVisible(true)
                                    }
                                )
                            }
                        } catch (e: Exception) {
                            screenshotBitmap.recycle()
                            mainHandler.post {
                                Toast.makeText(this, "图片合成失败：${e.message}", Toast.LENGTH_SHORT).show()
                                floatingBallController?.setVisible(true)
                            }
                        }
                    }.start()
                },
                onError = { msg ->
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    floatingBallController?.setVisible(true)
                }
            )
        }, 120L)
    }

    override fun onDestroy() {
        isRunning = false
        promptInputController?.remove()
        promptInputController = null
        drawingOverlayController?.remove()
        drawingOverlayController = null
        floatingBallController?.remove()
        floatingBallController = null
        screenCaptureManager?.release()
        screenCaptureManager = null
        mediaProjection?.unregisterCallback(projectionCallback)
        mediaProjection?.stop()
        mediaProjection = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "绘画助手后台服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "用于保持悬浮球和截屏能力正常运行"
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("绘画助手运行中")
            .setContentText("点击悬浮球即可圈选画面")
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "draw_helper_service_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_STOP = "com.example.drawhelper.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
