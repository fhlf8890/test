package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import com.example.data.model.AppFontOption
import com.example.data.model.KaraokeDirection
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetTextAlign
import com.example.ui.theme.resolveAndroidTypeface
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * Renders synced lyrics lines onto a tight, crisp Bitmap using bundled Google Font .ttf files
 * (or the Android system font when karaoke sweep is enabled) with a smooth progressive
 * feathered LinearGradient fill synced to the song's timing.
 */
object WidgetFontBitmapRenderer {

    private val typefaceCache = ConcurrentHashMap<AppFontOption, Typeface>()

    private fun getCachedTypeface(context: Context, option: AppFontOption): Typeface {
        return typefaceCache.getOrPut(option) {
            if (option == AppFontOption.SYSTEM) {
                Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            } else {
                resolveAndroidTypeface(context, option) ?: Typeface.DEFAULT
            }
        }
    }

    fun renderMainLyricsBitmap(
        context: Context,
        prev2: String?,
        prev1: String?,
        current: String,
        next1: String?,
        next2: String?,
        visibleLines: Int,
        fontOption: AppFontOption,
        fontSizeSp: Float,
        align: WidgetTextAlign,
        colors: ResolvedWidgetColors,
        sweepProgress: Float = 1f,
        sweepDirection: KaraokeDirection = KaraokeDirection.LTR,
        targetWidthDp: Float = 260f,
        prevLines: List<String> = emptyList(),
        nextLines: List<String> = emptyList(),
        targetHeightDp: Float = 0f,
    ): Bitmap {
        val dm = context.resources.displayMetrics
        val rawWidthFactor = (targetWidthDp / 260f).coerceIn(1f, 1.45f)
        val density = (dm.density / rawWidthFactor).coerceIn(1.15f, 1.85f)
        val scaleRatio = density / dm.density.coerceAtLeast(1f)
        val widthPx = (targetWidthDp * density).toInt().coerceIn(260, 600)
        val typeface = getCachedTypeface(context, fontOption)

        val currentSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSizeSp.coerceIn(12f, 30f), dm) * scaleRatio
        val nearSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, (fontSizeSp - 2.5f).coerceAtLeast(10.5f), dm) * scaleRatio
        val farSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, (fontSizeSp - 4.5f).coerceAtLeast(10f), dm) * scaleRatio

        val layoutAlign = if (align == WidgetTextAlign.CENTER) {
            Layout.Alignment.ALIGN_CENTER
        } else {
            Layout.Alignment.ALIGN_NORMAL
        }

        val currentPaintBold = fontOption != AppFontOption.SYSTEM
        val targetHeightPx = if (targetHeightDp > 0f) (targetHeightDp * density).toInt().coerceAtLeast(36) else 0
        val baseGapPx = ceil(4.5f * density).toInt()

        // Hard-cap at 5 lines (2 above + current + 2 below) so tall widgets stay clean and readable
        val requestedHalf = ((visibleLines.coerceAtMost(5) - 1) / 2).coerceIn(0, 2)
        val orderedPrev = (if (prevLines.isNotEmpty()) prevLines else listOfNotNull(prev2, prev1))
            .filter { it.isNotBlank() }
        val orderedNext = (if (nextLines.isNotEmpty()) nextLines else listOfNotNull(next1, next2))
            .filter { it.isNotBlank() }

        fun buildCandidate(half: Int, currentMaxLines: Int): List<Pair<Boolean, StaticLayout>> {
            val currentLayout = buildStaticLayout(
                text = current,
                widthPx = widthPx,
                typeface = typeface,
                sizePx = currentSizePx,
                color = colors.primaryTextColor,
                align = layoutAlign,
                bold = currentPaintBold,
                maxLines = currentMaxLines,
            )
            return buildList {
                val pSlice = if (half > 0) orderedPrev.takeLast(half) else emptyList()
                val nSlice = if (half > 0) orderedNext.take(half) else emptyList()
                pSlice.forEachIndexed { idx, line ->
                    val dist = pSlice.size - idx
                    val (sz, alpha, maxL) = if (dist == 1) {
                        Triple(nearSizePx, 0.78f, 2)
                    } else {
                        Triple(farSizePx, 0.52f, 1)
                    }
                    add(false to buildStaticLayout(line, widthPx, typeface, sz, withAlpha(colors.primaryTextColor, alpha), layoutAlign, false, maxL))
                }
                add(true to currentLayout)
                nSlice.forEachIndexed { idx, line ->
                    val dist = idx + 1
                    val (sz, alpha, maxL) = if (dist == 1) {
                        Triple(nearSizePx, 0.78f, 2)
                    } else {
                        Triple(farSizePx, 0.52f, 1)
                    }
                    add(false to buildStaticLayout(line, widthPx, typeface, sz, withAlpha(colors.primaryTextColor, alpha), layoutAlign, false, maxL))
                }
            }
        }

        fun measureHeight(rows: List<Pair<Boolean, StaticLayout>>): Int {
            val gapCount = (rows.size - 1).coerceAtLeast(0)
            return rows.sumOf { it.second.height } + gapCount * baseGapPx + 8
        }

        // Prevent ImageView fitCenter from ever shrinking the chosen font size on small widgets (like 2x2):
        // drop outer context lines first (5 -> 3 -> 1) before reducing wrapped lines of the active lyric.
        var half = requestedHalf
        var maxLinesForCurrent = if (half == 0) 3 else 2
        var rows = buildCandidate(half, maxLinesForCurrent)
        if (targetHeightPx > 0) {
            while (half > 0 && measureHeight(rows) > targetHeightPx) {
                half--
                maxLinesForCurrent = if (half == 0) 3 else 2
                rows = buildCandidate(half, maxLinesForCurrent)
            }
            if (measureHeight(rows) > targetHeightPx && maxLinesForCurrent > 2) {
                maxLinesForCurrent = 2
                rows = buildCandidate(0, maxLinesForCurrent)
            }
        }

        val contentHeight = rows.sumOf { it.second.height }
        val gapCount = (rows.size - 1).coerceAtLeast(0)
        // Gently breathe spacing so multi-line cards (including 2x2 with controls off) fill available height evenly
        val maxExtraGapDp = when {
            targetHeightDp >= 155f -> 12f
            targetHeightDp >= 110f -> 6f
            else -> 0f
        }
        val extraGapPx = if (maxExtraGapDp > 0f && gapCount > 0 && targetHeightPx > contentHeight + gapCount * baseGapPx + 10) {
            ((targetHeightPx - contentHeight - gapCount * baseGapPx - 10) / gapCount)
                .coerceIn(0, (maxExtraGapDp * density).toInt())
        } else {
            0
        }
        val gapPx = baseGapPx + extraGapPx
        val totalHeight = (contentHeight + gapCount * gapPx + 8)
            .coerceIn(32, 620)

        val bitmap = Bitmap.createBitmap(widthPx, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        var y = 4f
        rows.forEach { (isCurrent, layout) ->
            canvas.save()
            canvas.translate(0f, y)
            if (isCurrent && sweepProgress < 0.995f) {
                drawKaraokeStaticLayout(
                    canvas = canvas,
                    layout = layout,
                    widthPx = widthPx,
                    litColor = colors.primaryTextColor,
                    dimColor = withAlpha(colors.primaryTextColor, 0.36f),
                    progress = sweepProgress.coerceIn(0f, 1f),
                    direction = sweepDirection,
                )
            } else {
                layout.draw(canvas)
            }
            canvas.restore()
            y += layout.height + gapPx
        }
        return bitmap
    }

    fun renderMiniLyricBitmap(
        context: Context,
        current: String,
        fontOption: AppFontOption,
        fontSizeSp: Float,
        colors: ResolvedWidgetColors,
        sweepProgress: Float = 1f,
        sweepDirection: KaraokeDirection = KaraokeDirection.LTR,
        maxLines: Int = 1,
        targetWidthDp: Float = 200f,
    ): Bitmap {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceIn(1.25f, 2.0f)
        val scaleRatio = density / dm.density.coerceAtLeast(1f)
        val widthPx = (targetWidthDp * density).toInt().coerceIn(280, 440)
        val typeface = getCachedTypeface(context, fontOption)
        val sizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSizeSp.coerceIn(12f, 22f), dm) * scaleRatio

        val layout = buildStaticLayout(
            text = current,
            widthPx = widthPx,
            typeface = typeface,
            sizePx = sizePx,
            color = colors.primaryTextColor,
            align = Layout.Alignment.ALIGN_NORMAL,
            bold = fontOption != AppFontOption.SYSTEM,
            maxLines = maxLines.coerceIn(1, 2),
        )

        val heightPx = (layout.height + 6).coerceIn(24, 160)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        canvas.save()
        canvas.translate(0f, 3f)
        if (sweepProgress < 0.995f) {
            drawKaraokeStaticLayout(
                canvas = canvas,
                layout = layout,
                widthPx = widthPx,
                litColor = colors.primaryTextColor,
                dimColor = withAlpha(colors.primaryTextColor, 0.36f),
                progress = sweepProgress.coerceIn(0f, 1f),
                direction = sweepDirection,
            )
        } else {
            layout.draw(canvas)
        }
        canvas.restore()
        return bitmap
    }

    /**
     * Draws a StaticLayout with a silky feathered horizontal gradient sweep across every wrapped line
     * in sequence so multi-line lyrics light up smoothly in time with the music.
     */
    private fun drawKaraokeStaticLayout(
        canvas: Canvas,
        layout: StaticLayout,
        widthPx: Int,
        litColor: Int,
        dimColor: Int,
        progress: Float,
        direction: KaraokeDirection,
    ) {
        val lineCount = layout.lineCount
        if (lineCount <= 0) {
            layout.draw(canvas)
            return
        }
        val paint = layout.paint
        val lineWidths = FloatArray(lineCount) { i ->
            (layout.getLineRight(i) - layout.getLineLeft(i)).coerceAtLeast(1f)
        }
        val totalWidth = lineWidths.sum().coerceAtLeast(1f)
        var remaining = totalWidth * progress

        for (i in 0 until lineCount) {
            val left = layout.getLineLeft(i)
            val right = layout.getLineRight(i)
            val lineW = lineWidths[i]
            val lineFrac = (remaining / lineW).coerceIn(0f, 1f)
            remaining -= lineW

            val top = layout.getLineTop(i).toFloat()
            val bottom = layout.getLineBottom(i).toFloat()

            canvas.save()
            canvas.clipRect(0f, top, widthPx.toFloat(), bottom)
            when {
                lineFrac <= 0.001f -> {
                    paint.shader = null
                    paint.color = dimColor
                }
                lineFrac >= 0.999f -> {
                    paint.shader = null
                    paint.color = litColor
                }
                else -> {
                    val feather = 0.16f
                    val s1 = (lineFrac - feather).coerceIn(0f, 1f)
                    val s2 = (lineFrac + feather).coerceIn(s1, 1f)
                    val startX = if (direction == KaraokeDirection.LTR) left else right
                    val endX = if (direction == KaraokeDirection.LTR) right else left
                    paint.shader = LinearGradient(
                        startX,
                        0f,
                        endX,
                        0f,
                        intArrayOf(litColor, litColor, dimColor, dimColor),
                        floatArrayOf(0f, s1, s2, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
            }
            layout.draw(canvas)
            canvas.restore()
        }
        paint.shader = null
    }

    private fun buildStaticLayout(
        text: String,
        widthPx: Int,
        typeface: Typeface,
        sizePx: Float,
        color: Int,
        align: Layout.Alignment,
        bold: Boolean,
        maxLines: Int,
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            this.textSize = sizePx
            this.typeface = typeface
            if (bold) this.isFakeBoldText = true
        }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(align)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .setLineSpacing(2f, 1.05f)
            .build()
    }

    private fun withAlpha(color: Int, multiplier: Float): Int {
        val a = (Color.alpha(color) * multiplier.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }
}
