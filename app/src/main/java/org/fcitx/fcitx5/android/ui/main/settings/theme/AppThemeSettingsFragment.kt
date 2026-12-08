/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.theme

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.ui.common.PaddingPreferenceFragment
import org.fcitx.fcitx5.android.utils.addCategory
import org.fcitx.fcitx5.android.utils.addPreference
import org.fcitx.fcitx5.android.utils.toast
import splitties.dimensions.dp

class AppThemeSettingsFragment : PaddingPreferenceFragment() {

    private lateinit var nightModePref: Preference
    private lateinit var monetSwitch: SwitchPreferenceCompat
    private lateinit var presetColorPref: Preference
    private lateinit var customColorPref: Preference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        preferenceScreen = preferenceManager.createPreferenceScreen(ctx).apply {
            addCategory(R.string.app_ui_appearance) {
                nightModePref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.ui_night_mode)
                    setOnPreferenceClickListener {
                        showNightModeDialog()
                        true
                    }
                }
                addPreference(nightModePref)

                monetSwitch = SwitchPreferenceCompat(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.ui_monet_dynamic_color)
                    setSummary(
                        if (AppUiThemeHelper.isMonetSupported) {
                            R.string.ui_monet_dynamic_color_summary
                        } else {
                            R.string.ui_monet_unsupported
                        }
                    )
                    isEnabled = AppUiThemeHelper.isMonetSupported
                    isChecked = AppUiThemeHelper.colorSource == AppUiThemeHelper.COLOR_MONET &&
                        AppUiThemeHelper.isMonetSupported
                    setOnPreferenceChangeListener { _, newValue ->
                        val enabled = newValue as Boolean
                        AppUiThemeHelper.colorSource = if (enabled) {
                            AppUiThemeHelper.COLOR_MONET
                        } else {
                            AppUiThemeHelper.COLOR_CUSTOM_SEED
                        }
                        refreshSummaries()
                        requireActivity().recreate()
                        true
                    }
                }
                addPreference(monetSwitch)

                presetColorPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.ui_color_presets)
                    setOnPreferenceClickListener {
                        showPresetColorDialog()
                        true
                    }
                }
                addPreference(presetColorPref)

                customColorPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.ui_custom_seed_color)
                    setOnPreferenceClickListener {
                        showManualColorPickerDialog()
                        true
                    }
                }
                addPreference(customColorPref)
            }

            addCategory(R.string.ui_modern_interactions) {
                addPreference(SwitchPreferenceCompat(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.ui_edge_swipe_back)
                    setSummary(R.string.ui_edge_swipe_back_summary)
                    isChecked = AppUiThemeHelper.swipeBackEnabled
                    setOnPreferenceChangeListener { _, newValue ->
                        AppUiThemeHelper.swipeBackEnabled = newValue as Boolean
                        true
                    }
                })
                addPreference(
                    R.string.ui_predictive_back_title,
                    R.string.ui_predictive_back_summary
                )
            }
        }
        refreshSummaries()
    }

    private fun refreshSummaries() {
        nightModePref.summary = when (AppUiThemeHelper.nightMode) {
            AppUiThemeHelper.NIGHT_LIGHT -> getString(R.string.ui_night_mode_light)
            AppUiThemeHelper.NIGHT_DARK -> getString(R.string.ui_night_mode_dark)
            else -> getString(R.string.ui_night_mode_system)
        }
        val useMonet = AppUiThemeHelper.colorSource == AppUiThemeHelper.COLOR_MONET &&
            AppUiThemeHelper.isMonetSupported
        monetSwitch.isChecked = useMonet
        val currentHex = AppUiThemeHelper.formatHex(AppUiThemeHelper.seedColor)
        val matchedPreset = AppUiThemeHelper.presets.find { it.color == AppUiThemeHelper.seedColor }
        presetColorPref.summary = if (useMonet) {
            getString(R.string.ui_color_overridden_by_monet)
        } else {
            matchedPreset?.let { getString(it.nameRes) } ?: currentHex
        }
        customColorPref.summary = if (useMonet) {
            getString(R.string.ui_color_overridden_by_monet)
        } else {
            currentHex
        }
    }

    private fun showNightModeDialog() {
        val ctx = requireContext()
        val items = arrayOf(
            getString(R.string.ui_night_mode_system),
            getString(R.string.ui_night_mode_light),
            getString(R.string.ui_night_mode_dark)
        )
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.ui_night_mode)
            .setSingleChoiceItems(items, AppUiThemeHelper.nightMode) { dialog, which ->
                AppUiThemeHelper.nightMode = which
                AppUiThemeHelper.applyNightMode()
                refreshSummaries()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showPresetColorDialog() {
        val ctx = requireContext()
        val names = AppUiThemeHelper.presets.map {
            "${getString(it.nameRes)} (${AppUiThemeHelper.formatHex(it.color)})"
        }.toTypedArray()
        val currentIdx = AppUiThemeHelper.presets.indexOfFirst { it.color == AppUiThemeHelper.seedColor }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.ui_color_presets)
            .setSingleChoiceItems(names, currentIdx) { dialog, which ->
                AppUiThemeHelper.colorSource = AppUiThemeHelper.COLOR_CUSTOM_SEED
                AppUiThemeHelper.seedColor = AppUiThemeHelper.presets[which].color
                dialog.dismiss()
                requireActivity().recreate()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showManualColorPickerDialog() {
        val ctx = requireContext()
        var r = Color.red(AppUiThemeHelper.seedColor)
        var g = Color.green(AppUiThemeHelper.seedColor)
        var b = Color.blue(AppUiThemeHelper.seedColor)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val padH = ctx.dp(20)
            val padV = ctx.dp(12)
            setPadding(padH, padV, padH, padV)
        }

        val preview = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ctx.dp(56)
            ).apply {
                bottomMargin = ctx.dp(12)
            }
        }
        val hexInput = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
            setText(AppUiThemeHelper.formatHex(Color.rgb(r, g, b)))
            hint = "#6750A4"
        }

        fun updatePreview(updateHex: Boolean = true) {
            val c = Color.rgb(r, g, b)
            preview.background = GradientDrawable().apply {
                cornerRadius = ctx.dp(12).toFloat()
                setColor(c)
            }
            if (updateHex) {
                hexInput.setText(AppUiThemeHelper.formatHex(c))
            }
        }

        container.addView(preview)

        fun addChannelSlider(label: String, initial: Int, onChange: (Int) -> Unit) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tv = TextView(ctx).apply {
                text = "$label: $initial"
                width = ctx.dp(64)
            }
            val sb = SeekBar(ctx).apply {
                max = 255
                progress = initial
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        tv.text = "$label: $progress"
                        if (fromUser) {
                            onChange(progress)
                            updatePreview(updateHex = true)
                        }
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            }
            row.addView(tv)
            row.addView(sb)
            container.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ctx.dp(6) })
        }

        addChannelSlider("R", r) { r = it }
        addChannelSlider("G", g) { g = it }
        addChannelSlider("B", b) { b = it }
        container.addView(hexInput)
        updatePreview(updateHex = false)

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.ui_custom_seed_color)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val parsed = AppUiThemeHelper.parseHexOrNull(hexInput.text?.toString().orEmpty())
                val finalColor = parsed ?: Color.rgb(r, g, b)
                if (parsed == null && hexInput.text?.toString()?.isNotBlank() == true) {
                    ctx.toast(getString(R.string.ui_invalid_hex_color))
                }
                AppUiThemeHelper.colorSource = AppUiThemeHelper.COLOR_CUSTOM_SEED
                AppUiThemeHelper.seedColor = finalColor
                requireActivity().recreate()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
