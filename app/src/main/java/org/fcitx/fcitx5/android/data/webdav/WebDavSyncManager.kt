/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.webdav

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.daemon.FcitxDaemon
import org.fcitx.fcitx5.android.data.UserDataManager
import org.fcitx.fcitx5.android.utils.appContext
import org.fcitx.fcitx5.android.utils.errorRuntime
import java.io.File
import java.util.zip.ZipInputStream

object WebDavSyncManager {

    suspend fun testConnection(config: WebDavConfig = WebDavPrefs.getConfig()): Result<WebDavClient.RemoteFileInfo?> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            WebDavClient.testConnection(config).getOrThrow()
            WebDavClient.statBackupFile(config).getOrNull()
        }
    }

    /**
     * Flush Fcitx5 in-memory state via [saveFcitx], export user data to a temporary zip,
     * and upload it to the configured WebDAV server.
     */
    suspend fun uploadUserData(
        saveFcitx: suspend () -> Unit,
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<Long> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            saveFcitx()
            val timestamp = System.currentTimeMillis()
            val tempFile = File.createTempFile("webdav_export_", ".zip", appContext.cacheDir)
            try {
                withContext(Dispatchers.IO) {
                    tempFile.outputStream().use { out ->
                        UserDataManager.export(out, timestamp).getOrThrow()
                    }
                }
                WebDavClient.uploadFile(config, tempFile).getOrThrow()
                WebDavPrefs.lastSyncTime = timestamp
                WebDavPrefs.lastSyncDirection = WebDavPrefs.DIRECTION_UPLOAD
                timestamp
            } finally {
                tempFile.delete()
            }
        }
    }

    /**
     * Download the backup archive from WebDAV, validate it contains `metadata.json`,
     * then safely stop Fcitx5 and import user data. Restarts Fcitx5 automatically if
     * import fails after stopping the daemon.
     */
    suspend fun downloadAndImportUserData(
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<UserDataManager.Metadata> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            val tempFile = File.createTempFile("webdav_import_", ".zip", appContext.cacheDir)
            var fcitxStopped = false
            try {
                // Download and validate zip archive BEFORE stopping Fcitx5
                WebDavClient.downloadFile(config, tempFile).getOrThrow()
                val hasMetadata = withContext(Dispatchers.IO) {
                    var found = false
                    ZipInputStream(tempFile.inputStream().buffered()).use { zis ->
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            if (entry.name == "metadata.json") {
                                found = true
                                break
                            }
                        }
                    }
                    found
                }
                if (!hasMetadata) {
                    errorRuntime(R.string.exception_user_data_metadata)
                }

                // Stop Fcitx5 before overwriting local user data files
                FcitxDaemon.stopFcitx()
                fcitxStopped = true
                val metadata = withContext(Dispatchers.IO) {
                    tempFile.inputStream().buffered().use { input ->
                        UserDataManager.import(input).getOrThrow()
                    }
                }
                WebDavPrefs.lastSyncTime = System.currentTimeMillis()
                WebDavPrefs.lastSyncDirection = WebDavPrefs.DIRECTION_DOWNLOAD
                metadata
            } catch (e: Exception) {
                if (fcitxStopped) {
                    FcitxDaemon.startFcitx()
                }
                throw e
            } finally {
                tempFile.delete()
            }
        }
    }
}
