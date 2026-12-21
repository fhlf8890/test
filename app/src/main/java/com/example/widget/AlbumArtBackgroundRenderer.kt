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
 * Generates crisp, silky frosted album-art background bitmaps for API 24+ widgets.
 * Uses a fast two-pass sliding-window box blur on full output resolution (no blocky
 * tiny-bitmap downscale/upscale mosaic) plus a calibrated dark gradient scrim so lyrics
 * stay vivid and legible over both bright and dark album covers.
 */
object AlbumArtBackgroundRenderer {

    @Volatile
    private var cachedRawSourceId: Int = 0
    @Volatile
    private var cachedRoundedId: Int = 0
    @Volatile
    private var cachedCardBg: Bitmap? = null
    @Volatile
    private var cachedSquareBg: Bitmap? = null
    @Volatile
    private var cachedPillBg: Bitmap? = null

    enum class Shape { CARD, SQUARE, PILL }

    /**
     * Pre-renders backgrounds from the original unrounded high-res album artwork
     * so widgets and previews never blur an already-shrunk rounded thumbnail.
     */
    fun prepareFromRaw(rawSource: Bitmap?, roundedGenId: Int) {
        if (rawSource == null || rawSource.isRecycled || rawSource.width <= 0 || rawSource.height <= 0) {
            clearCache()
            return
        }
        val rawId = rawSource.generationId
        if (rawId == cachedRawSourceId && roundedGenId == cachedRoundedId && cachedCardBg != null) {
            return
        }
        synchronized(this) {
            if (rawId == cachedRawSourceId && roundedGenId == cachedRoundedId && cachedCardBg != null) {
                return
            }
            cachedCardBg = render(rawSource, outW = 320, outH = 198, blurRadius = 11, cornerPx = 38f)
            cachedSquareBg = render(rawSource, outW = 288, outH = 288, blurRadius = 11, cornerPx = 38f)
            cachedPillBg = render(rawSource, outW = 320, outH = 100, blurRadius = 9, cornerPx = 50f)
            cachedRawSourceId = rawId
            cachedRoundedId = roundedGenId
        }
    }

    fun clearCache() {
        synchronized(this) {
            cachedRawSourceId = 0
            cachedRoundedId = 0
            cachedCardBg = null
            cachedSquareBg = null
            cachedPillBg = null
        }
    }

    fun getBackground(source: Bitmap?, shape: Shape): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) {
            return null
        }
        val genId = source.generationId
        if (genId != cachedRoundedId && genId != cachedRawSourceId) {
            synchronized(this) {
                if (genId != cachedRoundedId && genId != cachedRawSourceId) {
                    cachedCardBg = render(source, outW = 320, outH = 198, blurRadius = 11, cornerPx = 38f)
                    cachedSquareBg = render(source, outW = 288, outH = 288, blurRadius = 11, cornerPx = 38f)
                    cachedPillBg = render(source, outW = 320, outH = 100, blurRadius = 9, cornerPx = 50f)
                    cachedRawSourceId = genId
                    cachedRoundedId = genId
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
        blurRadius: Int,
        cornerPx: Float,
    ): Bitmap {
        // 1. Center-crop source to target aspect ratio before scaling (prevents stretching)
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
        val scaledRaw = Bitmap.createScaledBitmap(cropped, outW, outH, true)
        if (cropped !== source && cropped !== scaledRaw) cropped.recycle()
        val scaled = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            scaledRaw.config == Bitmap.Config.HARDWARE
        ) {
            scaledRaw.copy(Bitmap.Config.ARGB_8888, false).also { scaledRaw.recycle() }
        } else {
            scaledRaw
        }

        // 2. Smooth 2-pass sliding-window box blur on full output resolution (zero blocky pixels)
        val blurred = fastBoxBlur(scaled, radius = blurRadius, passes = 2)
        if (scaled !== blurred) scaled.recycle()

        // 3. Draw into rounded output bitmap with a subtle dark gradient scrim for lyric clarity
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = Rect(0, 0, outW, outH)
        val rectF = RectF(rect)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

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
                    Color.argb(85, 10, 12, 16),
                    Color.argb(120, 10, 12, 16),
                    Color.argb(158, 10, 12, 16),
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rectF, scrimPaint)
        blurred.recycle()
        return output
    }

    /**
     * O(W*H) separable box blur (horizontal + vertical per pass).
     * 2 passes approximate a smooth Gaussian blur cleanly on all API 24+ devices.
     */
    private fun fastBoxBlur(source: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = source.width
        val h = source.height
        val safeR = radius.coerceIn(1, minOf(w, h) / 4)
        val div = safeR * 2 + 1
        var src = IntArray(w * h)
        var tmp = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOff = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -safeR..safeR) {
                    val x = i.coerceIn(0, w - 1)
                    val p = src[rowOff + x]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (x in 0 until w) {
                    tmp[rowOff + x] = (0xFF shl 24) or
                        ((rSum / div) shl 16) or
                        ((gSum / div) shl 8) or
                        (bSum / div)
                    val outX = (x - safeR).coerceIn(0, w - 1)
                    val inX = (x + safeR + 1).coerceIn(0, w - 1)
                    val pOut = src[rowOff + outX]
                    val pIn = src[rowOff + inX]
                    rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                    gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -safeR..safeR) {
                    val y = i.coerceIn(0, h - 1)
                    val p = tmp[y * w + x]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (y in 0 until h) {
                    src[y * w + x] = (0xFF shl 24) or
                        ((rSum / div) shl 16) or
                        ((gSum / div) shl 8) or
                        (bSum / div)
                    val outY = (y - safeR).coerceIn(0, h - 1)
                    val inY = (y + safeR + 1).coerceIn(0, h - 1)
                    val pOut = tmp[outY * w + x]
                    val pIn = tmp[inY * w + x]
                    rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                    gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                    bSum += (pIn and 0xFF) - (pOut and 0xFF)
                }
            }
        }
        return Bitmap.createBitmap(src, w, h, Bitmap.Config.ARGB_8888)
    }
}
