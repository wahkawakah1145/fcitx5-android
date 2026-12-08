/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.search

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.clipboard.ClipboardManager
import org.fcitx.fcitx5.android.data.clipboard.db.ClipboardEntry
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.picker.EmojiSymbolSearchDict
import org.fcitx.fcitx5.android.utils.AppUtil
import splitties.dimensions.dp

/**
 * Same-layer IME search overlay displayed directly above the keyboard inside InputView.
 * Because it lives inside the IME window itself (not a separate AlertDialog), the keyboard
 * stays active in normal input mode and feeds committed text & backspace directly into
 * this search bar — supporting both Chinese Pinyin and English search for emojis, symbols,
 * and clipboard history.
 */
class InputSearchOverlay(
    private val ctx: Context,
    private val theme: Theme,
    private val scope: CoroutineScope,
    private val onCommitResult: (text: String, isClipboard: Boolean) -> Unit,
    private val onTokenizeClipboard: (text: String) -> Unit,
    private val onDismissed: () -> Unit
) {
    enum class Mode {
        EMOJI_SYMBOL,
        CLIPBOARD
    }

    var isActive: Boolean = false
        private set

    private var mode: Mode = Mode.EMOJI_SYMBOL
    private var query: String = ""
    private var searchJob: Job? = null

    private val queryTextView = TextView(ctx).apply {
        textSize = 14f
        setTextColor(theme.keyTextColor)
        setHintTextColor(theme.altKeyTextColor)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.START
        gravity = Gravity.CENTER_VERTICAL
    }

    private val clearButton = ImageView(ctx).apply {
        setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
        setColorFilter(theme.altKeyTextColor)
        val p = ctx.dp(6)
        setPadding(p, p, p, p)
        setOnClickListener {
            if (query.isNotEmpty()) {
                query = ""
                updateQueryAndSearch()
            } else {
                hide()
            }
        }
    }

    private val resultsRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(6), ctx.dp(4), ctx.dp(6), ctx.dp(4))
    }

    private val resultsScroll = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false
        addView(
            resultsRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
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
        val padH = ctx.dp(10)
        setPadding(padH, ctx.dp(6), padH, ctx.dp(6))

        val searchBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(theme.keyBackgroundColor)
                cornerRadius = ctx.dp(18).toFloat()
            }
            setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(6), ctx.dp(4))

            val searchIcon = ImageView(ctx).apply {
                setImageResource(R.drawable.ic_baseline_search_24)
                setColorFilter(theme.altKeyTextColor)
            }
            addView(searchIcon, LinearLayout.LayoutParams(ctx.dp(18), ctx.dp(18)).apply {
                marginEnd = ctx.dp(6)
            })
            addView(
                queryTextView,
                LinearLayout.LayoutParams(0, ctx.dp(28), 1f)
            )
            addView(clearButton, LinearLayout.LayoutParams(ctx.dp(28), ctx.dp(28)))
        }

        addView(
            searchBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        addView(
            resultsScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ctx.dp(44)
            ).apply { topMargin = ctx.dp(4) }
        )
    }

    fun show(searchMode: Mode) {
        mode = searchMode
        query = ""
        isActive = true
        queryTextView.setHint(
            if (mode == Mode.EMOJI_SYMBOL) R.string.picker_search_hint else R.string.clipboard_search_hint
        )
        view.visibility = View.VISIBLE
        updateQueryAndSearch()
    }

    fun hide() {
        if (!isActive) return
        isActive = false
        searchJob?.cancel()
        query = ""
        view.visibility = View.GONE
        resultsRow.removeAllViews()
        onDismissed()
    }

    /**
     * Called by FcitxInputMethodService.commitText() when overlay is active.
     * Returns true to consume the committed text into the search query.
     */
    fun onKeyboardCommit(text: String): Boolean {
        if (!isActive) return false
        if (text == "\n" || text == "\r") {
            return true
        }
        query += text
        updateQueryAndSearch()
        return true
    }

    /**
     * Called by FcitxInputMethodService.handleBackspaceDirectly() when overlay is active.
     */
    fun onKeyboardBackspace(): Boolean {
        if (!isActive) return false
        if (query.isNotEmpty()) {
            val lastOffset = query.offsetByCodePoints(query.length, -1)
            query = query.substring(0, lastOffset)
            updateQueryAndSearch()
        } else {
            hide()
        }
        return true
    }

    private fun updateQueryAndSearch() {
        queryTextView.text = query
        searchJob?.cancel()
        val currentQuery = query
        when (mode) {
            Mode.EMOJI_SYMBOL -> {
                val items = if (currentQuery.isBlank()) {
                    EmojiSymbolSearchDict.entries.take(10).flatMap { it.symbols }.distinct().take(30)
                } else {
                    EmojiSymbolSearchDict.search(currentQuery, limit = 40)
                }
                renderEmojiResults(items)
            }
            Mode.CLIPBOARD -> {
                searchJob = scope.launch {
                    val items = withContext(Dispatchers.IO) {
                        ClipboardManager.searchEntriesList(currentQuery, limit = 25)
                    }
                    renderClipboardResults(items)
                }
            }
        }
    }

    private fun renderEmojiResults(items: List<String>) {
        resultsRow.removeAllViews()
        if (items.isEmpty()) {
            resultsRow.addView(createEmptyLabel(R.string.picker_search_empty))
            return
        }
        items.forEach { sym ->
            val chip = TextView(ctx).apply {
                text = sym
                textSize = 20f
                setTextColor(theme.keyTextColor)
                gravity = Gravity.CENTER
                minWidth = ctx.dp(38)
                setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4))
                background = GradientDrawable().apply {
                    setColor(theme.keyBackgroundColor)
                    cornerRadius = ctx.dp(10).toFloat()
                }
                setOnClickListener {
                    hide()
                    onCommitResult(sym, false)
                }
            }
            resultsRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    ctx.dp(36)
                ).apply { marginEnd = ctx.dp(6) }
            )
        }
    }

    private fun renderClipboardResults(items: List<ClipboardEntry>) {
        resultsRow.removeAllViews()
        if (items.isEmpty()) {
            resultsRow.addView(createEmptyLabel(R.string.clipboard_search_empty))
            return
        }
        items.forEach { entry ->
            val preview = entry.text.replace('\n', ' ').trim()
            val prefix = if (entry.pinned) "📌 " else ""
            val chip = TextView(ctx).apply {
                this.text = prefix + if (preview.length > 24) preview.take(24) + "…" else preview
                textSize = 13f
                setTextColor(theme.keyTextColor)
                gravity = Gravity.CENTER_VERTICAL
                isSingleLine = true
                setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(10), ctx.dp(4))
                background = GradientDrawable().apply {
                    setColor(theme.keyBackgroundColor)
                    cornerRadius = ctx.dp(12).toFloat()
                }
                setOnClickListener {
                    hide()
                    onCommitResult(entry.text, true)
                }
                setOnLongClickListener { anchor ->
                    showClipboardEntryMenu(anchor, entry)
                    true
                }
            }
            resultsRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    ctx.dp(34)
                ).apply { marginEnd = ctx.dp(6) }
            )
        }
    }

    private fun showClipboardEntryMenu(anchor: View, entry: ClipboardEntry) {
        val popup = PopupMenu(ctx, anchor)
        val pinTitle = if (entry.pinned) R.string.unpin else R.string.pin
        popup.menu.add(0, 1, 0, pinTitle)
        popup.menu.add(0, 2, 1, R.string.clipboard_tokenize)
        popup.menu.add(0, 3, 2, R.string.edit)
        popup.menu.add(0, 4, 3, R.string.delete)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    scope.launch {
                        if (entry.pinned) ClipboardManager.unpin(entry.id)
                        else ClipboardManager.pin(entry.id)
                        updateQueryAndSearch()
                    }
                    true
                }
                2 -> {
                    hide()
                    onTokenizeClipboard(entry.text)
                    true
                }
                3 -> {
                    hide()
                    AppUtil.launchClipboardEdit(ctx, entry.id)
                    true
                }
                4 -> {
                    scope.launch {
                        ClipboardManager.delete(entry.id)
                        updateQueryAndSearch()
                    }
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun createEmptyLabel(resId: Int) = TextView(ctx).apply {
        setText(resId)
        textSize = 13f
        setTextColor(theme.altKeyTextColor)
        setPadding(ctx.dp(6), 0, ctx.dp(6), 0)
    }
}
