/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.dialog

import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import splitties.dimensions.dp

/**
 * Quick live adjuster dialog for keyboard height (%), horizontal side padding (dp),
 * and bottom padding (dp). Changes apply immediately via [AppPrefs.Keyboard] listeners.
 */
object QuickKeyboardSizeDialog {

    fun build(context: Context, service: FcitxInputMethodService): AlertDialog {
        val prefs = AppPrefs.getInstance().keyboard
        val isLandscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val heightPref = if (isLandscape) prefs.keyboardHeightPercentLandscape else prefs.keyboardHeightPercent
        val sidePref = if (isLandscape) prefs.keyboardSidePaddingLandscape else prefs.keyboardSidePadding
        val bottomPref = if (isLandscape) prefs.keyboardBottomPaddingLandscape else prefs.keyboardBottomPadding

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = context.dp(20)
            val padV = context.dp(12)
            setPadding(padH, padV, padH, padV)
        }

        val seekBars = mutableListOf<Triple<SeekBar, Int, Int>>()

        fun addSlider(
            labelRes: Int,
            unit: String,
            min: Int,
            max: Int,
            initial: Int,
            defaultValue: Int,
            onChanged: (Int) -> Unit
        ) {
            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleView = TextView(context).apply {
                setText(labelRes)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val valueView = TextView(context).apply {
                text = "$initial $unit"
                textSize = 14f
            }
            header.addView(titleView)
            header.addView(valueView)
            root.addView(header)

            val seekBar = SeekBar(context).apply {
                this.max = max - min
                progress = (initial - min).coerceIn(0, max - min)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        val value = min + progress
                        valueView.text = "$value $unit"
                        if (fromUser) {
                            onChanged(value)
                        }
                    }

                    override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                    override fun onStopTrackingTouch(sb: SeekBar?) = Unit
                })
            }
            val sbParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = context.dp(4)
                bottomMargin = context.dp(12)
            }
            root.addView(seekBar, sbParams)
            seekBars += Triple(seekBar, min, defaultValue)
        }

        addSlider(
            labelRes = R.string.quick_adjust_keyboard_height,
            unit = "%",
            min = 10,
            max = 90,
            initial = heightPref.getValue(),
            defaultValue = heightPref.defaultValue
        ) { heightPref.setValue(it) }

        addSlider(
            labelRes = R.string.quick_adjust_side_padding,
            unit = "dp",
            min = 0,
            max = 240,
            initial = sidePref.getValue(),
            defaultValue = sidePref.defaultValue
        ) { sidePref.setValue(it) }

        addSlider(
            labelRes = R.string.quick_adjust_bottom_padding,
            unit = "dp",
            min = 0,
            max = 240,
            initial = bottomPref.getValue(),
            defaultValue = bottomPref.defaultValue
        ) { bottomPref.setValue(it) }

        return AlertDialog.Builder(context)
            .setTitle(R.string.quick_adjust_keyboard_size)
            .setView(root)
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.quick_adjust_visual_drag) { _, _ ->
                service.inputView?.enterAdjustingMode()
            }
            .setNegativeButton(R.string.reset) { _, _ ->
                heightPref.setValue(heightPref.defaultValue)
                sidePref.setValue(sidePref.defaultValue)
                bottomPref.setValue(bottomPref.defaultValue)
            }
            .create()
    }
}
