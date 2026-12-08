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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.stats.TypingStatsManager
import org.fcitx.fcitx5.android.utils.toast
import splitties.dimensions.dp

class TypingStatsFragment : Fragment() {

    private lateinit var todayCharsValue: TextView
    private lateinit var weekCharsValue: TextView
    private lateinit var totalCharsValue: TextView
    private lateinit var totalCommitsValue: TextView
    private lateinit var wordCloudView: WordCloudView
    private lateinit var topWordsContainer: LinearLayout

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

        // Summary 2x2 metrics grid
        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val (todayCard, todayVal) = createMetricCard(ctx, R.string.typing_stats_today_chars)
        val (weekCard, weekVal) = createMetricCard(ctx, R.string.typing_stats_week_chars)
        todayCharsValue = todayVal
        weekCharsValue = weekVal
        row1.addView(todayCard, metricParams(ctx, endMargin = ctx.dp(6)))
        row1.addView(weekCard, metricParams(ctx, startMargin = ctx.dp(6)))
        root.addView(row1, cardParams(ctx))

        val row2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val (totalCard, totalVal) = createMetricCard(ctx, R.string.typing_stats_total_chars)
        val (commitsCard, commitsVal) = createMetricCard(ctx, R.string.typing_stats_total_commits)
        totalCharsValue = totalVal
        totalCommitsValue = commitsVal
        row2.addView(totalCard, metricParams(ctx, endMargin = ctx.dp(6)))
        row2.addView(commitsCard, metricParams(ctx, startMargin = ctx.dp(6)))
        root.addView(row2, cardParams(ctx))

        // Word Cloud Card
        val cloudCard = createCard(ctx)
        val cloudCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = ctx.dp(16)
            setPadding(p, p, p, p)
        }
        cloudCol.addView(TextView(ctx).apply {
            setText(R.string.typing_stats_word_cloud)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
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

    private fun refreshData() {
        val ctx = context ?: return
        val snap = TypingStatsManager.getSnapshot()
        todayCharsValue.text = TypingStatsManager.getTodayChars(snap).toString()
        weekCharsValue.text = TypingStatsManager.getLast7DaysChars(snap).toString()
        totalCharsValue.text = snap.totalChars.toString()
        totalCommitsValue.text = snap.totalCommits.toString()

        wordCloudView.setWords(snap.wordFreq)

        topWordsContainer.removeAllViews()
        val topList = snap.wordFreq.entries.sortedByDescending { it.value }.take(20)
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
        labelRes: Int
    ): Pair<MaterialCardView, TextView> {
        val card = createCard(ctx)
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
