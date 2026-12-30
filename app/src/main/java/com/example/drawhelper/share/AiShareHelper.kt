package com.example.drawhelper.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.drawhelper.data.PromptPrefs
import java.io.File

/**
 * 分享工具：拼接提示词 -> 写入剪贴板兜底 -> 直接调起 Gemini App（未安装时回退系统分享）
 */
object AiShareHelper {

    // Google Gemini 官方 App 包名
    private const val GEMINI_PACKAGE = "com.google.android.apps.bard"

    fun shareToAi(context: Context, imageFile: File, userInput: String) {
        val defaultPrompt = PromptPrefs.getDefaultPrompt(context).trim()
        val extraQuestion = userInput.trim()

        val finalPrompt = when {
            defaultPrompt.isEmpty() -> extraQuestion
            extraQuestion.isEmpty() -> defaultPrompt
            else -> "$defaultPrompt\n\n$extraQuestion"
        }

        // 1. 先复制到系统剪贴板作为兜底（若 Gemini 只接收图片未自动填入文字，可直接粘贴）
        if (finalPrompt.isNotEmpty()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("绘画助手提示词", finalPrompt))
        }

        // 2. 生成 FileProvider 安全共享 Uri
        val imageUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            if (finalPrompt.isNotEmpty()) {
                putExtra(Intent.EXTRA_TEXT, finalPrompt)
            }
            clipData = ClipData.newUri(context.contentResolver, "圈选截图", imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        Toast.makeText(
            context,
            "提示词已复制到剪贴板，正在打开 Gemini...",
            Toast.LENGTH_SHORT
        ).show()

        // 3. 优先直接打开 Gemini App；如果失败再弹出系统分享菜单兜底
        try {
            context.grantUriPermission(
                GEMINI_PACKAGE,
                imageUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            sendIntent.setPackage(GEMINI_PACKAGE)
            context.startActivity(sendIntent)
        } catch (e: Exception) {
            sendIntent.setPackage(null)
            val chooser = Intent.createChooser(sendIntent, "选择要发送的 AI 软件").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }
    }
}
