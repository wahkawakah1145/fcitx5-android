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

    data class UploadResult(
        val fileName: String,
        val timestamp: Long
    )

    suspend fun testConnection(
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<List<WebDavClient.RemoteBackupItem>> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            WebDavClient.testConnection(config).getOrThrow()
            WebDavClient.listBackupFiles(config).getOrDefault(emptyList())
        }
    }

    suspend fun listRemoteBackups(
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<List<WebDavClient.RemoteBackupItem>> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return WebDavClient.listBackupFiles(config)
    }

    /**
     * Flush Fcitx5 in-memory state via [saveFcitx], export user data to a temporary zip,
     * and upload it as `<prefix>_<deviceName>_<yyyyMMdd-HHmmss>.zip`.
     */
    suspend fun uploadUserData(
        saveFcitx: suspend () -> Unit,
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<UploadResult> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            saveFcitx()
            val timestamp = System.currentTimeMillis()
            val fileName = config.generateBackupFileName(timestamp)
            val tempFile = File.createTempFile("webdav_export_", ".zip", appContext.cacheDir)
            try {
                withContext(Dispatchers.IO) {
                    tempFile.outputStream().use { out ->
                        UserDataManager.export(out, timestamp).getOrThrow()
                    }
                }
                WebDavClient.uploadFileWithName(config, fileName, tempFile).getOrThrow()
                WebDavPrefs.lastSyncTime = timestamp
                WebDavPrefs.lastSyncDirection = WebDavPrefs.DIRECTION_UPLOAD
                WebDavPrefs.lastSyncFile = fileName
                UploadResult(fileName = fileName, timestamp = timestamp)
            } finally {
                tempFile.delete()
            }
        }
    }

    /**
     * Download the selected backup archive [fileName] from WebDAV, validate it contains
     * `metadata.json`, then safely stop Fcitx5 and import user data. Restarts Fcitx5
     * automatically if import fails after stopping the daemon.
     */
    suspend fun downloadAndImportUserData(
        fileName: String,
        config: WebDavConfig = WebDavPrefs.getConfig()
    ): Result<UserDataManager.Metadata> {
        if (!config.isConfigured) {
            return Result.failure(IllegalStateException(appContext.getString(R.string.webdav_not_configured)))
        }
        return runCatching {
            val tempFile = File.createTempFile("webdav_import_", ".zip", appContext.cacheDir)
            var fcitxStopped = false
            try {
                WebDavClient.downloadFileByName(config, fileName, tempFile).getOrThrow()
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

                FcitxDaemon.stopFcitx()
                fcitxStopped = true
                val metadata = withContext(Dispatchers.IO) {
                    tempFile.inputStream().buffered().use { input ->
                        UserDataManager.import(input).getOrThrow()
                    }
                }
                WebDavPrefs.lastSyncTime = System.currentTimeMillis()
                WebDavPrefs.lastSyncDirection = WebDavPrefs.DIRECTION_DOWNLOAD
                WebDavPrefs.lastSyncFile = fileName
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
