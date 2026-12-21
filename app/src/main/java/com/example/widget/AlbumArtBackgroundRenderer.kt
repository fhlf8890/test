package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader

/**
 * Generates lightweight, frosted, rounded album-art background bitmaps for API 24+ widgets.
 * Uses a fast two-step downscale/upscale Gaussian-like blur plus a calibrated dark scrim so
 * synced lyrics and karaoke sweep remain crisp over both dark and bright album covers.
 */
object AlbumArtBackgroundRenderer {

    @Volatile
    private var cachedSourceId: Int = 0
    @Volatile
    private var cachedCardBg: Bitmap? = null
    @Volatile
    private var cachedSquareBg: Bitmap? = null
    @Volatile
    private var cachedPillBg: Bitmap? = null

    enum class Shape { CARD, SQUARE, PILL }

    fun getBackground(source: Bitmap?, shape: Shape): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) {
            return null
        }
        val genId = source.generationId
        if (genId != cachedSourceId) {
            synchronized(this) {
                if (genId != cachedSourceId) {
                    cachedCardBg = render(source, outW = 240, outH = 148, blurSize = 26, cornerPx = 30f)
                    cachedSquareBg = render(source, outW = 220, outH = 220, blurSize = 24, cornerPx = 30f)
                    cachedPillBg = render(source, outW = 280, outH = 88, blurSize = 22, cornerPx = 44f)
                    cachedSourceId = genId
                }
            }
        }
        return when (shape) {
            Shape.CARD -> cachedCardBg
            Shape.SQUARE -> cachedSquareBg
            Shape.PILL -> cachedPillBg
        }
    }

    private fun render(
        source: Bitmap,
        outW: Int,
        outH: Int,
        blurSize: Int,
        cornerPx: Float,
    ): Bitmap {
        // 1. Center-crop source to target aspect ratio before blurring (prevents stretching)
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        val dstRatio = outW.toFloat() / outH.toFloat()
        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int
        if (srcRatio > dstRatio) {
            cropH = source.height
            cropW = (cropH * dstRatio).toInt().coerceIn(1, source.width)
            cropX = (source.width - cropW) / 2
            cropY = 0
        } else {
            cropW = source.width
            cropH = (cropW / dstRatio).toInt().coerceIn(1, source.height)
            cropX = 0
            cropY = (source.height - cropH) / 2
        }

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        val smallH = (blurSize * outH / outW.toFloat()).toInt().coerceAtLeast(10)
        // 2. Smooth multi-pass downscale + bilinear upscale gives a clean frosted blur on API 24+
        val tiny = Bitmap.createScaledBitmap(cropped, blurSize, smallH, true)
        val blurred = Bitmap.createScaledBitmap(tiny, outW, outH, true)
        if (cropped !== source) cropped.recycle()
        if (tiny !== blurred) tiny.recycle()

        // 3. Draw into rounded output bitmap with a readable dark gradient scrim
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = Rect(0, 0, outW, outH)
        val rectF = RectF(rect)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.drawRoundRect(rectF, cornerPx, cornerPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(blurred, null, rect, paint)

        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            shader = LinearGradient(
                0f,
                0f,
                0f,
                outH.toFloat(),
                intArrayOf(
                    Color.argb(115, 10, 12, 16),
                    Color.argb(150, 10, 12, 16),
                    Color.argb(180, 10, 12, 16),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rectF, scrimPaint)
        blurred.recycle()
        return output
    }
}
