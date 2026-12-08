/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.webdav

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import org.fcitx.fcitx5.android.utils.appContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WebDavConfig(
    val serverUrl: String,
    val username: String,
    val password: String,
    val remoteDir: String,
    val deviceName: String,
    val backupFilePrefix: String
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank()

    fun generateBackupFileName(timestamp: Long = System.currentTimeMillis()): String {
        val safePrefix = sanitizeSegment(backupFilePrefix).ifEmpty { WebDavPrefs.DEFAULT_BACKUP_PREFIX }
        val safeDevice = sanitizeSegment(deviceName).ifEmpty { WebDavPrefs.defaultDeviceName() }
        val timeTag = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timestamp))
        return "${safePrefix}_${safeDevice}_${timeTag}.zip"
    }

    companion object {
        private val unsafeChars = Regex("""[^A-Za-z0-9._-]+""")

        fun sanitizeSegment(raw: String): String {
            return raw.trim()
                .replace(unsafeChars, "-")
                .trim('-', '.', '_')
        }
    }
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
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_BACKUP_PREFIX = "backup_file_prefix"
    private const val KEY_LAST_SYNC_TIME = "last_sync_time"
    private const val KEY_LAST_SYNC_DIRECTION = "last_sync_direction"
    private const val KEY_LAST_SYNC_FILE = "last_sync_file"

    const val DEFAULT_REMOTE_DIR = "fcitx5-android"
    const val DEFAULT_BACKUP_PREFIX = "fcitx5-android"

    const val DIRECTION_UPLOAD = "upload"
    const val DIRECTION_DOWNLOAD = "download"

    fun defaultDeviceName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        return WebDavConfig.sanitizeSegment(model).ifEmpty { "Android" }
    }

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

    var deviceName: String
        get() = prefs.getString(KEY_DEVICE_NAME, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: defaultDeviceName()
        set(value) {
            val cleaned = WebDavConfig.sanitizeSegment(value).ifEmpty { defaultDeviceName() }
            prefs.edit { putString(KEY_DEVICE_NAME, cleaned) }
        }

    var backupFilePrefix: String
        get() = prefs.getString(KEY_BACKUP_PREFIX, DEFAULT_BACKUP_PREFIX)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_BACKUP_PREFIX
        set(value) {
            val cleaned = WebDavConfig.sanitizeSegment(value).ifEmpty { DEFAULT_BACKUP_PREFIX }
            prefs.edit { putString(KEY_BACKUP_PREFIX, cleaned) }
        }

    var lastSyncTime: Long
        get() = prefs.getLong(KEY_LAST_SYNC_TIME, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_SYNC_TIME, value) }

    var lastSyncDirection: String
        get() = prefs.getString(KEY_LAST_SYNC_DIRECTION, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_SYNC_DIRECTION, value) }

    var lastSyncFile: String
        get() = prefs.getString(KEY_LAST_SYNC_FILE, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_LAST_SYNC_FILE, value) }

    fun getConfig(): WebDavConfig = WebDavConfig(
        serverUrl = serverUrl,
        username = username,
        password = password,
        remoteDir = remoteDir,
        deviceName = deviceName,
        backupFilePrefix = backupFilePrefix
    )
}
