/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.data.stats

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.fcitx.fcitx5.android.utils.appContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Serializable
data class TypingStatsSnapshot(
    val totalChars: Long = 0L,
    val totalCommits: Long = 0L,
    val dailyChars: Map<String, Long> = emptyMap(),
    val dailyCommits: Map<String, Long> = emptyMap(),
    val wordFreq: Map<String, Int> = emptyMap()
)

object TypingStatsManager {

    private const val PREFS_NAME = "typing_stats_prefs"
    private const val KEY_ENABLED = "typing_stats_enabled"
    private const val STATS_FILE_NAME = "typing_stats.json"
    private const val MAX_DAILY_DAYS = 90
    private const val MAX_TRACKED_WORDS = 500
    private const val SAVE_DEBOUNCE_MS = 3000L

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val statsFile: File by lazy { File(appContext.filesDir, STATS_FILE_NAME) }
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private var loaded = false
    private var totalChars = 0L
    private var totalCommits = 0L
    private val dailyChars = LinkedHashMap<String, Long>()
    private val dailyCommits = LinkedHashMap<String, Long>()
    private val wordFreq = HashMap<String, Int>()
    private var saveJob: Job? = null

    private val wordTokenRegex = Regex("""[\p{IsHan}]{1,10}|[A-Za-z][A-Za-z0-9'_-]{1,23}""")

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit { putBoolean(KEY_ENABLED, value) }

    private fun todayKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        if (!statsFile.isFile) return
        runCatching {
            val snap = json.decodeFromString<TypingStatsSnapshot>(statsFile.readText())
            totalChars = snap.totalChars
            totalCommits = snap.totalCommits
            dailyChars.clear()
            dailyChars.putAll(snap.dailyChars)
            dailyCommits.clear()
            dailyCommits.putAll(snap.dailyCommits)
            wordFreq.clear()
            wordFreq.putAll(snap.wordFreq)
        }
    }

    fun recordCommit(text: String) {
        if (!enabled) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val charCount = trimmed.codePointCount(0, trimmed.length).toLong()
        if (charCount <= 0L) return

        val day = todayKey()
        synchronized(lock) {
            ensureLoadedLocked()
            totalChars += charCount
            totalCommits += 1L
            dailyChars[day] = (dailyChars[day] ?: 0L) + charCount
            dailyCommits[day] = (dailyCommits[day] ?: 0L) + 1L

            // Record meaningful words/phrases for the word cloud
            if (trimmed.length <= 24) {
                wordTokenRegex.findAll(trimmed).forEach { match ->
                    val token = match.value.lowercase(Locale.ROOT)
                    if (token.isNotEmpty()) {
                        wordFreq[token] = (wordFreq[token] ?: 0) + 1
                    }
                }
            }

            if (wordFreq.size > MAX_TRACKED_WORDS * 2) {
                pruneWordFreqLocked()
            }
            if (dailyChars.size > MAX_DAILY_DAYS + 15) {
                pruneDailyLocked()
            }
        }
        scheduleSave()
    }

    private fun pruneWordFreqLocked() {
        val top = wordFreq.entries
            .sortedByDescending { it.value }
            .take(MAX_TRACKED_WORDS)
        wordFreq.clear()
        top.forEach { (k, v) -> wordFreq[k] = v }
    }

    private fun pruneDailyLocked() {
        val keepKeys = dailyChars.keys.sortedDescending().take(MAX_DAILY_DAYS).toSet()
        dailyChars.keys.retainAll(keepKeys)
        dailyCommits.keys.retainAll(keepKeys)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DEBOUNCE_MS)
            persistNow()
        }
    }

    private fun persistNow() {
        val snapshot = synchronized(lock) {
            ensureLoadedLocked()
            if (wordFreq.size > MAX_TRACKED_WORDS) {
                pruneWordFreqLocked()
            }
            TypingStatsSnapshot(
                totalChars = totalChars,
                totalCommits = totalCommits,
                dailyChars = LinkedHashMap(dailyChars),
                dailyCommits = LinkedHashMap(dailyCommits),
                wordFreq = HashMap(wordFreq)
            )
        }
        runCatching {
            val tmp = File(statsFile.parentFile, "$STATS_FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(TypingStatsSnapshot.serializer(), snapshot))
            if (!tmp.renameTo(statsFile)) {
                tmp.copyTo(statsFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun getSnapshot(): TypingStatsSnapshot = synchronized(lock) {
        ensureLoadedLocked()
        TypingStatsSnapshot(
            totalChars = totalChars,
            totalCommits = totalCommits,
            dailyChars = LinkedHashMap(dailyChars),
            dailyCommits = LinkedHashMap(dailyCommits),
            wordFreq = HashMap(wordFreq)
        )
    }

    fun getTodayChars(snapshot: TypingStatsSnapshot = getSnapshot()): Long {
        return snapshot.dailyChars[todayKey()] ?: 0L
    }

    fun getTodayCommits(snapshot: TypingStatsSnapshot = getSnapshot()): Long {
        return snapshot.dailyCommits[todayKey()] ?: 0L
    }

    fun getLast7DaysChars(snapshot: TypingStatsSnapshot = getSnapshot()): Long {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        var sum = 0L
        repeat(7) {
            val key = fmt.format(cal.time)
            sum += snapshot.dailyChars[key] ?: 0L
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return sum
    }

    fun clearAll() {
        synchronized(lock) {
            loaded = true
            totalChars = 0L
            totalCommits = 0L
            dailyChars.clear()
            dailyCommits.clear()
            wordFreq.clear()
        }
        saveJob?.cancel()
        scope.launch {
            runCatching { statsFile.delete() }
        }
    }
}
