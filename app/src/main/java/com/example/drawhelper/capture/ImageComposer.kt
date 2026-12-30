package com.example.drawhelper.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.example.drawhelper.overlay.DrawingResult
import java.io.File
import java.io.FileOutputStream

/**
 * 图文合成器：将红/蓝圈路径按屏幕坐标合成到截屏 Bitmap 上，保存为本地缓存 PNG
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
            style = Paint.Style.STROKE
            strokeWidth = drawingResult.strokeWidthPx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.translate(drawingResult.offsetX.toFloat(), drawingResult.offsetY.toFloat())
        for (stroke in drawingResult.strokes) {
            paint.color = stroke.color
            canvas.drawPath(stroke.path, paint)
        }
        canvas.restore()

        val cacheDir = File(context.cacheDir, "captures").apply {
            if (!exists()) mkdirs()
        }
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
