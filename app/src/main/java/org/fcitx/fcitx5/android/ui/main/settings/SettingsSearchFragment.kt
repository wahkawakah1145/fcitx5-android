/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import android.content.Context
import android.view.inputmethod.InputMethodManager
import org.fcitx.fcitx5.android.data.prefs.ManagedPreferenceCategory
import org.fcitx.fcitx5.android.ui.common.PaddingPreferenceFragment
import org.fcitx.fcitx5.android.ui.main.settings.behavior.KeyboardGroupFragment
import org.fcitx.fcitx5.android.ui.main.settings.icon.IconThemeListActivity
import org.fcitx.fcitx5.android.utils.navigateWithAnim
import splitties.dimensions.dp
import java.util.Locale

/**
 * Full-text search across all top-level destinations and AppPrefs settings items.
 */
class SettingsSearchFragment : Fragment() {

    private data class SearchEntry(
        val title: String,
        val subtitle: String,
        val keywords: String,
        val onClick: () -> Unit
    )

    private lateinit var resultsContainer: LinearLayout
    private var allEntries: List<SearchEntry> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        allEntries = buildSearchIndex()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = ctx.dp(16)
            setPadding(pad, ctx.dp(12), pad, 0)
        }

        val searchCard = MaterialCardView(ctx).apply {
            radius = ctx.dp(24).toFloat()
            cardElevation = 0f
            strokeWidth = ctx.dp(1)
            strokeColor = MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOutlineVariant,
                0x33888888
            )
        }
        val searchInput = EditText(ctx).apply {
            setHint(R.string.search_settings_hint)
            isSingleLine = true
            background = null
            val ph = ctx.dp(16)
            val pv = ctx.dp(12)
            setPadding(ph, pv, ph, pv)
            textSize = 15f
        }
        searchCard.addView(searchInput)
        root.addView(
            searchCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ctx.dp(12) }
        )

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, bottom + ctx.dp(16))
                insets
            }
        }
        resultsContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(resultsContainer)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        searchInput.doAfterTextChanged { editable ->
            renderResults(editable?.toString().orEmpty())
        }
        renderResults("")
        searchInput.requestFocus()
        return root
    }

    private fun buildSearchIndex(): List<SearchEntry> {
        val ctx = requireContext()
        val list = mutableListOf<SearchEntry>()

        fun addRoute(titleRes: Int, category: String, route: SettingsRoute, extraKeywords: String = "") {
            val title = getString(titleRes)
            list += SearchEntry(
                title = title,
                subtitle = category,
                keywords = "$title $category $extraKeywords".lowercase(Locale.ROOT),
                onClick = { navigateWithAnim(route) }
            )
        }

        val fcitxCat = "Fcitx"
        addRoute(R.string.global_options, fcitxCat, SettingsRoute.GlobalConfig, "global 全局")
        addRoute(R.string.input_methods, fcitxCat, SettingsRoute.InputMethodList, "ime pinyin 拼音 输入法")
        addRoute(R.string.addons, fcitxCat, SettingsRoute.AddonList, "addon 附加组件")

        val appearanceCat = getString(R.string.appearance_and_theme)
        addRoute(R.string.appearance_and_theme, "Android", SettingsRoute.AppearanceHub, "theme monet md3 外观 主题 莫奈")
        addRoute(R.string.menu_appearance, appearanceCat, SettingsRoute.AppTheme, "md3 monet color dark swipe 莫奈 调色 深色 侧滑 预测性返回")
        addRoute(R.string.keyboard_theme, appearanceCat, SettingsRoute.Theme, "keyboard theme 键盘主题 背景 配色")
        list += SearchEntry(
            title = getString(R.string.icon_theme),
            subtitle = appearanceCat,
            keywords = "${getString(R.string.icon_theme)} $appearanceCat icon 图标".lowercase(Locale.ROOT),
            onClick = { startActivity(Intent(ctx, IconThemeListActivity::class.java)) }
        )

        addRoute(R.string.virtual_keyboard, "Android", SettingsRoute.VirtualKeyboard, "keyboard height margin 候选栏 高度 字体 空格")
        addRoute(R.string.candidates_window, "Android", SettingsRoute.CandidatesWindow, "candidate 候选词 悬浮")
        addRoute(R.string.clipboard, "Android", SettingsRoute.Clipboard, "clipboard limit unlimited 剪贴板 上限 无限 搜索")
        addRoute(R.string.emoji_and_symbols, "Android", SettingsRoute.Symbol, "emoji symbol 表情 符号")
        addRoute(R.string.plugins, "Android", SettingsRoute.Plugin, "plugin rime 插件")
        addRoute(R.string.typing_stats, "Android", SettingsRoute.TypingStats, "stats wordcloud 打字 统计 词云")
        addRoute(R.string.advanced, "Android", SettingsRoute.Advanced, "advanced backup export import 高级 备份 导入 导出")
        addRoute(R.string.webdav_sync, getString(R.string.advanced), SettingsRoute.WebDavSync, "webdav sync cloud 同步 备份 恢复 坚果云")
        addRoute(R.string.developer, getString(R.string.advanced), SettingsRoute.Developer, "developer log debug 开发者 日志")
        addRoute(R.string.about, "Android", SettingsRoute.About, "about version update faq 关于 更新 版本 常见问题")

        // Index all ManagedPreference items from AppPrefs categories
        val prefs = AppPrefs.getInstance()
        val categoryRoutes: List<Pair<ManagedPreferenceCategory, SettingsRoute>> = listOf(
            prefs.keyboard to SettingsRoute.VirtualKeyboard,
            prefs.candidates to SettingsRoute.CandidatesWindow,
            prefs.clipboard to SettingsRoute.Clipboard,
            prefs.symbols to SettingsRoute.Symbol,
            prefs.advanced to SettingsRoute.Advanced,
        )
        for ((category, route) in categoryRoutes) {
            val catTitle = getString(category.title)
            category.managedPreferencesUi.forEach { uiPref ->
                val pref = runCatching { uiPref.createUi(ctx) }.getOrNull() ?: return@forEach
                val title = pref.title?.toString()?.takeIf { it.isNotBlank() } ?: return@forEach
                val summary = pref.summary?.toString().orEmpty()
                val targetRoute: SettingsRoute
                val displayCategory: String
                if (category === prefs.keyboard) {
                    val matchedGroup = KeyboardGroupFragment.KEYS_BY_GROUP.entries
                        .firstOrNull { uiPref.key in it.value }?.key
                    if (matchedGroup != null) {
                        targetRoute = SettingsRoute.KeyboardGroup(matchedGroup)
                        displayCategory = "$catTitle / ${getString(KeyboardGroupFragment.groupTitleRes(matchedGroup))}"
                    } else {
                        targetRoute = route
                        displayCategory = catTitle
                    }
                } else {
                    targetRoute = route
                    displayCategory = catTitle
                }
                list += SearchEntry(
                    title = title,
                    subtitle = if (summary.isNotBlank()) "$displayCategory · $summary" else displayCategory,
                    keywords = "$title $summary $displayCategory ${uiPref.key}".lowercase(Locale.ROOT),
                    onClick = {
                        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        view?.windowToken?.let { imm?.hideSoftInputFromWindow(it, 0) }
                        PaddingPreferenceFragment.pendingScrollToKey = uiPref.key
                        navigateWithAnim(targetRoute)
                    }
                )
            }
        }
        return list
    }

    private fun renderResults(rawQuery: String) {
        val ctx = context ?: return
        resultsContainer.removeAllViews()
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        val matches = if (q.isEmpty()) {
            allEntries.take(20)
        } else {
            val terms = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
            allEntries.filter { entry ->
                terms.all { term -> entry.keywords.contains(term) }
            }.take(40)
        }
        if (matches.isEmpty()) {
            resultsContainer.addView(TextView(ctx).apply {
                setText(R.string.search_settings_empty)
                textSize = 14f
                alpha = 0.7f
                setPadding(ctx.dp(8), ctx.dp(16), ctx.dp(8), ctx.dp(16))
            })
            return
        }
        matches.forEach { item ->
            val card = MaterialCardView(ctx).apply {
                radius = ctx.dp(12).toFloat()
                cardElevation = 0f
                strokeWidth = ctx.dp(1)
                strokeColor = MaterialColors.getColor(
                    this,
                    com.google.android.material.R.attr.colorOutlineVariant,
                    0x22888888
                )
                isClickable = true
                isFocusable = true
                setOnClickListener { item.onClick() }
            }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                val p = ctx.dp(14)
                setPadding(p, ctx.dp(10), p, ctx.dp(10))
            }
            col.addView(TextView(ctx).apply {
                text = item.title
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
            })
            col.addView(TextView(ctx).apply {
                text = item.subtitle
                textSize = 12f
                alpha = 0.72f
                maxLines = 2
            })
            card.addView(col)
            resultsContainer.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = ctx.dp(8) }
            )
        }
    }
}
