/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.ui.main.settings.behavior

import android.os.Bundle
import android.text.InputType
import android.text.format.Formatter
import android.widget.EditText
import android.widget.FrameLayout
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.data.webdav.WebDavClient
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
    private lateinit var deviceNamePref: Preference
    private lateinit var backupPrefixPref: Preference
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

                deviceNamePref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_device_name)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_device_name,
                            hintRes = R.string.webdav_device_name_hint,
                            initialValue = WebDavPrefs.deviceName,
                            inputType = InputType.TYPE_CLASS_TEXT
                        ) { value ->
                            WebDavPrefs.deviceName = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(deviceNamePref)

                backupPrefixPref = Preference(ctx).apply {
                    isSingleLineTitle = false
                    isIconSpaceReserved = false
                    setTitle(R.string.webdav_backup_prefix)
                    setOnPreferenceClickListener {
                        showTextInputDialog(
                            titleRes = R.string.webdav_backup_prefix,
                            hintRes = R.string.webdav_backup_prefix_hint,
                            initialValue = WebDavPrefs.backupFilePrefix,
                            inputType = InputType.TYPE_CLASS_TEXT
                        ) { value ->
                            WebDavPrefs.backupFilePrefix = value
                            refreshSummaries()
                        }
                        true
                    }
                }
                addPreference(backupPrefixPref)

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
                    pickBackupAndRestore()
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
        deviceNamePref.summary = WebDavPrefs.deviceName
        backupPrefixPref.summary = "${WebDavPrefs.backupFilePrefix}_${WebDavPrefs.deviceName}_YYYYMMDD-HHMMSS.zip"

        val lastTime = WebDavPrefs.lastSyncTime
        syncStatusPref.summary = if (lastTime <= 0L) {
            getString(R.string.webdav_never_synced)
        } else {
            val formattedTime = formatDateTime(lastTime)
            val fileSuffix = WebDavPrefs.lastSyncFile.takeIf { it.isNotEmpty() }?.let { "\n$it" }.orEmpty()
            val base = when (WebDavPrefs.lastSyncDirection) {
                WebDavPrefs.DIRECTION_UPLOAD -> getString(R.string.webdav_last_sync_upload, formattedTime)
                WebDavPrefs.DIRECTION_DOWNLOAD -> getString(R.string.webdav_last_sync_download, formattedTime)
                else -> formattedTime
            }
            base + fileSuffix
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
        MaterialAlertDialogBuilder(ctx)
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
                .onSuccess { backups ->
                    val message = if (backups.isNotEmpty()) {
                        getString(R.string.webdav_test_success_count, backups.size)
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
            ).onSuccess { result ->
                refreshSummaries()
                ctx.toast(getString(R.string.webdav_upload_success, result.fileName))
            }.onFailure { e ->
                ctx.toast(getString(R.string.webdav_upload_failed, e.localizedMessage ?: e.toString()))
            }
        }
    }

    private fun pickBackupAndRestore() {
        val ctx = requireContext()
        lifecycleScope.withLoadingDialog(ctx) {
            WebDavSyncManager.listRemoteBackups()
                .onSuccess { backups ->
                    if (backups.isEmpty()) {
                        ctx.toast(getString(R.string.webdav_no_remote_backups))
                        return@onSuccess
                    }
                    showBackupPickerDialog(backups)
                }
                .onFailure { e ->
                    ctx.toast(getString(R.string.webdav_list_failed, e.localizedMessage ?: e.toString()))
                }
        }
    }

    private fun showBackupPickerDialog(backups: List<WebDavClient.RemoteBackupItem>) {
        val ctx = requireContext()
        val labels = backups.map { item ->
            val meta = buildList {
                item.contentLength?.let { add(Formatter.formatShortFileSize(ctx, it)) }
                item.lastModified?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (meta.isNotEmpty()) "${item.fileName}\n$meta" else item.fileName
        }.toTypedArray()

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.webdav_select_backup)
            .setItems(labels) { _, which ->
                confirmDownloadFromWebDav(backups[which].fileName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmDownloadFromWebDav(fileName: String) {
        val ctx = requireContext()
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.webdav_download_user_data)
            .setMessage(getString(R.string.confirm_webdav_download_selected, fileName))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                downloadFromWebDav(fileName)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun downloadFromWebDav(fileName: String) {
        val ctx = requireContext()
        lifecycleScope.withLoadingDialog(ctx) {
            WebDavSyncManager.downloadAndImportUserData(fileName)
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
