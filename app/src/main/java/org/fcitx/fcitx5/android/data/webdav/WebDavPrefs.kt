/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.webdav

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.fcitx.fcitx5.android.utils.appContext

data class WebDavConfig(
    val serverUrl: String,
    val username: String,
    val password: String,
    val remoteDir: String,
    val backupFileName: String
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && backupFileName.isNotBlank()
}

/**
 * Stores WebDAV connection settings in a dedicated SharedPreferences file
 * (`webdav_sync_prefs.xml`) that is excluded from user-data zip export/import,
 * so credentials are never leaked into backup archives and restoring an older
 * backup never overwrites the device's current WebDAV configuration.
 */
object WebDavPrefs {

    const val PREFS_NAME = "webdav_sync_prefs"
    const val PREFS_FILE_NAME = "$PREFS_NAME.xml"

    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_REMOTE_DIR = "remote_dir"
    private const val KEY_BACKUP_FILE_NAME = "backup_file_name"
    private const val KEY_LAST_SYNC_TIME = "last_sync_time"
    private const val KEY_LAST_SYNC_DIRECTION = "last_sync_direction"

    const val DEFAULT_REMOTE_DIR = "fcitx5-android"
    const val DEFAULT_BACKUP_FILE_NAME = "fcitx5-android-backup.zip"

    const val DIRECTION_UPLOAD = "upload"
    const val DIRECTION_DOWNLOAD = "download"

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, "")?.trim().orEmpty()
        set(value) = prefs.edit { putString(KEY_SERVER_URL, value.trim()) }

    var username: String
        get() = prefs.getString(KEY_USERNAME, "")?.trim().orEmpty()
        set(value) = prefs.edit { putString(KEY_USERNAME, value.trim()) }

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_PASSWORD, value) }

    var remoteDir: String
        get() = prefs.getString(KEY_REMOTE_DIR, DEFAULT_REMOTE_DIR)?.trim().orEmpty()
        set(value) = prefs.edit { putString(KEY_REMOTE_DIR, value.trim().trim('/')) }

    var backupFileName: String
        get() = prefs.getString(KEY_BACKUP_FILE_NAME, DEFAULT_BACKUP_FILE_NAME)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_BACKUP_FILE_NAME
        set(value) {
            val cleaned = value.trim().substringAfterLast('/')
            val normalized = when {
                cleaned.isEmpty() -> DEFAULT_BACKUP_FILE_NAME
                cleaned.endsWith(".zip", ignoreCase = true) -> cleaned
                else -> "$cleaned.zip"
            }
            prefs.edit { putString(KEY_BACKUP_FILE_NAME, normalized) }
        }

    var lastSyncTime: Long
        get() = prefs.getLong(KEY_LAST_SYNC_TIME, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_SYNC_TIME, value) }

    var lastSyncDirection: String
        get() = prefs.getString(KEY_LAST_SYNC_DIRECTION, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_SYNC_DIRECTION, value) }

    fun getConfig(): WebDavConfig = WebDavConfig(
        serverUrl = serverUrl,
        username = username,
        password = password,
        remoteDir = remoteDir,
        backupFileName = backupFileName
    )
}
