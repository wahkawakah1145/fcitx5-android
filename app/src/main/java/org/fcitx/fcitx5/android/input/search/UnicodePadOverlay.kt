/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.search

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.theme.Theme
import splitties.dimensions.dp

/**
 * In-IME UnicodePad overlay displayed directly above the keyboard (same IME window layer
 * as [InputSearchOverlay], inspired by Ryosuke839/UnicodePad).
 *
 * Features:
 * - Browse curated common Unicode blocks (e.g. U+4E00 CJK Unified Ideographs) with virtualized grid.
 * - Bidirectional search while the keyboard remains in normal input mode:
 *   * Typing a character (e.g. "中", "β", "🫪") shows its Unicode codepoint (U+4E2D, U+03B2, U+1FAAA).
 *   * Typing a hex codepoint (e.g. "4E2D", "U+4E2D", "0x1FAAA") finds and previews that character.
 * - Tap any cell to commit the character directly; long-press to commit its U+XXXX codepoint string.
 */
class UnicodePadOverlay(
    private val ctx: Context,
    private val theme: Theme,
    private val onCommitText: (text: String) -> Unit,
    private val onDismissed: () -> Unit
) {
    data class UnicodeBlockRange(
        val label: String,
        val start: Int,
        val end: Int
    ) {
        val count: Int get() = (end - start + 1).coerceAtLeast(0)
    }

    companion object {
        private val HEX_QUERY_REGEX = Regex("^(?:[uU]\\+|0[xX])?([0-9a-fA-F]{2,6})$")

        val COMMON_BLOCKS: List<UnicodeBlockRange> = listOf(
            UnicodeBlockRange("U+4E00 中日韩汉字", 0x4E00, 0x9FFF),
            UnicodeBlockRange("U+3400 汉字扩展A", 0x3400, 0x4DBF),
            UnicodeBlockRange("U+3000 中日韩标点", 0x3000, 0x303F),
            UnicodeBlockRange("U+FF00 全角符号", 0xFF01, 0xFF60),
            UnicodeBlockRange("U+2200 数学符号", 0x2200, 0x22FF),
            UnicodeBlockRange("U+2190 箭头", 0x2190, 0x21FF),
            UnicodeBlockRange("U+0370 希腊字母", 0x0370, 0x03FF),
            UnicodeBlockRange("U+25A0 几何图形", 0x25A0, 0x25FF),
            UnicodeBlockRange("U+2500 制表符", 0x2500, 0x257F),
            UnicodeBlockRange("U+2460 带圈字符", 0x2460, 0x24FF),
            UnicodeBlockRange("U+2600 杂项符号", 0x2600, 0x26FF),
            UnicodeBlockRange("U+2700 装饰符号", 0x2700, 0x27BF),
            UnicodeBlockRange("U+3040 平假名", 0x3040, 0x309F),
            UnicodeBlockRange("U+30A0 片假名", 0x30A0, 0x30FF),
            UnicodeBlockRange("U+0020 基本拉丁", 0x0020, 0x007E),
            UnicodeBlockRange("U+00A0 拉丁扩展", 0x00A0, 0x024F),
            UnicodeBlockRange("U+20A0 货币符号", 0x20A0, 0x20CF),
            UnicodeBlockRange("U+2070 上下标", 0x2070, 0x209F),
            UnicodeBlockRange("U+2100 字母符号", 0x2100, 0x214F),
            UnicodeBlockRange("U+0400 西里尔字母", 0x0400, 0x04FF),
            UnicodeBlockRange("U+1F300 绘文字", 0x1F300, 0x1F9FF)
        )

        fun formatCodePoint(cp: Int): String {
            val hex = cp.toString(16).uppercase()
            return if (hex.length < 4) "U+" + hex.padStart(4, '0') else "U+$hex"
        }

        fun formatShortHex(cp: Int): String {
            val hex = cp.toString(16).uppercase()
            return if (hex.length < 4) hex.padStart(4, '0') else hex
        }

        private fun isValidScalar(cp: Int): Boolean {
            return cp in 0x0020..0x10FFFF && cp !in 0xD800..0xDFFF
        }
    }

    var isActive: Boolean = false
        private set

    private var query: String = ""
    private var activeBlockIndex: Int = 0
    private var searchCodePoints: IntArray? = null
    private var highlightCount: Int = 0
    private var currentInfoCommitText: String = ""

    private val queryTextView = TextView(ctx).apply {
        textSize = 13.5f
        setTextColor(theme.keyTextColor)
        setHintTextColor(theme.altKeyTextColor)
        setHint(R.string.unicode_pad_search_hint)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.START
        gravity = Gravity.CENTER_VERTICAL
    }

    private val infoBadge = TextView(ctx).apply {
        textSize = 11f
        typeface = Typeface.MONOSPACE
        setTextColor(theme.accentKeyTextColor)
        gravity = Gravity.CENTER
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        maxWidth = ctx.dp(120)
        background = GradientDrawable().apply {
            setColor(theme.accentKeyBackgroundColor)
            cornerRadius = ctx.dp(10).toFloat()
        }
        setPadding(ctx.dp(7), ctx.dp(2), ctx.dp(7), ctx.dp(2))
        visibility = View.GONE
        setOnClickListener {
            if (currentInfoCommitText.isNotEmpty()) {
                onCommitText(currentInfoCommitText)
            }
        }
    }

    private val clearButton = ImageView(ctx).apply {
        setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
        setColorFilter(theme.altKeyTextColor)
        val p = ctx.dp(5)
        setPadding(p, p, p, p)
        setOnClickListener {
            if (query.isNotEmpty()) {
                query = ""
                refreshDisplay()
            } else {
                hide()
            }
        }
    }

    private val blockChipViews = ArrayList<TextView>(COMMON_BLOCKS.size)

    private val blockChipsRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(2), 0, ctx.dp(2), 0)
    }

    private val blockChipsScroll = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        addView(
            blockChipsRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private inner class CellViewHolder(
        val container: LinearLayout,
        val charView: TextView,
        val codeView: TextView
    ) : RecyclerView.ViewHolder(container)

    private val gridAdapter = object : RecyclerView.Adapter<CellViewHolder>() {
        override fun getItemCount(): Int {
            val custom = searchCodePoints
            return custom?.size ?: COMMON_BLOCKS[activeBlockIndex].count
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CellViewHolder {
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val pv = ctx.dp(3)
                setPadding(ctx.dp(2), pv, ctx.dp(2), pv)
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    ctx.dp(44)
                ).apply {
                    val m = ctx.dp(2)
                    setMargins(m, m, m, m)
                }
            }
            val charTv = TextView(ctx).apply {
                textSize = 18f
                setTextColor(theme.keyTextColor)
                gravity = Gravity.CENTER
                includeFontPadding = false
                isSingleLine = true
            }
            val codeTv = TextView(ctx).apply {
                textSize = 8.5f
                typeface = Typeface.MONOSPACE
                setTextColor(theme.altKeyTextColor)
                gravity = Gravity.CENTER
                includeFontPadding = false
                isSingleLine = true
            }
            cell.addView(charTv)
            cell.addView(codeTv)
            return CellViewHolder(cell, charTv, codeTv)
        }

        override fun onBindViewHolder(holder: CellViewHolder, position: Int) {
            val custom = searchCodePoints
            val cp = if (custom != null) {
                custom[position]
            } else {
                COMMON_BLOCKS[activeBlockIndex].start + position
            }
            val charStr = String(Character.toChars(cp))
            holder.charView.text = charStr
            holder.codeView.text = formatShortHex(cp)
            val isHighlighted = custom != null && position < highlightCount
            holder.container.background = GradientDrawable().apply {
                setColor(theme.keyBackgroundColor)
                cornerRadius = ctx.dp(6).toFloat()
                if (isHighlighted) {
                    setStroke(ctx.dp(1), theme.accentKeyBackgroundColor)
                }
            }
            holder.container.setOnClickListener {
                onCommitText(charStr)
            }
            holder.container.setOnLongClickListener {
                onCommitText(formatCodePoint(cp))
                true
            }
        }
    }

    private val gridRecyclerView = RecyclerView(ctx).apply {
        layoutManager = GridLayoutManager(ctx, 6)
        adapter = gridAdapter
        itemAnimator = null
        overScrollMode = View.OVER_SCROLL_NEVER
    }

    val view: LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
        background = GradientDrawable().apply {
            setColor(theme.barColor)
            cornerRadii = floatArrayOf(
                ctx.dp(12).toFloat(), ctx.dp(12).toFloat(),
                ctx.dp(12).toFloat(), ctx.dp(12).toFloat(),
                0f, 0f, 0f, 0f
            )
            setStroke(ctx.dp(1), theme.dividerColor)
        }
        val padH = ctx.dp(8)
        setPadding(padH, ctx.dp(6), padH, ctx.dp(6))

        // Top search bar
        val searchBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(theme.keyBackgroundColor)
                cornerRadius = ctx.dp(16).toFloat()
            }
            setPadding(ctx.dp(10), ctx.dp(3), ctx.dp(6), ctx.dp(3))

            val prefixLabel = TextView(ctx).apply {
                text = "U+"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(theme.accentKeyBackgroundColor)
            }
            addView(prefixLabel, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ctx.dp(6) })

            addView(queryTextView, LinearLayout.LayoutParams(0, ctx.dp(28), 1f))
            addView(infoBadge, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = ctx.dp(4) })
            addView(clearButton, LinearLayout.LayoutParams(ctx.dp(28), ctx.dp(28)))
        }

        addView(
            searchBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Block selector chips
        buildBlockChips()
        addView(
            blockChipsScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ctx.dp(32)
            ).apply { topMargin = ctx.dp(4) }
        )

        // Character grid
        addView(
            gridRecyclerView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ctx.dp(140)
            ).apply { topMargin = ctx.dp(4) }
        )
    }

    private fun buildBlockChips() {
        blockChipsRow.removeAllViews()
        blockChipViews.clear()
        COMMON_BLOCKS.forEachIndexed { index, block ->
            val chip = TextView(ctx).apply {
                text = block.label
                textSize = 11.5f
                isSingleLine = true
                gravity = Gravity.CENTER
                setPadding(ctx.dp(9), ctx.dp(4), ctx.dp(9), ctx.dp(4))
                setOnClickListener {
                    activeBlockIndex = index
                    query = ""
                    updateBlockChipStyles()
                    refreshDisplay()
                }
            }
            blockChipViews.add(chip)
            blockChipsRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = ctx.dp(6) }
            )
        }
        updateBlockChipStyles()
    }

    private fun updateBlockChipStyles() {
        val isBrowsingBlock = query.trim().isEmpty()
        blockChipViews.forEachIndexed { index, chip ->
            val selected = isBrowsingBlock && index == activeBlockIndex
            chip.setTextColor(if (selected) theme.accentKeyTextColor else theme.keyTextColor)
            chip.background = GradientDrawable().apply {
                setColor(if (selected) theme.accentKeyBackgroundColor else theme.keyBackgroundColor)
                cornerRadius = ctx.dp(12).toFloat()
            }
        }
    }

    fun show() {
        query = ""
        isActive = true
        view.visibility = View.VISIBLE
        refreshDisplay()
    }

    fun hide() {
        if (!isActive) return
        isActive = false
        query = ""
        searchCodePoints = null
        highlightCount = 0
        view.visibility = View.GONE
        onDismissed()
    }

    fun onKeyboardCommit(text: String): Boolean {
        if (!isActive) return false
        if (text == "\n" || text == "\r") return true
        query += text
        refreshDisplay()
        return true
    }

    fun onKeyboardBackspace(): Boolean {
        if (!isActive) return false
        if (query.isNotEmpty()) {
            val lastOffset = query.offsetByCodePoints(query.length, -1)
            query = query.substring(0, lastOffset)
            refreshDisplay()
        } else {
            hide()
        }
        return true
    }

    private fun refreshDisplay() {
        queryTextView.text = query
        val trimmed = query.trim()
        updateBlockChipStyles()

        if (trimmed.isEmpty()) {
            searchCodePoints = null
            highlightCount = 0
            currentInfoCommitText = ""
            infoBadge.visibility = View.GONE
            gridAdapter.notifyDataSetChanged()
            gridRecyclerView.scrollToPosition(0)
            return
        }

        // Mode 1: Hex codepoint -> Character lookup (e.g. "4E2D", "U+4E2D", "0x1FAAA")
        val hexMatch = HEX_QUERY_REGEX.matchEntire(trimmed)
        if (hexMatch != null) {
            val parsed = hexMatch.groupValues[1].toIntOrNull(16)
            if (parsed != null && isValidScalar(parsed)) {
                val list = ArrayList<Int>(36)
                var cp = parsed
                while (list.size < 36 && cp <= 0x10FFFF) {
                    if (isValidScalar(cp)) list.add(cp)
                    cp++
                }
                searchCodePoints = list.toIntArray()
                highlightCount = 1
                val charStr = String(Character.toChars(parsed))
                val codeLabel = formatCodePoint(parsed)
                currentInfoCommitText = charStr
                infoBadge.text = "$codeLabel $charStr"
                infoBadge.visibility = View.VISIBLE
                gridAdapter.notifyDataSetChanged()
                gridRecyclerView.scrollToPosition(0)
                return
            }
        }

        // Mode 2: Character(s) -> Unicode codepoint lookup (e.g. "中" -> U+4E2D, "🫪" -> U+1FAAA)
        val inputCodePoints = ArrayList<Int>()
        var idx = 0
        while (idx < trimmed.length) {
            val cp = Character.codePointAt(trimmed, idx)
            if (isValidScalar(cp)) {
                inputCodePoints.add(cp)
            }
            idx += Character.charCount(cp)
        }

        if (inputCodePoints.isEmpty()) {
            searchCodePoints = IntArray(0)
            highlightCount = 0
            currentInfoCommitText = ""
            infoBadge.visibility = View.GONE
            gridAdapter.notifyDataSetChanged()
            return
        }

        val badgeCodes = inputCodePoints.joinToString(" ") { formatCodePoint(it) }
        currentInfoCommitText = badgeCodes
        infoBadge.text = badgeCodes
        infoBadge.visibility = View.VISIBLE

        val displayList = ArrayList<Int>(inputCodePoints.size + 24)
        displayList.addAll(inputCodePoints)
        highlightCount = inputCodePoints.size
        // When a single character is entered, also show adjacent codepoints for easy browsing
        if (inputCodePoints.size == 1) {
            var nextCp = inputCodePoints[0] + 1
            while (displayList.size < 24 && nextCp <= 0x10FFFF) {
                if (isValidScalar(nextCp)) displayList.add(nextCp)
                nextCp++
            }
        }
        searchCodePoints = displayList.toIntArray()
        gridAdapter.notifyDataSetChanged()
        gridRecyclerView.scrollToPosition(0)
    }
}
