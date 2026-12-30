package com.example.drawhelper.overlay

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import com.example.drawhelper.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import java.io.File

/**
 * 悬浮输入框控制器：展示带红圈的截图预览，并允许唤起软键盘输入修改要求
 */
class PromptInputDialogController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var dialogView: View? = null
    private var isAdded = false

    fun show(
        imageFile: File,
        onCancel: () -> Unit,
        onSend: (userInput: String) -> Unit
    ) {
        remove()

        val themedContext = ContextThemeWrapper(context, R.style.Theme_DrawHelper)
        val view = LayoutInflater.from(themedContext).inflate(R.layout.view_prompt_input_overlay, null)

        val ivPreview = view.findViewById<ImageView>(R.id.ivPreview)
        val etUserQuestion = view.findViewById<TextInputEditText>(R.id.etUserQuestion)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnDialogCancel)
        val btnSend = view.findViewById<MaterialButton>(R.id.btnSendToAi)

        // 加载降采样缩略图用于预览，节省内存
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        val previewBitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
        ivPreview.setImageBitmap(previewBitmap)

        btnCancel.setOnClickListener {
            hideKeyboard(etUserQuestion)
            remove()
            onCancel()
        }

        btnSend.setOnClickListener {
            val input = etUserQuestion.text?.toString().orEmpty()
            hideKeyboard(etUserQuestion)
            remove()
            onSend(input)
        }

        // 不加 FLAG_NOT_FOCUSABLE，确保输入框可以正常获取焦点并弹出软键盘
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            0,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        windowManager.addView(view, params)
        dialogView = view
        isAdded = true
    }

    fun remove() {
        if (isAdded && dialogView != null) {
            runCatching { windowManager.removeView(dialogView) }
        }
        dialogView = null
        isAdded = false
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
