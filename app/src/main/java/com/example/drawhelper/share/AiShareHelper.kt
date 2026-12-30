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
 * 分享工具：拼接提示词 -> 写入剪贴板兜底 -> 通过 FileProvider + ACTION_SEND 分享给 AI
 */
object AiShareHelper {

    fun shareToAi(context: Context, imageFile: File, userInput: String) {
        val defaultPrompt = PromptPrefs.getDefaultPrompt(context).trim()
        val extraQuestion = userInput.trim()

        val finalPrompt = when {
            defaultPrompt.isEmpty() -> extraQuestion
            extraQuestion.isEmpty() -> defaultPrompt
            else -> "$defaultPrompt\n\n$extraQuestion"
        }

        // 1. 先复制到系统剪贴板作为兜底（部分 AI App 接收图片分享时会忽略文字，可直接粘贴）
        if (finalPrompt.isNotEmpty()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("绘画助手提示词", finalPrompt))
        }

        // 2. 生成安全共享的 FileProvider Uri
        val imageUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )

        // 3. 构造系统分享 Intent（同时携带图片与文字，并附带 ClipData 保证 Android 10+ 权限和预览正常）
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            if (finalPrompt.isNotEmpty()) {
                putExtra(Intent.EXTRA_TEXT, finalPrompt)
            }
            clipData = ClipData.newUri(context.contentResolver, "圈选截图", imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(sendIntent, "选择要发送的 AI 软件").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        Toast.makeText(
            context,
            "提示词已复制到剪贴板，若 AI 未自动填入可直接粘贴",
            Toast.LENGTH_LONG
        ).show()

        context.startActivity(chooser)
    }
}
