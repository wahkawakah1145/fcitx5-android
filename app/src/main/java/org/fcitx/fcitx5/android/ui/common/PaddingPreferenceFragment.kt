/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.common

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.CallSuper
import androidx.core.graphics.ColorUtils
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import com.google.android.material.color.MaterialColors
import org.fcitx.fcitx5.android.ui.main.modified.MyPreferenceFragment
import org.fcitx.fcitx5.android.utils.applyNavBarInsetsBottomPadding

abstract class PaddingPreferenceFragment : MyPreferenceFragment() {

    @CallSuper
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ) = super.onCreateView(inflater, container, savedInstanceState).apply {
        listView.applyNavBarInsetsBottomPadding()
    }

    @CallSuper
    override fun onResume() {
        super.onResume()
        val key = pendingScrollToKey ?: return
        if (findPreference<Preference>(key) == null) return
        pendingScrollToKey = null
        listView?.post {
            scrollToPreference(key)
            listView?.postDelayed({
                highlightPreferenceRow(key)
            }, 220L)
        }
    }

    private fun highlightPreferenceRow(key: String) {
        val rv = listView ?: return
        val callback = rv.adapter as? PreferenceGroup.PreferencePositionCallback ?: return
        val pos = callback.getPreferenceAdapterPosition(key)
        if (pos < 0) return
        val holder = rv.findViewHolderForAdapterPosition(pos) ?: return
        val itemView = holder.itemView
        val originalBg = itemView.background
        val accent = MaterialColors.getColor(
            itemView,
            androidx.appcompat.R.attr.colorPrimary,
            0xFF3F51B5.toInt()
        )
        val highlightDrawable = ColorDrawable(ColorUtils.setAlphaComponent(accent, 0))
        itemView.background = highlightDrawable
        ValueAnimator.ofInt(84, 0).apply {
            duration = 950L
            addUpdateListener { anim ->
                highlightDrawable.color = ColorUtils.setAlphaComponent(accent, anim.animatedValue as Int)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    itemView.background = originalBg
                }

                override fun onAnimationCancel(animation: Animator) {
                    itemView.background = originalBg
                }
            })
            start()
        }
    }

    companion object {
        @Volatile
        var pendingScrollToKey: String? = null
    }
}
