/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.theme

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.utils.appContext

/**
 * Manages Material Design 3 (MD3) app UI appearance:
 * - Light / Dark / Follow System night mode
 * - Monet dynamic wallpaper colors (Android 12+)
 * - Preset MD3 tonal palettes & custom manual RGB/Hex seed color
 * - Edge swipe-back gesture preference
 */
object AppUiThemeHelper {

    private const val PREFS_NAME = "app_ui_theme_prefs"
    private const val KEY_NIGHT_MODE = "night_mode"
    private const val KEY_COLOR_SOURCE = "color_source"
    private const val KEY_SEED_COLOR = "seed_color"
    private const val KEY_SWIPE_BACK = "swipe_back_enabled"

    const val NIGHT_FOLLOW_SYSTEM = 0
    const val NIGHT_LIGHT = 1
    const val NIGHT_DARK = 2

    const val COLOR_MONET = 0
    const val COLOR_CUSTOM_SEED = 1

    const val DEFAULT_SEED_COLOR = 0xFF6750A4.toInt() // MD3 baseline purple

    data class ColorPreset(val nameRes: Int, val color: Int)

    val presets = listOf(
        ColorPreset(R.string.ui_color_preset_lavender, 0xFF6750A4.toInt()),
        ColorPreset(R.string.ui_color_preset_ocean, 0xFF006494.toInt()),
        ColorPreset(R.string.ui_color_preset_forest, 0xFF2E6B3E.toInt()),
        ColorPreset(R.string.ui_color_preset_sakura, 0xFFAD3B6C.toInt()),
        ColorPreset(R.string.ui_color_preset_sunset, 0xFFB85414.toInt()),
        ColorPreset(R.string.ui_color_preset_teal, 0xFF006A6A.toInt()),
        ColorPreset(R.string.ui_color_preset_crimson, 0xFFB3261E.toInt()),
        ColorPreset(R.string.ui_color_preset_slate, 0xFF4A5568.toInt()),
    )

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var nightMode: Int
        get() = prefs.getInt(KEY_NIGHT_MODE, NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit { putInt(KEY_NIGHT_MODE, value) }

    var colorSource: Int
        get() = prefs.getInt(
            KEY_COLOR_SOURCE,
            if (isMonetSupported) COLOR_MONET else COLOR_CUSTOM_SEED
        )
        set(value) = prefs.edit { putInt(KEY_COLOR_SOURCE, value) }

    var seedColor: Int
        get() = prefs.getInt(KEY_SEED_COLOR, DEFAULT_SEED_COLOR)
        set(value) = prefs.edit { putInt(KEY_SEED_COLOR, value or 0xFF000000.toInt()) }

    var swipeBackEnabled: Boolean
        get() = prefs.getBoolean(KEY_SWIPE_BACK, true)
        set(value) = prefs.edit { putBoolean(KEY_SWIPE_BACK, value) }

    val isMonetSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && DynamicColors.isDynamicColorAvailable()

    fun applyNightMode() {
        val mode = when (nightMode) {
            NIGHT_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            NIGHT_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    /**
     * Apply Material 3 DynamicColors (Monet wallpaper or custom seed color)
     * to [activity]. Must be called in `onCreate()` BEFORE `setContentView()`.
     */
    fun applyToActivity(activity: Activity) {
        applyNightMode()
        if (colorSource == COLOR_MONET && isMonetSupported) {
            DynamicColors.applyToActivityIfAvailable(activity)
            return
        }
        // Generate a full MD3 tonal scheme from the user's chosen seed color
        runCatching {
            val seedBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            seedBitmap.eraseColor(seedColor or 0xFF000000.toInt())
            val options = DynamicColorsOptions.Builder()
                .setContentBasedSource(seedBitmap)
                .build()
            DynamicColors.applyToActivityIfAvailable(activity, options)
            seedBitmap.recycle()
        }
    }

    fun formatHex(color: Int): String {
        return String.format("#%06X", color and 0xFFFFFF)
    }

    fun parseHexOrNull(input: String): Int? {
        val cleaned = input.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        return runCatching { Color.parseColor("#$cleaned") }.getOrNull()
    }
}
