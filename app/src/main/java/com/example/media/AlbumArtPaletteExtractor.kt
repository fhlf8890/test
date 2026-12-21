package com.example.media

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.example.data.model.ResolvedWidgetColors
import kotlin.math.abs

/**
 * Lightweight, zero-dependency album art color extractor.
 * Buckets pixels by hue weighted by saturation so muted dark/white backgrounds
 * don't drown out the cover's signature accent color, then builds a cohesive
 * high-contrast Material 3 surface + accent palette.
 */
object AlbumArtPaletteExtractor {

    fun extract(bitmap: Bitmap?): ResolvedWidgetColors? {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return null
        }

        val sampleSize = 24
        val small = try {
            Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
        } catch (_: Exception) {
            return null
        }

        val hueWeights = FloatArray(12)
        val hueSums = FloatArray(12)
        val satSums = FloatArray(12)
        val hsv = FloatArray(3)

        var totalR = 0L
        var totalG = 0L
        var totalB = 0L
        var count = 0

        for (y in 0 until small.height) {
            for (x in 0 until small.width) {
                val pixel = small.getPixel(x, y)
                val a = Color.alpha(pixel)
                if (a < 128) continue
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                totalR += r
                totalG += g
                totalB += b
                count++

                Color.RGBToHSV(r, g, b, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val value = hsv[2]

                // Favor vibrant mid-tones for the cover's signature hue
                if (value in 0.14f..0.96f && sat > 0.15f) {
                    val bucket = ((hue / 30f).toInt()).coerceIn(0, 11)
                    val weight = sat * sat * (1f - abs(value - 0.58f))
                    hueWeights[bucket] += weight
                    hueSums[bucket] += hue * weight
                    satSums[bucket] += sat * weight
                }
            }
        }

        if (small !== bitmap) {
            small.recycle()
        }
        if (count == 0) return null

        var bestBucket = -1
        var bestWeight = 0f
        for (i in hueWeights.indices) {
            if (hueWeights[i] > bestWeight) {
                bestWeight = hueWeights[i]
                bestBucket = i
            }
        }

        val dominantHue: Float
        val accentSat: Float
        if (bestBucket >= 0 && bestWeight > 0.05f) {
            dominantHue = (hueSums[bestBucket] / bestWeight).coerceIn(0f, 360f)
            accentSat = (satSums[bestBucket] / bestWeight).coerceIn(0.38f, 0.78f)
        } else {
            // Mostly monochrome cover art — gently tint neutral charcoal with average color
            val avgHsv = FloatArray(3)
            Color.RGBToHSV(
                (totalR / count).toInt().coerceIn(0, 255),
                (totalG / count).toInt().coerceIn(0, 255),
                (totalB / count).toInt().coerceIn(0, 255),
                avgHsv,
            )
            dominantHue = avgHsv[0]
            accentSat = avgHsv[1].coerceIn(0.08f, 0.25f)
        }

        // Rich, deep tinted background guarantees crisp lyric readability on any cover art
        val bgColor = Color.HSVToColor(floatArrayOf(dominantHue, (accentSat * 0.42f).coerceIn(0.08f, 0.36f), 0.16f))
        val surfaceColor = Color.HSVToColor(floatArrayOf(dominantHue, (accentSat * 0.38f).coerceIn(0.10f, 0.34f), 0.24f))
        val accentColor = Color.HSVToColor(floatArrayOf(dominantHue, accentSat.coerceIn(0.28f, 0.72f), 0.92f))

        val primaryText = Color.parseColor("#F7F5F2")
        val mutedText = Color.argb(176, 247, 245, 242)
        val onAccent = if (ColorUtils.calculateLuminance(accentColor) > 0.55) {
            Color.parseColor("#161414")
        } else {
            Color.parseColor("#FFFFFF")
        }

        return ResolvedWidgetColors(
            backgroundColor = bgColor,
            surfaceColor = surfaceColor,
            primaryTextColor = primaryText,
            mutedTextColor = mutedText,
            accentColor = accentColor,
            onAccentColor = onAccent,
            isLight = false,
        )
    }
}
