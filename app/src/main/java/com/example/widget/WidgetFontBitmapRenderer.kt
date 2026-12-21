package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import com.example.data.model.AppFontOption
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetTextAlign
import com.example.ui.theme.resolveAndroidTypeface
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * Renders synced lyrics lines onto a tight, crisp Bitmap using bundled Google Font .ttf files
 * so custom fonts (Plus Jakarta Sans, Poppins, Playfair Display, etc.) work identically on
 * every Android home screen launcher without relying on RemoteViews font restrictions.
 */
object WidgetFontBitmapRenderer {

    private val typefaceCache = ConcurrentHashMap<AppFontOption, Typeface>()

    private fun getCachedTypeface(context: Context, option: AppFontOption): Typeface {
        return typefaceCache.getOrPut(option) {
            resolveAndroidTypeface(context, option) ?: Typeface.DEFAULT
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
    ): Bitmap {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceIn(1.5f, 3.0f)
        // Compact width keeps Binder IPC fast while remaining razor sharp on 4-column widgets
        val widthPx = (280f * density).toInt().coerceIn(420, 780)
        val typeface = getCachedTypeface(context, fontOption)

        val currentSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSizeSp.coerceIn(12f, 22f), dm)
        val nearSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, (fontSizeSp - 3f).coerceAtLeast(10f), dm)
        val farSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, (fontSizeSp - 4f).coerceAtLeast(9.5f), dm)

        val layoutAlign = if (align == WidgetTextAlign.CENTER) {
            Layout.Alignment.ALIGN_CENTER
        } else {
            Layout.Alignment.ALIGN_NORMAL
        }

        val rows = buildList {
            if (visibleLines >= 5 && !prev2.isNullOrBlank()) {
                add(buildStaticLayout(prev2, widthPx, typeface, farSizePx, withAlpha(colors.mutedTextColor, 0.55f), layoutAlign, false, 1))
            }
            if (visibleLines >= 3 && !prev1.isNullOrBlank()) {
                add(buildStaticLayout(prev1, widthPx, typeface, nearSizePx, colors.mutedTextColor, layoutAlign, false, 1))
            }
            add(buildStaticLayout(current, widthPx, typeface, currentSizePx, colors.primaryTextColor, layoutAlign, true, 2))
            if (visibleLines >= 3 && !next1.isNullOrBlank()) {
                add(buildStaticLayout(next1, widthPx, typeface, nearSizePx, colors.mutedTextColor, layoutAlign, false, 1))
            }
            if (visibleLines >= 5 && !next2.isNullOrBlank()) {
                add(buildStaticLayout(next2, widthPx, typeface, farSizePx, withAlpha(colors.mutedTextColor, 0.55f), layoutAlign, false, 1))
            }
        }

        val gapPx = ceil(4f * density).toInt()
        val totalHeight = (rows.sumOf { it.height } + (rows.size - 1).coerceAtLeast(0) * gapPx + 8)
            .coerceIn(32, 520)

        val bitmap = Bitmap.createBitmap(widthPx, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        var y = 4f
        rows.forEach { layout ->
            canvas.save()
            canvas.translate(0f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + gapPx
        }
        return bitmap
    }

    fun renderMiniLyricBitmap(
        context: Context,
        current: String,
        fontOption: AppFontOption,
        colors: ResolvedWidgetColors,
    ): Bitmap {
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceIn(1.5f, 3.0f)
        val widthPx = (200f * density).toInt().coerceIn(320, 600)
        val typeface = getCachedTypeface(context, fontOption)
        val sizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, dm)

        val layout = buildStaticLayout(
            text = current,
            widthPx = widthPx,
            typeface = typeface,
            sizePx = sizePx,
            color = colors.primaryTextColor,
            align = Layout.Alignment.ALIGN_NORMAL,
            bold = true,
            maxLines = 1,
        )

        val heightPx = (layout.height + 6).coerceIn(24, 96)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        canvas.save()
        canvas.translate(0f, 3f)
        layout.draw(canvas)
        canvas.restore()
        return bitmap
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
