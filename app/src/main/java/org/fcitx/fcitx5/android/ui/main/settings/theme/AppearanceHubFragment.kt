/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.theme

import android.content.Intent
import android.os.Bundle
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.ui.common.PaddingPreferenceFragment
import org.fcitx.fcitx5.android.ui.main.settings.SettingsRoute
import org.fcitx.fcitx5.android.ui.main.settings.icon.IconThemeListActivity
import org.fcitx.fcitx5.android.utils.addPreference
import org.fcitx.fcitx5.android.utils.navigateWithAnim

/**
 * Unified Appearance & Theme hub combining:
 * - 菜单外观 (MD3 / Monet / manual color picker / swipe-back)
 * - 键盘主题 (Keyboard theme)
 * - 图标主题 (Icon theme)
 */
class AppearanceHubFragment : PaddingPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        preferenceScreen = preferenceManager.createPreferenceScreen(ctx).apply {
            addPreference(
                R.string.menu_appearance,
                R.string.menu_appearance_summary,
                icon = R.drawable.ic_baseline_palette_24
            ) {
                navigateWithAnim(SettingsRoute.AppTheme)
            }
            addPreference(
                R.string.keyboard_theme,
                R.string.keyboard_theme_summary,
                icon = R.drawable.ic_baseline_keyboard_24
            ) {
                navigateWithAnim(SettingsRoute.Theme)
            }
            addPreference(
                R.string.icon_theme,
                R.string.icon_theme_summary,
                icon = R.drawable.ic_icon_theme_24
            ) {
                startActivity(Intent(ctx, IconThemeListActivity::class.java))
            }
        }
    }
}
