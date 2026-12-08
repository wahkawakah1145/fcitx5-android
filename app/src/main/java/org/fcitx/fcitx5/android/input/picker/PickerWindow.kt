/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.picker

import androidx.core.content.ContextCompat
import androidx.transition.Transition
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import org.fcitx.fcitx5.android.data.theme.ThemeManager
import org.fcitx.fcitx5.android.data.theme.IconThemeManager
import org.fcitx.fcitx5.android.input.broadcast.ReturnKeyDrawableComponent
import android.view.View
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.input.bar.ui.ToolButton
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.theme
import splitties.dimensions.dp
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import org.fcitx.fcitx5.android.input.font.FontProviders
import org.fcitx.fcitx5.android.input.keyboard.CommonKeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyAction
import org.fcitx.fcitx5.android.input.keyboard.KeyActionListener
import org.fcitx.fcitx5.android.input.keyboard.KeyDef
import org.fcitx.fcitx5.android.input.keyboard.KeyboardWindow
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.input.popup.PopupActionListener
import org.fcitx.fcitx5.android.input.popup.PopupComponent
import org.fcitx.fcitx5.android.input.wm.EssentialWindow
import org.fcitx.fcitx5.android.input.wm.InputWindow
import org.fcitx.fcitx5.android.input.wm.InputWindowManager
import org.mechdancer.dependency.manager.must

