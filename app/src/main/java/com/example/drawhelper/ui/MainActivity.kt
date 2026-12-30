package com.example.drawhelper.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.drawhelper.data.PromptPrefs
import com.example.drawhelper.databinding.ActivityMainBinding
import com.example.drawhelper.service.AssistantService

/**
 * 主操作面板：负责申请权限、启停悬浮球服务、配置默认提示词
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    // 接收系统截屏授权结果
    private val screenCaptureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                startAssistantService(result.resultCode, result.data!!)
            } else {
                Toast.makeText(this, "你取消了截屏授权，无法启动悬浮球", Toast.LENGTH_SHORT).show()
            }
        }

    // Android 13+ 通知权限申请
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // 无论是否允许通知，都继续去申请截屏权限
            requestScreenCapture()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 加载已保存的默认提示词
        binding.etDefaultPrompt.setText(PromptPrefs.getDefaultPrompt(this))

        // 1. 申请/检查悬浮窗权限
        binding.btnOverlayPermission.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "悬浮窗权限已开启", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }

        // 2. 启动悬浮球服务（先查悬浮窗权限，再查通知权限，最后申请截屏权限）
        binding.btnStartService.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "请先点击上方按钮开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // 启动前顺手保存一下当前提示词
            saveCurrentPrompt(showToast = false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                requestScreenCapture()
            }
        }

        // 3. 停止服务
        binding.btnStopService.setOnClickListener {
            stopService(Intent(this, AssistantService::class.java))
            Toast.makeText(this, "悬浮球服务已停止", Toast.LENGTH_SHORT).show()
            binding.root.postDelayed({ refreshStatus() }, 200L)
        }

        // 4. 保存默认提示词
        binding.btnSavePrompt.setOnClickListener {
            saveCurrentPrompt(showToast = true)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun startAssistantService(resultCode: Int, data: Intent) {
        val serviceIntent = Intent(this, AssistantService::class.java).apply {
            putExtra(AssistantService.EXTRA_RESULT_CODE, resultCode)
            putExtra(AssistantService.EXTRA_RESULT_DATA, data)
        }
        ContextCompat.startForegroundService(this, serviceIntent)
        Toast.makeText(this, "悬浮球已启动！", Toast.LENGTH_SHORT).show()
        binding.root.postDelayed({ refreshStatus() }, 300L)
    }

    private fun saveCurrentPrompt(showToast: Boolean) {
        val text = binding.etDefaultPrompt.text?.toString().orEmpty()
        PromptPrefs.saveDefaultPrompt(this, text)
        if (showToast) {
            Toast.makeText(this, "默认提示词已保存", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshStatus() {
        val overlayOk = if (Settings.canDrawOverlays(this)) "已开启" else "未开启"
        val serviceState = if (AssistantService.isRunning) "运行中" else "未启动"
        binding.tvStatus.text = "悬浮窗权限：$overlayOk  |  服务状态：$serviceState"
    }
}
