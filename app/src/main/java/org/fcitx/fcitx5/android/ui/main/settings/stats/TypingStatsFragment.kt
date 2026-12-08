/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.stats

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.stats.StatsTimeRange
import org.fcitx.fcitx5.android.data.stats.TypingStatsManager
import org.fcitx.fcitx5.android.utils.toast
import splitties.dimensions.dp

class TypingStatsFragment : Fragment() {

    private var selectedRange: StatsTimeRange = StatsTimeRange.ALL

    private lateinit var rangeCharsValue: TextView
    private lateinit var rangeCommitsValue: TextView
    private lateinit var todayCharsValue: TextView
    private lateinit var weekCharsValue: TextView
    private lateinit var wordCloudView: WordCloudView
    private lateinit var topWordsContainer: LinearLayout
    private lateinit var rangeLabelText: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
                val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, bottom)
                insets
            }
        }

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = ctx.dp(16)
            setPadding(pad, pad, pad, pad)
        }

        // Toggle card
        val toggleCard = createCard(ctx)
        val toggleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = ctx.dp(16)
            setPadding(p, ctx.dp(12), p, ctx.dp(12))
        }
        val toggleLabelCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        toggleLabelCol.addView(TextView(ctx).apply {
            setText(R.string.typing_stats_enable)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        toggleLabelCol.addView(TextView(ctx).apply {
            setText(R.string.typing_stats_enable_summary)
            textSize = 13f
            alpha = 0.75f
        })
        val enableSwitch = MaterialSwitch(ctx).apply {
            isChecked = TypingStatsManager.enabled
            setOnCheckedChangeListener { _, checked ->
                TypingStatsManager.enabled = checked
            }
        }
        toggleRow.addView(toggleLabelCol)
        toggleRow.addView(enableSwitch)
        toggleCard.addView(toggleRow)
        root.addView(toggleCard, cardParams(ctx))

        // Time range filter chips: 所有 / 年 / 月 / 周 / 日
        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
        }
        val chipGroup = ChipGroup(ctx).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val rangeDefs = listOf(
            StatsTimeRange.ALL to R.string.typing_stats_range_all,
            StatsTimeRange.YEAR to R.string.typing_stats_range_year,
            StatsTimeRange.MONTH to R.string.typing_stats_range_month,
            StatsTimeRange.WEEK to R.string.typing_stats_range_week,
            StatsTimeRange.DAY to R.string.typing_stats_range_day
        )
        rangeDefs.forEach { (range, labelRes) ->
            val chip = Chip(ctx).apply {
                id = View.generateViewId()
                setText(labelRes)
                isCheckable = true
                isChecked = range == selectedRange
                setOnClickListener {
                    selectedRange = range
                    refreshData()
                }
            }
            chipGroup.addView(chip)
        }
        chipScroll.addView(chipGroup)
        root.addView(chipScroll, cardParams(ctx))

        // Summary 2x2 clickable metrics grid (click any card to open detailed breakdown)
        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val (rangeCharsCard, rangeCharsVal) = createMetricCard(
            ctx,
            R.string.typing_stats_range_chars,
            clickable = true
        ) { showDetailDialog(selectedRange) }
        val (rangeCommitsCard, rangeCommitsVal) = createMetricCard(
            ctx,
            R.string.typing_stats_range_commits,
            clickable = true
        ) { showDetailDialog(selectedRange) }
        rangeCharsValue = rangeCharsVal
        rangeCommitsValue = rangeCommitsVal
        row1.addView(rangeCharsCard, metricParams(ctx, endMargin = ctx.dp(6)))
        row1.addView(rangeCommitsCard, metricParams(ctx, startMargin = ctx.dp(6)))
        root.addView(row1, cardParams(ctx))

        val row2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val (todayCard, todayVal) = createMetricCard(
            ctx,
            R.string.typing_stats_today_chars,
            clickable = true
        ) { showDetailDialog(StatsTimeRange.DAY) }
        val (weekCard, weekVal) = createMetricCard(
            ctx,
            R.string.typing_stats_week_chars,
            clickable = true
        ) { showDetailDialog(StatsTimeRange.WEEK) }
        todayCharsValue = todayVal
        weekCharsValue = weekVal
        row2.addView(todayCard, metricParams(ctx, endMargin = ctx.dp(6)))
        row2.addView(weekCard, metricParams(ctx, startMargin = ctx.dp(6)))
        root.addView(row2, cardParams(ctx))

        // Detail entry button
        val detailBtn = MaterialButton(
            ctx,
            null,
            com.google.android.material.R.attr.materialButtonTonalStyle
        ).apply {
            setText(R.string.typing_stats_view_details)
            setOnClickListener { showDetailDialog(selectedRange) }
        }
        root.addView(detailBtn, cardParams(ctx))

        // Word Cloud Card
        val cloudCard = createCard(ctx)
        val cloudCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = ctx.dp(16)
            setPadding(p, p, p, p)
        }
        val cloudHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        cloudHeader.addView(TextView(ctx).apply {
            setText(R.string.typing_stats_word_cloud)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        rangeLabelText = TextView(ctx).apply {
            textSize = 12f
            alpha = 0.72f
        }
        cloudHeader.addView(rangeLabelText)
        cloudCol.addView(cloudHeader)

        wordCloudView = WordCloudView(ctx)
        cloudCol.addView(
            wordCloudView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(260)).apply {
                topMargin = ctx.dp(8)
            }
        )
        cloudCard.addView(cloudCol)
        root.addView(cloudCard, cardParams(ctx))

        // Top Words Card
        val topCard = createCard(ctx)
        val topCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = ctx.dp(16)
            setPadding(p, p, p, p)
        }
        topCol.addView(TextView(ctx).apply {
            setText(R.string.typing_stats_top_words)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        topWordsContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        topCol.addView(
            topWordsContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(8) }
        )
        topCard.addView(topCol)
        root.addView(topCard, cardParams(ctx))

        // Clear button
        val clearBtn = MaterialButton(
            ctx,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            setText(R.string.typing_stats_clear)
            setOnClickListener {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(R.string.typing_stats_clear)
                    .setMessage(R.string.typing_stats_clear_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        TypingStatsManager.clearAll()
                        refreshData()
                        ctx.toast(getString(R.string.typing_stats_cleared))
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        root.addView(
            clearBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(4) }
        )

        scroll.addView(root)
        refreshData()
        return scroll
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun rangeTitle(range: StatsTimeRange): String = getString(
        when (range) {
            StatsTimeRange.ALL -> R.string.typing_stats_range_all
            StatsTimeRange.YEAR -> R.string.typing_stats_range_year
            StatsTimeRange.MONTH -> R.string.typing_stats_range_month
            StatsTimeRange.WEEK -> R.string.typing_stats_range_week
            StatsTimeRange.DAY -> R.string.typing_stats_range_day
        }
    )

    private fun refreshData() {
        val ctx = context ?: return
        val snap = TypingStatsManager.getSnapshot()
        val filtered = TypingStatsManager.getFilteredStats(selectedRange, snap)

        rangeCharsValue.text = filtered.chars.toString()
        rangeCommitsValue.text = filtered.commits.toString()
        todayCharsValue.text = TypingStatsManager.getTodayChars(snap).toString()
        weekCharsValue.text = TypingStatsManager.getLast7DaysChars(snap).toString()
        rangeLabelText.text = rangeTitle(selectedRange)

        wordCloudView.setWords(filtered.wordFreq)

        topWordsContainer.removeAllViews()
        val topList = filtered.wordFreq.entries.sortedByDescending { it.value }.take(20)
        if (topList.isEmpty()) {
            topWordsContainer.addView(TextView(ctx).apply {
                setText(R.string.typing_stats_empty_cloud)
                textSize = 13f
                alpha = 0.7f
            })
            return
        }
        val maxVal = topList.first().value.coerceAtLeast(1)
        topList.forEachIndexed { idx, (word, count) ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, ctx.dp(4), 0, ctx.dp(4))
            }
            val rankWord = TextView(ctx).apply {
                text = "${idx + 1}. $word"
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f)
            }
            val bar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = maxVal
                progress = count
                layoutParams = LinearLayout.LayoutParams(0, ctx.dp(8), 1.5f).apply {
                    marginStart = ctx.dp(8)
                    marginEnd = ctx.dp(8)
                }
            }
            val countTv = TextView(ctx).apply {
                text = count.toString()
                textSize = 13f
                gravity = Gravity.END
                minWidth = ctx.dp(36)
            }
            row.addView(rankWord)
            row.addView(bar)
            row.addView(countTv)
            topWordsContainer.addView(row)
        }
    }

    private fun showDetailDialog(initialRange: StatsTimeRange) {
        val ctx = requireContext()
        var activeRange = initialRange

        val dialogRoot = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = ctx.dp(16)
            setPadding(pad, ctx.dp(12), pad, ctx.dp(8))
        }

        val chipScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val chipGroup = ChipGroup(ctx).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val contentScroll = ScrollView(ctx)
        val contentCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ctx.dp(8), 0, ctx.dp(8))
        }
        contentScroll.addView(contentCol)

        fun renderDetail() {
            contentCol.removeAllViews()
            val stats = TypingStatsManager.getFilteredStats(activeRange)
            contentCol.addView(TextView(ctx).apply {
                text = getString(
                    R.string.typing_stats_detail_summary,
                    rangeTitle(activeRange),
                    stats.chars,
                    stats.commits,
                    stats.dailyBreakdown.size
                )
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, 0, 0, ctx.dp(10))
            })

            // Daily breakdown section
            contentCol.addView(TextView(ctx).apply {
                setText(R.string.typing_stats_daily_breakdown)
                textSize = 13f
                alpha = 0.78f
                setPadding(0, ctx.dp(4), 0, ctx.dp(6))
            })
            if (stats.dailyBreakdown.isEmpty()) {
                contentCol.addView(TextView(ctx).apply {
                    setText(R.string.typing_stats_empty_cloud)
                    textSize = 13f
                    alpha = 0.65f
                })
            } else {
                val maxDayChars = stats.dailyBreakdown.maxOf { it.second }.coerceAtLeast(1L)
                stats.dailyBreakdown.take(60).forEach { (date, chars, commits) ->
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, ctx.dp(3), 0, ctx.dp(3))
                    }
                    row.addView(TextView(ctx).apply {
                        text = date
                        textSize = 12f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f)
                    })
                    row.addView(ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = maxDayChars.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        progress = chars.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        layoutParams = LinearLayout.LayoutParams(0, ctx.dp(6), 1.3f).apply {
                            marginStart = ctx.dp(6)
                            marginEnd = ctx.dp(6)
                        }
                    })
                    row.addView(TextView(ctx).apply {
                        text = "${chars}字 / ${commits}次"
                        textSize = 12f
                        gravity = Gravity.END
                    })
                    contentCol.addView(row)
                }
            }

            // Top 50 words section
            val topWords = stats.wordFreq.entries.sortedByDescending { it.value }.take(50)
            if (topWords.isNotEmpty()) {
                contentCol.addView(TextView(ctx).apply {
                    setText(R.string.typing_stats_top_50_words)
                    textSize = 13f
                    alpha = 0.78f
                    setPadding(0, ctx.dp(12), 0, ctx.dp(6))
                })
                topWords.forEachIndexed { idx, (word, count) ->
                    val row = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, ctx.dp(2), 0, ctx.dp(2))
                    }
                    row.addView(TextView(ctx).apply {
                        text = "${idx + 1}. $word"
                        textSize = 13f
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    row.addView(TextView(ctx).apply {
                        text = count.toString()
                        textSize = 13f
                        alpha = 0.75f
                    })
                    contentCol.addView(row)
                }
            }
        }

        val rangeDefs = listOf(
            StatsTimeRange.ALL to R.string.typing_stats_range_all,
            StatsTimeRange.YEAR to R.string.typing_stats_range_year,
            StatsTimeRange.MONTH to R.string.typing_stats_range_month,
            StatsTimeRange.WEEK to R.string.typing_stats_range_week,
            StatsTimeRange.DAY to R.string.typing_stats_range_day
        )
        rangeDefs.forEach { (range, labelRes) ->
            chipGroup.addView(Chip(ctx).apply {
                id = View.generateViewId()
                setText(labelRes)
                isCheckable = true
                isChecked = range == activeRange
                setOnClickListener {
                    activeRange = range
                    renderDetail()
                }
            })
        }
        chipScroll.addView(chipGroup)
        dialogRoot.addView(chipScroll)
        dialogRoot.addView(
            contentScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(380))
        )
        renderDetail()

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.typing_stats_detail_title)
            .setView(dialogRoot)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun createCard(ctx: android.content.Context): MaterialCardView {
        return MaterialCardView(ctx).apply {
            radius = ctx.dp(16).toFloat()
            cardElevation = 0f
            strokeWidth = ctx.dp(1)
            strokeColor = MaterialColors.getColor(
                this,
                com.google.android.material.R.attr.colorOutlineVariant,
                0x22888888
            )
        }
    }

    private fun createMetricCard(
        ctx: android.content.Context,
        labelRes: Int,
        clickable: Boolean = false,
        onClick: (() -> Unit)? = null
    ): Pair<MaterialCardView, TextView> {
        val card = createCard(ctx).apply {
            isClickable = clickable
            isFocusable = clickable
            if (onClick != null) {
                setOnClickListener { onClick() }
            }
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = ctx.dp(14)
            setPadding(p, p, p, p)
        }
        val valueTv = TextView(ctx).apply {
            text = "0"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(
                MaterialColors.getColor(
                    this,
                    androidx.appcompat.R.attr.colorPrimary,
                    0xFF6750A4.toInt()
                )
            )
        }
        val labelTv = TextView(ctx).apply {
            setText(labelRes)
            textSize = 12f
            alpha = 0.78f
        }
        col.addView(valueTv)
        col.addView(labelTv)
        if (clickable) {
            col.addView(TextView(ctx).apply {
                setText(R.string.typing_stats_tap_for_detail)
                textSize = 11f
                alpha = 0.55f
                setPadding(0, ctx.dp(4), 0, 0)
            })
        }
        card.addView(col)
        return card to valueTv
    }

    private fun cardParams(ctx: android.content.Context) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        bottomMargin = ctx.dp(12)
    }

    private fun metricParams(
        ctx: android.content.Context,
        startMargin: Int = 0,
        endMargin: Int = 0
    ) = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        this.marginStart = startMargin
        this.marginEnd = endMargin
    }
}