class PickerWindow(
    override val key: Key,
    private val data: List<Pair<PickerData.Category, Array<String>>>,
    private val density: PickerPageUi.Density,
    private val switchKey: KeyDef,
    private val popupPreview: Boolean = true,
    private val followKeyBorder: Boolean = true,
    private val policy: PickerPolicy = DefaultPickerPolicy()
) : InputWindow.ExtendedInputWindow<PickerWindow>(), EssentialWindow {

    enum class Key : EssentialWindow.Key {
        Symbol,
        Emoji,
        Emoticon
    }

    private val theme by manager.theme()
    private val service by manager.inputMethodService()
    private val windowManager: InputWindowManager by manager.must()
    private val commonKeyActionListener: CommonKeyActionListener by manager.must()
    private val popup: PopupComponent by manager.must()
    private val returnKeyDrawable: ReturnKeyDrawableComponent by manager.must()

    private val keyBorder by ThemeManager.prefs.keyBorder

    private lateinit var pickerLayout: PickerLayout
    private lateinit var pickerPagesAdapter: PickerPagesAdapter

    private val iconThemeListener = IconThemeManager.OnIconThemeChangeListener {
        returnKeyDrawable.onIconThemeChanged()
        refreshIconTheme()
    }

    private fun refreshIconTheme() {
        if (!::pickerLayout.isInitialized || !::pickerPagesAdapter.isInitialized) return
        pickerLayout.embeddedKeyboard.refreshIconTheme()
        (pickerLayout.pager.getChildAt(0) as? RecyclerView)?.let {
            pickerPagesAdapter.refreshIconTheme(it)
        }
    }

    override fun enterAnimation(lastWindow: InputWindow): Transition? = null

    override fun exitAnimation(nextWindow: InputWindow): Transition? = null

    private val keyActionListener = KeyActionListener { it, source ->
        when (it) {
            is KeyAction.LayoutSwitchAction -> {
                // Switch to NumberKeyboard before attaching KeyboardWindow
                (windowManager.getEssentialWindow(KeyboardWindow) as KeyboardWindow)
                    .switchLayout(it.act, fromUserKey = true)
                // The real switchLayout (detachCurrentLayout and attachLayout) in KeyboardWindow is postponed,
                // so we have to postpone attachWindow as well
                ContextCompat.getMainExecutor(context).execute {
                    windowManager.attachWindow(KeyboardWindow)
                }
            }

            is KeyAction.FcitxKeyAction -> {
                // we want the behavior of CommitAction (commit the character as-is),
                // but don't want to include it in recently used list
                commonKeyActionListener.listener.onKeyAction(KeyAction.CommitAction(it.act), source)
            }

            else -> {
                if (it is KeyAction.CommitAction) {
                    pickerPagesAdapter.insertRecent(it.text)
                }
                commonKeyActionListener.listener.onKeyAction(it, source)
            }
        }
    }

    private val popupActionListener: PopupActionListener by lazy {
        PopupActionListener {
            when (it) {
                is PopupAction.PreviewAction -> {
                    if (!popupPreview) return@PopupActionListener
                }
                is PopupAction.ShowKeyboardAction -> {
                    // prevent ViewPager from consuming swipe gesture when popup keyboard shown
                    pickerLayout.pager.isUserInputEnabled = false
                }
                is PopupAction.DismissAction -> {
                    // restore ViewPager scrolling
                    pickerLayout.pager.isUserInputEnabled = true
                }
                else -> {}
            }
            popup.listener.onPopupAction(it)
        }
    }

    override fun onCreateView() = PickerLayout(context, theme, switchKey).apply {
        pickerLayout = this
        val bordered = followKeyBorder && keyBorder
        pickerPagesAdapter = PickerPagesAdapter(
            theme, keyActionListener, popupActionListener, data,
            density, key.name, bordered, policy
        )
        tabsUi.apply {
            setTabs(pickerPagesAdapter.getCategoryList())
            setOnTabClickListener { i ->
                pager.setCurrentItem(pickerPagesAdapter.getRangeOfCategoryIndex(i).first, false)
            }
        }
        pager.apply {
            adapter = pickerPagesAdapter
            // show first symbol category by default, rather than recently used
            val range = pickerPagesAdapter.getRangeOfCategoryIndex(1)
            setCurrentItem(range.first, false)
            // update initial tab and page manually to avoid
            // "Adding or removing callbacks during dispatch to callbacks"
            tabsUi.activateTab(1)
            paginationUi.updatePageCount(range.run { last - first + 1 })
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageScrolled(
                    position: Int,
                    positionOffset: Float,
                    positionOffsetPixels: Int
                ) {
                    val range = pickerPagesAdapter.getCategoryRangeOfPage(position)
                    paginationUi.updatePageCount(range.run { last - first + 1 })
                    paginationUi.updateScrollProgress(position - range.first, positionOffset)
                }

                override fun onPageSelected(position: Int) {
                    tabsUi.activateTab(pickerPagesAdapter.getCategoryIndexOfPage(position))
                    popup.dismissAll()
                }
            })
        }
    }

    private val searchBarExtension: View by lazy {
        val searchBtn = ToolButton(context, R.drawable.ic_baseline_search_24, theme).apply {
            contentDescription = context.getString(R.string.picker_search_hint)
            setOnClickListener {
                service.inputView?.openInputSearch(
                    org.fcitx.fcitx5.android.input.search.InputSearchOverlay.Mode.EMOJI_SYMBOL
                )
            }
        }
        context.horizontalLayout {
            add(pickerLayout.tabsUi.root, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            add(searchBtn, lParams(dp(40), dp(40)))
        }
    }

    private fun showPickerSearchDialog() {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = context.dp(16)
            setPadding(pad, context.dp(12), pad, context.dp(8))
        }
        val queryInput = EditText(context).apply {
            setHint(R.string.picker_search_hint)
            isSingleLine = true
        }
        val resultScroll = ScrollView(context)
        val grid = GridLayout(context).apply {
            columnCount = 6
        }
        resultScroll.addView(grid)
        root.addView(queryInput)
        root.addView(
            resultScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(240)).apply {
                topMargin = context.dp(8)
            }
        )

        var dialogRef: android.app.AlertDialog? = null

        fun renderResults(q: String) {
            grid.removeAllViews()
            val matches = if (q.isBlank()) {
                EmojiSymbolSearchDict.entries.take(8).flatMap { it.symbols }.distinct().take(36)
            } else {
                EmojiSymbolSearchDict.search(q, limit = 48)
            }
            if (matches.isEmpty()) {
                grid.addView(TextView(context).apply {
                    setText(R.string.picker_search_empty)
                    textSize = 13f
                    setPadding(context.dp(8), context.dp(12), context.dp(8), context.dp(12))
                })
                return
            }
            matches.forEach { sym ->
                val item = TextView(context).apply {
                    text = sym
                    textSize = 22f
                    gravity = android.view.Gravity.CENTER
                    val p = context.dp(8)
                    setPadding(p, p, p, p)
                    setOnClickListener {
                        keyActionListener.onKeyAction(
                            KeyAction.CommitAction(sym),
                            KeyActionListener.Source.Keyboard
                        )
                        dialogRef?.dismiss()
                    }
                }
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                grid.addView(item, lp)
            }
        }

        queryInput.doAfterTextChanged { editable ->
            renderResults(editable?.toString().orEmpty())
        }
        renderResults("")

        dialogRef = android.app.AlertDialog.Builder(context)
            .setTitle(R.string.picker_search_title)
            .setView(root)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        service.showDialog(dialogRef)
    }

    override fun onCreateBarExtension(): View = searchBarExtension

    override fun onAttached() {
        IconThemeManager.addOnChangedListener(iconThemeListener)
        pickerLayout.embeddedKeyboard.also {
            pickerPagesAdapter.refreshIfNeeded()
            refreshIconTheme()
            it.onReturnDrawableUpdate(returnKeyDrawable.resourceId)
            it.onReturnDrawableOverride(returnKeyDrawable.iconThemeDrawable)
            it.keyActionListener = keyActionListener
            it.onAttach()
            it.reapplyTextScale()
            it.requestLayout()
            it.invalidate()
        }
        if (FontProviders.needsRefresh()) {
            pickerLayout.embeddedKeyboard.refreshStyle()
            pickerPagesAdapter.notifyDataSetChanged()
        }
    }

    override fun onDetached() {
        IconThemeManager.removeOnChangedListener(iconThemeListener)
        popup.dismissAll()
        pickerLayout.embeddedKeyboard.also {
            it.onDetach()
            it.keyActionListener = null
        }
    }

    override val showTitle = false
}