/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.webdav

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object WebDavClient {

    data class RemoteFileInfo(
        val contentLength: Long?,
        val lastModified: String?
    )

    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()
    private val zipMediaType = "application/zip".toMediaType()

    private const val PROPFIND_BODY =
        """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:getlastmodified/>
    <d:getcontentlength/>
    <d:resourcetype/>
  </d:prop>
</d:propfind>"""

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val contentLengthRegex =
        Regex("""<[^:>]*:?getcontentlength[^>]*>\s*(\d+)\s*</[^:>]*:?getcontentlength>""", RegexOption.IGNORE_CASE)
    private val lastModifiedRegex =
        Regex("""<[^:>]*:?getlastmodified[^>]*>\s*([^<]+?)\s*</[^:>]*:?getlastmodified>""", RegexOption.IGNORE_CASE)

    private fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) throw IOException("WebDAV URL is empty")
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull()
            ?: throw IOException("Invalid WebDAV URL: $rawUrl")
        return parsed.toString().trimEnd('/')
    }

    private fun buildDirSegments(remoteDir: String): List<String> =
        remoteDir.split('/').map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }

    private fun buildUrl(baseUrl: String, segments: List<String>, trailingSlash: Boolean = false): String {
        val builder = baseUrl.toHttpUrlOrNull()?.newBuilder()
            ?: throw IOException("Invalid WebDAV URL: $baseUrl")
        segments.forEach { builder.addPathSegment(it) }
        val built = builder.build().toString()
        return if (trailingSlash && !built.endsWith("/")) "$built/" else built
    }

    private fun Request.Builder.applyAuth(config: WebDavConfig): Request.Builder {
        if (config.username.isNotEmpty() || config.password.isNotEmpty()) {
            header("Authorization", Credentials.basic(config.username, config.password, Charsets.UTF_8))
        }
        return this
    }

    private fun formatHttpError(action: String, code: Int, message: String): IOException {
        return IOException("$action failed: HTTP $code ${message.trim()}".trim())
    }

    suspend fun testConnection(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(config.serverUrl)
            val propfindReq = Request.Builder()
                .url("$baseUrl/")
                .applyAuth(config)
                .header("Depth", "0")
                .method("PROPFIND", PROPFIND_BODY.toRequestBody(xmlMediaType))
                .build()
            client.newCall(propfindReq).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 207) {
                    return@runCatching
                }
                if (resp.code == 401 || resp.code == 403) {
                    throw formatHttpError("WebDAV auth", resp.code, resp.message)
                }
                // Some WebDAV servers disallow PROPFIND at root but accept OPTIONS
                val optionsReq = Request.Builder()
                    .url("$baseUrl/")
                    .applyAuth(config)
                    .method("OPTIONS", null)
                    .build()
                client.newCall(optionsReq).execute().use { optResp ->
                    if (!optResp.isSuccessful) {
                        throw formatHttpError("WebDAV connection", optResp.code, optResp.message)
                    }
                }
            }
        }
    }

    suspend fun ensureDirectory(config: WebDavConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(config.serverUrl)
            val segments = buildDirSegments(config.remoteDir)
            if (segments.isEmpty()) return@runCatching
            val current = mutableListOf<String>()
            for (segment in segments) {
                current.add(segment)
                val dirUrl = buildUrl(baseUrl, current, trailingSlash = true)
                val req = Request.Builder()
                    .url(dirUrl)
                    .applyAuth(config)
                    .method("MKCOL", ByteArray(0).toRequestBody(null))
                    .build()
                client.newCall(req).execute().use { resp ->
                    // 201 Created: created now
                    // 200/204/301/405/409: directory already exists on various WebDAV servers
                    when (resp.code) {
                        200, 201, 204, 301, 405, 409 -> Unit
                        401, 403 -> throw formatHttpError("MKCOL", resp.code, resp.message)
                        else -> if (!resp.isSuccessful) {
                            throw formatHttpError("MKCOL", resp.code, resp.message)
                        }
                    }
                }
            }
        }
    }

    suspend fun statBackupFile(config: WebDavConfig): Result<RemoteFileInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(config.serverUrl)
            val segments = buildDirSegments(config.remoteDir) + config.backupFileName
            val fileUrl = buildUrl(baseUrl, segments, trailingSlash = false)
            val req = Request.Builder()
                .url(fileUrl)
                .applyAuth(config)
                .header("Depth", "0")
                .method("PROPFIND", PROPFIND_BODY.toRequestBody(xmlMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.code == 404 -> null
                    resp.isSuccessful || resp.code == 207 -> {
                        val body = resp.body?.string().orEmpty()
                        val length = contentLengthRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        val modified = lastModifiedRegex.find(body)?.groupValues?.getOrNull(1)
                        RemoteFileInfo(contentLength = length, lastModified = modified)
                    }
                    else -> throw formatHttpError("PROPFIND", resp.code, resp.message)
                }
            }
        }
    }

    suspend fun uploadFile(config: WebDavConfig, localFile: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureDirectory(config).getOrThrow()
            val baseUrl = normalizeBaseUrl(config.serverUrl)
            val segments = buildDirSegments(config.remoteDir) + config.backupFileName
            val fileUrl = buildUrl(baseUrl, segments, trailingSlash = false)
            val req = Request.Builder()
                .url(fileUrl)
                .applyAuth(config)
                .put(localFile.asRequestBody(zipMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw formatHttpError("PUT", resp.code, resp.message)
                }
            }
        }
    }

    suspend fun downloadFile(config: WebDavConfig, destFile: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = normalizeBaseUrl(config.serverUrl)
            val segments = buildDirSegments(config.remoteDir) + config.backupFileName
            val fileUrl = buildUrl(baseUrl, segments, trailingSlash = false)
            val req = Request.Builder()
                .url(fileUrl)
                .applyAuth(config)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw formatHttpError("GET", resp.code, resp.message)
                }
                val body = resp.body ?: throw IOException("Empty response body from WebDAV server")
                val tmpFile = File(destFile.parentFile, "${destFile.name}.part")
                try {
                    body.byteStream().use { input ->
                        tmpFile.outputStream().buffered().use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!tmpFile.renameTo(destFile)) {
                        tmpFile.copyTo(destFile, overwrite = true)
                        tmpFile.delete()
                    }
                } catch (e: Exception) {
                    tmpFile.delete()
                    throw e
                }
            }
        }
    }
}
