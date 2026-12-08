/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.webdav.WebDavPrefs
import org.fcitx.fcitx5.android.data.webdav.WebDavSyncManager
import org.fcitx.fcitx5.android.ui.common.PaddingPreferenceFragment
import org.fcitx.fcitx5.android.ui.common.withLoadingDialog
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import org.fcitx.fcitx5.android.utils.AppUtil
import org.fcitx.fcitx5.android.utils.addCategory
import org.fcitx.fcitx5.android.utils.addPreference
import org.fcitx.fcitx5.android.utils.formatDateTime
import org.fcitx.fcitx5.android.utils.importErrorDialog
import org.fcitx.fcitx5.android.utils.toast
import splitties.dimensions.dp

class WebDavSyncFragment : PaddingPreferenceFragment() {

    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var serverUrlPref: Preference
    private lateinit var usernamePref: Preference
    private lateinit var passwordPref: Preference
    private lateinit var remoteDirPref: Preference
    private lateinit var backupFileNamePref: Preference
    private lateinit var syncStatusPref: Preference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        preferenceScreen = preferenceManager.createPreferenceScreen(ctx).apply {
            addCategory(R.string.webdav_server_settings) {
                serverUrlPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_server_url)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_server_url,
                            hintRes = R.string.webdav_server_url_hint,
                            initialValue = WebDavPrefs.serverUrl,
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                        ) { value ->
                            WebDavPrefs.serverUrl = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(serverUrlPref)

                usernamePref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_username)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_username,
                            hintRes = R.string.webdav_username,
                            initialValue = WebDavPrefs.username,
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                        ) { value ->
                            WebDavPrefs.username = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(usernamePref)

                passwordPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_password)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_password,
                            hintRes = R.string.webdav_password_hint,
                            initialValue = WebDavPrefs.password,
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        ) { value ->
                            WebDavPrefs.password = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(passwordPref)

                remoteDirPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_remote_dir)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_remote_dir,
                            hintRes = R.string.webdav_remote_dir_hint,
                            initialValue = WebDavPrefs.remoteDir,
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                        ) { value ->
                            WebDavPrefs.remoteDir = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(remoteDirPref)

                backupFileNamePref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_backup_filename)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_backup_filename,
                            hintRes = R.string.webdav_backup_filename_hint,
                            initialValue = WebDavPrefs.backupFileName,
                            inputType = InputType.TYPE_CLASS_TEXT
                        ) { value ->
                            WebDavPrefs.backupFileName = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(backupFileNamePref)

                addPreference(R.string.webdav_test_connection) {
                    testWebDavConnection()
                }
            }

            addCategory(R.string.webdav_sync_actions) {
                syncStatusPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    isSelectable = false
                    setTitle(R.string.webdav_last_sync)
                }
                addPreference(syncStatusPref)

                addPreference(
                    R.string.webdav_upload_user_data,
                    R.string.webdav_upload_user_data_summary
                ) {
                    uploadToWebDav()
                }

                addPreference(
                    R.string.webdav_download_user_data,
                    R.string.webdav_download_user_data_summary
                ) {
                    confirmDownloadFromWebDav()
                }
            }
        }
        refreshSummaries()
    }

    private fun refreshSummaries() {
        val notSet = getString(R.string.webdav_not_set)
        serverUrlPref.summary = WebDavPrefs.serverUrl.ifEmpty { notSet }
        usernamePref.summary = WebDavPrefs.username.ifEmpty { notSet }
        passwordPref.summary = if (WebDavPrefs.password.isEmpty()) notSet else "••••••••"
        remoteDirPref.summary = WebDavPrefs.remoteDir.ifEmpty { "/" }
        backupFileNamePref.summary = WebDavPrefs.backupFileName

        val lastTime = WebDavPrefs.lastSyncTime
        syncStatusPref.summary = if (lastTime <= 0L) {
            getString(R.string.webdav_never_synced)
        } else {
            val formattedTime = formatDateTime(lastTime)
            when (WebDavPrefs.lastSyncDirection) {
                WebDavPrefs.DIRECTION_UPLOAD -> getString(R.string.webdav_last_sync_upload, formattedTime)
                WebDavPrefs.DIRECTION_DOWNLOAD -> getString(R.string.webdav_last_sync_download, formattedTime)
                else -> formattedTime
            }
        }
    }

    private fun showTextInputDialog(
        titleRes: Int,
        hintRes: Int,
        initialValue: String,
        inputType: Int,
        onSave: (String) -> Unit
    ) {
        val ctx = requireContext()
        val editText = EditText(ctx).apply {
            setText(initialValue)
            setHint(hintRes)
            this.inputType = inputType
            isSingleLine = true
            setSelection(text?.length ?: 0)
        }
        val container = FrameLayout(ctx).apply {
            val horizontalPadding = ctx.dp(20)
            val verticalPadding = ctx.dp(8)
            setPadding(horizontalPadding, verticalPadding, horizontalPadding, 0)
            addView(editText)
        }
        AlertDialog.Builder(ctx)
            .setTitle(titleRes)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                onSave(editText.text?.toString().orEmpty())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun testWebDavConnection() {
        val ctx = requireContext()
        lifecycleScope.withLoadingDialog(ctx) {
            WebDavSyncManager.testConnection()
                .onSuccess { remoteInfo ->
                    val message = if (remoteInfo != null) {
                        val sizeText = remoteInfo.contentLength?.let { bytes ->
                            android.text.format.Formatter.formatShortFileSize(ctx, bytes)
                        } ?: "?"
                        getString(R.string.webdav_test_success_with_backup, sizeText)
                    } else {
                        getString(R.string.webdav_test_success)
                    }
                    ctx.toast(message)
                }
                .onFailure { e ->
                    ctx.toast(getString(R.string.webdav_test_failed, e.localizedMessage ?: e.toString()))
                }
        }
    }

    private fun uploadToWebDav() {
        val ctx = requireContext()
        lifecycleScope.withLoadingDialog(ctx) {
            WebDavSyncManager.uploadUserData(
                saveFcitx = {
                    viewModel.fcitx.runOnReady {
                        save()
                    }
                }
            ).onSuccess { timestamp ->
                refreshSummaries()
                ctx.toast(getString(R.string.webdav_upload_success, formatDateTime(timestamp)))
            }.onFailure { e ->
                ctx.toast(getString(R.string.webdav_upload_failed, e.localizedMessage ?: e.toString()))
            }
        }
    }

    private fun confirmDownloadFromWebDav() {
        val ctx = requireContext()
        AlertDialog.Builder(ctx)
            .setIconAttribute(android.R.attr.alertDialogIcon)
            .setTitle(R.string.webdav_download_user_data)
            .setMessage(R.string.confirm_webdav_download_user_data)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                downloadFromWebDav()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun downloadFromWebDav() {
        val ctx = requireContext()
        lifecycleScope.withLoadingDialog(ctx) {
            WebDavSyncManager.downloadAndImportUserData()
                .onSuccess { metadata ->
                    refreshSummaries()
                    AppUtil.showRestartNotification(ctx)
                    val exportTime = formatDateTime(metadata.exportTime)
                    ctx.toast(getString(R.string.user_data_imported, exportTime))
                    lifecycleScope.launch {
                        delay(400L)
                        AppUtil.exit()
                    }
                }
                .onFailure { e ->
                    ctx.importErrorDialog(e)
                }
        }
    }
}
