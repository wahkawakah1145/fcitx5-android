/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.preedit

import android.content.Context
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.text.Spanned
import android.text.SpannedString
import android.text.style.DynamicDrawableSpan
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import kotlin.math.abs
import androidx.annotation.ColorInt
import androidx.core.text.buildSpannedString
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.font.FontProviders
import splitties.dimensions.dp
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout

open class PreeditUi(
    override val ctx: Context,
    private val theme: Theme,
    private val setupTextView: (TextView.() -> Unit)? = null
) : Ui {

    class CursorSpan(ctx: Context, @ColorInt color: Int, metrics: Paint.FontMetricsInt) :
        DynamicDrawableSpan() {
        private val drawable = ShapeDrawable(RectShape()).apply {
            paint.color = color
            setBounds(0, metrics.ascent, ctx.dp(1), metrics.bottom)
        }

        override fun getDrawable() = drawable
    }

    private val cursorSpan by lazy {
        CursorSpan(ctx, theme.keyTextColor, upView.paint.fontMetricsInt)
    }

    private fun createTextView() = textView {
        setTextColor(theme.keyTextColor)
        setupTextView?.invoke(this)
        // Apply preedit font settings after external setup to avoid being overridden
        // by candidate window style hooks.
        val fontSize = org.fcitx.fcitx5.android.input.font.FontProviders.getFontSize(
            "preedit_font", 16f
        )
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize)
        typeface = FontProviders.resolveTypeface("preedit_font", typeface)
    }

    var onCursorMoveRequest: ((steps: Int) -> Unit)? = null

    private var lastAuxUpLength = 0
    private var lastPreeditText = ""
    private var lastPreeditCursor = -1
    private var insertedCursorOffset = -1

    @SuppressLint("ClickableViewAccessibility")
    private val upView = createTextView().apply {
        val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        setOnTouchListener { v, event ->
            val callback = onCursorMoveRequest ?: return@setOnTouchListener false
            if (lastPreeditText.isEmpty()) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.x - downX) <= touchSlop && abs(event.y - downY) <= touchSlop) {
                        val tv = v as? TextView ?: return@setOnTouchListener true
                        val textLayout = tv.layout ?: return@setOnTouchListener true
                        val relX = (event.x - tv.totalPaddingLeft + tv.scrollX).coerceAtLeast(0f)
                        val relY = (event.y - tv.totalPaddingTop + tv.scrollY)
                            .coerceIn(0f, (textLayout.height - 1).coerceAtLeast(0).toFloat())
                        val line = textLayout.getLineForVertical(relY.toInt())
                        var rawOffset = textLayout.getOffsetForHorizontal(line, relX)
                        // Account for the visual '|' CursorSpan inserted at insertedCursorOffset
                        if (insertedCursorOffset >= 0 && rawOffset > insertedCursorOffset) {
                            rawOffset -= 1
                        }
                        val targetIndex = (rawOffset - lastAuxUpLength).coerceIn(0, lastPreeditText.length)
                        val currentIndex = if (lastPreeditCursor in 0..lastPreeditText.length) {
                            lastPreeditCursor
                        } else {
                            lastPreeditText.length
                        }
                        if (targetIndex != currentIndex) {
                            val start = minOf(currentIndex, targetIndex)
                            val end = maxOf(currentIndex, targetIndex)
                            val segment = lastPreeditText.substring(start, end)
                            // Fcitx5 pinyin inserts spaces between syllables that Left/Right skips over
                            var nonSpaceCodePoints = 0
                            var i = 0
                            while (i < segment.length) {
                                val cp = segment.codePointAt(i)
                                if (cp != ' '.code) nonSpaceCodePoints++
                                i += Character.charCount(cp)
                            }
                            val stepCount = if (nonSpaceCodePoints > 0) nonSpaceCodePoints else 1
                            val signedSteps = if (targetIndex > currentIndex) stepCount else -stepCount
                            callback(signedSteps)
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private val downView = createTextView()

    var visible = false
        private set

    val actualContentWidth: Int
        get() {
            if (!visible || root.visibility != View.VISIBLE) return 0
            val upLayout = upView.layout
            val downLayout = downView.layout
            val upWidth = upLayout?.let { layout ->
                if (upView.visibility == View.VISIBLE && layout.lineCount > 0) {
                    var maxW = 0f
                    for (i in 0 until layout.lineCount) maxW = maxW.coerceAtLeast(layout.getLineWidth(i))
                    maxW.toInt() + upView.paddingLeft + upView.paddingRight
                } else 0
            } ?: 0
            val downWidth = downLayout?.let { layout ->
                if (downView.visibility == View.VISIBLE && layout.lineCount > 0) {
                    var maxW = 0f
                    for (i in 0 until layout.lineCount) maxW = maxW.coerceAtLeast(layout.getLineWidth(i))
                    maxW.toInt() + downView.paddingLeft + downView.paddingRight
                } else 0
            } ?: 0
            return upWidth.coerceAtLeast(downWidth)
        }

    override val root: View = verticalLayout {
        add(upView, lParams())
        add(downView, lParams())
    }

    private fun updateTextView(view: TextView, str: CharSequence, visible: Boolean) {
        view.text = str
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    fun update(inputPanel: FcitxEvent.InputPanelEvent.Data) {
        val activeBkg = theme.genericActiveBackgroundColor
        val upString: SpannedString
        val upCursor: Int
        if (inputPanel.auxUp.isEmpty()) {
            upString = inputPanel.preedit.toSpannedString(activeBkg)
            upCursor = inputPanel.preedit.cursor
        } else {
            upString = buildSpannedString {
                append(inputPanel.auxUp.toSpannedString(activeBkg))
                append(inputPanel.preedit.toSpannedString(activeBkg))
            }
            upCursor = inputPanel.preedit.cursor.let {
                if (it < 0) it
                else inputPanel.auxUp.length + it
            }
        }
        val downString = inputPanel.auxDown.toSpannedString(activeBkg)
        val hasUp = upString.isNotEmpty()
        val hasDown = downString.isNotEmpty()
        lastAuxUpLength = inputPanel.auxUp.length
        lastPreeditText = inputPanel.preedit.strings.joinToString("")
        lastPreeditCursor = inputPanel.preedit.cursor
        visible = hasUp || hasDown
        if (!visible) {
            insertedCursorOffset = -1
            updateTextView(upView, "", false)
            updateTextView(downView, "", false)
            return
        }
        val upStringWithCursor = if (upCursor < 0 || upCursor == upString.length) {
            insertedCursorOffset = -1
            upString
        } else {
            insertedCursorOffset = upCursor
            buildSpannedString {
                if (upCursor > 0) append(upString, 0, upCursor)
                append('|')
                setSpan(cursorSpan, upCursor, upCursor + 1, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
                append(upString, upCursor, upString.length)
            }
        }
        updateTextView(upView, upStringWithCursor, hasUp)
        updateTextView(downView, downString, hasDown)
    }
}
