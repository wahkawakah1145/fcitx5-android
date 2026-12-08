/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.google.android.material.color.MaterialColors
import org.fcitx.fcitx5.android.R
import splitties.dimensions.dp
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

/**
 * Custom MD3-styled Word Cloud view that places frequent words along an Archimedean spiral
 * with bounding-box collision detection.
 */
class WordCloudView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class PlacedWord(
        val text: String,
        val x: Float,
        val y: Float,
        val textSizePx: Float,
        val color: Int,
        val bold: Boolean
    )

    private var entries: List<Pair<String, Int>> = emptyList()
    private val placedWords = mutableListOf<PlacedWord>()
    private var emptyMessage: String = context.getString(R.string.typing_stats_empty_cloud)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private val palette: IntArray by lazy {
        val primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, 0xFF6750A4.toInt())
        val secondary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondary, 0xFF625B71.toInt())
        val tertiary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, 0xFF7D5260.toInt())
        intArrayOf(
            primary,
            tertiary,
            secondary,
            0xFF00796B.toInt(),
            0xFF1976D2.toInt(),
            0xFFD84315.toInt(),
            0xFF6A1B9A.toInt(),
            0xFF2E7D32.toInt()
        )
    }

    fun setWords(wordFreq: Map<String, Int>, maxWords: Int = 48) {
        entries = wordFreq.entries
            .sortedByDescending { it.value }
            .take(maxWords)
            .map { it.key to it.value }
        layoutWords(width, height)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutWords(w, h)
    }

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

    private fun layoutWords(w: Int, h: Int) {
        placedWords.clear()
        if (w <= 0 || h <= 0 || entries.isEmpty()) return

        val pad = dp(12).toFloat()
        val usableLeft = pad
        val usableTop = pad
        val usableRight = w - pad
        val usableBottom = h - pad
        if (usableRight <= usableLeft || usableBottom <= usableTop) return

        val centerX = w * 0.5f
        val centerY = h * 0.5f
        val maxFreq = entries.first().second.coerceAtLeast(1)
        val minFreq = entries.last().second.coerceAtLeast(1)
        val minSizePx = spToPx(12f)
        val maxSizePx = spToPx(34f)
        val gap = dp(4).toFloat()

        val occupied = ArrayList<RectF>(entries.size)
        val candidateRect = RectF()
        val aspect = (w.toFloat() / h.toFloat()).coerceIn(0.8f, 2.2f)

        entries.forEachIndexed { index, (word, freq) ->
            val norm = if (maxFreq == minFreq) {
                1f - index.toFloat() / entries.size.coerceAtLeast(1)
            } else {
                (ln(freq.toDouble() + 1.0) - ln(minFreq.toDouble() + 1.0)).toFloat() /
                    (ln(maxFreq.toDouble() + 1.0) - ln(minFreq.toDouble() + 1.0)).toFloat()
            }.coerceIn(0f, 1f)

            val sizePx = minSizePx + (maxSizePx - minSizePx) * norm
            val isBold = index < 8
            paint.textSize = sizePx
            paint.typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val textW = paint.measureText(word)
            val fm = paint.fontMetrics
            val textH = fm.descent - fm.ascent

            val halfW = textW * 0.5f + gap
            val halfH = textH * 0.5f + gap

            var placed = false
            var angle = (index * 2.39996f) // golden angle offset per word
            var radius = 0f
            val maxSteps = 260
            for (step in 0 until maxSteps) {
                val cx = centerX + radius * cos(angle) * aspect
                val cy = centerY + radius * sin(angle)
                candidateRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)

                if (candidateRect.left >= usableLeft &&
                    candidateRect.right <= usableRight &&
                    candidateRect.top >= usableTop &&
                    candidateRect.bottom <= usableBottom
                ) {
                    var collides = false
                    for (existing in occupied) {
                        if (RectF.intersects(existing, candidateRect)) {
                            collides = true
                            break
                        }
                    }
                    if (!collides) {
                        occupied.add(RectF(candidateRect))
                        val baselineY = cy - (fm.ascent + fm.descent) * 0.5f
                        placedWords.add(
                            PlacedWord(
                                text = word,
                                x = cx,
                                y = baselineY,
                                textSizePx = sizePx,
                                color = palette[index % palette.size],
                                bold = isBold
                            )
                        )
                        placed = true
                        break
                    }
                }
                angle += 0.35f
                radius += dp(1.5f) * 0.5f
            }
            if (!placed && placedWords.isEmpty()) {
                // Always show at least the top word centered
                val baselineY = centerY - (fm.ascent + fm.descent) * 0.5f
                placedWords.add(
                    PlacedWord(
                        text = word,
                        x = centerX,
                        y = baselineY,
                        textSizePx = sizePx.coerceAtMost(spToPx(24f)),
                        color = palette[0],
                        bold = true
                    )
                )
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (placedWords.isEmpty()) {
            paint.textSize = spToPx(14f)
            paint.typeface = Typeface.DEFAULT
            paint.color = MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                Color.GRAY
            )
            val fm = paint.fontMetrics
            val cy = height * 0.5f - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(emptyMessage, width * 0.5f, cy, paint)
            return
        }
        for (item in placedWords) {
            paint.textSize = item.textSizePx
            paint.typeface = if (item.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.color = item.color
            canvas.drawText(item.text, item.x, item.y, paint)
        }
    }
}
