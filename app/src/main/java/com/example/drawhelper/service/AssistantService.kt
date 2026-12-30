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
import com.example.drawhelper.overlay.DrawingOverlayController
import com.example.drawhelper.overlay.DrawingResult
import com.example.drawhelper.overlay.FloatingBallController
import com.example.drawhelper.ui.MainActivity

/**
 * 核心前台服务：持有 MediaProjection 会话，串联悬浮球与全屏画板
 */
class AssistantService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var floatingBallController: FloatingBallController? = null
    private var drawingOverlayController: DrawingOverlayController? = null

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
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
            mediaProjection = projection
        }

        // 3. 初始化画板控制器
        if (drawingOverlayController == null) {
            drawingOverlayController = DrawingOverlayController(
                context = this,
                onCancel = {
                    floatingBallController?.setVisible(true)
                },
                onConfirm = { result ->
                    handleDrawingConfirmed(result)
                }
            )
        }

        // 4. 显示悬浮球，点击后打开全屏透明画板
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

    /** 画板点击“下一步”后的处理（第三步会在这里接入截屏与红圈合成） */
    private fun handleDrawingConfirmed(result: DrawingResult) {
        Toast.makeText(
            this,
            "已确认圈选（共 ${result.strokes.size} 笔）！第三步将接入截屏合成",
            Toast.LENGTH_SHORT
        ).show()
        floatingBallController?.setVisible(true)
    }

    override fun onDestroy() {
        isRunning = false
        drawingOverlayController?.remove()
        drawingOverlayController = null
        floatingBallController?.remove()
        floatingBallController = null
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
