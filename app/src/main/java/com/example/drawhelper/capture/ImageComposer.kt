package com.example.drawhelper.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.drawhelper.overlay.DrawingResult
import java.io.File
import java.io.FileOutputStream

/**
 * 图文合成器：将红圈路径按屏幕坐标合成到截屏 Bitmap 上，保存为本地缓存 PNG
 */
object ImageComposer {

    fun composeAndSave(
        context: Context,
        screenshot: Bitmap,
        drawingResult: DrawingResult
    ): File {
        val mutableBitmap = screenshot.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutableBitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFF2D2D")
            style = Paint.Style.STROKE
            strokeWidth = drawingResult.strokeWidthPx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // 按画板在物理屏幕上的偏移平移画布，确保红圈位置不偏移
        canvas.save()
        canvas.translate(drawingResult.offsetX.toFloat(), drawingResult.offsetY.toFloat())
        for (path in drawingResult.strokes) {
            canvas.drawPath(path, paint)
        }
        canvas.restore()

        // 保存到 cacheDir/captures/（与 file_paths.xml 中配置的路径完全一致）
        val cacheDir = File(context.cacheDir, "captures").apply {
            if (!exists()) mkdirs()
        }
        // 顺手清理旧缓存图，避免越积越多
        cacheDir.listFiles()?.forEach { oldFile ->
            runCatching { oldFile.delete() }
        }

        val outFile = File(cacheDir, "capture_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            mutableBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            fos.flush()
        }
        mutableBitmap.recycle()

        return outFile
    }
}
