/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2025 Fcitx5 for Android Contributors
 */

package org.fcitx.fcitx5.android.input.candidates.horizontal

import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import android.content.res.Configuration
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayoutManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.CapabilityFlags
import org.fcitx.fcitx5.android.core.CandidateWord
import org.fcitx.fcitx5.android.core.FcitxEvent
import org.fcitx.fcitx5.android.daemon.launchOnReady
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.core.FcitxEvent.PagedCandidateEvent
import org.fcitx.fcitx5.android.input.bar.ExpandButtonStateMachine.BooleanKey.ExpandedCandidatesEmpty
import org.fcitx.fcitx5.android.input.bar.ExpandButtonStateMachine.TransitionEvent.ExpandedCandidatesUpdated
import org.fcitx.fcitx5.android.input.bar.KawaiiBarComponent
import org.fcitx.fcitx5.android.input.broadcast.InputBroadcastReceiver
import org.fcitx.fcitx5.android.input.candidates.CandidateViewHolder
import org.fcitx.fcitx5.android.input.candidates.expanded.decoration.FlexboxVerticalDecoration
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.AlwaysFillWidth
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.AutoFillWidth
import org.fcitx.fcitx5.android.input.candidates.horizontal.HorizontalCandidateMode.NeverFillWidth
import org.fcitx.fcitx5.android.input.dependency.UniqueViewComponent
import org.fcitx.fcitx5.android.input.dependency.context
import org.fcitx.fcitx5.android.input.dependency.fcitx
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.input.dependency.inputMethodService
import org.fcitx.fcitx5.android.input.dependency.inputView
import org.fcitx.fcitx5.android.input.dependency.theme
import org.fcitx.fcitx5.android.input.picker.EmojiSymbolSearchDict
import org.mechdancer.dependency.manager.must
import splitties.dimensions.dp
import kotlin.math.max

class HorizontalCandidateComponent :
    UniqueViewComponent<HorizontalCandidateComponent, RecyclerView>(), InputBroadcastReceiver {

    private val context by manager.context()
    private val fcitx by manager.fcitx()
    private val theme by manager.theme()
    private val service by manager.inputMethodService()
    private val inputView by manager.inputView()
    private val bar: KawaiiBarComponent by manager.must()

    private val fillStyle by AppPrefs.getInstance().keyboard.horizontalCandidateStyle
    private val maxSpanCountPref by lazy {
        AppPrefs.getInstance().keyboard.run {
            if (context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
                expandedCandidateGridSpanCount
            else
                expandedCandidateGridSpanCountLandscape
        }
    }

    private var layoutMinWidth = 0
    private var layoutFlexGrow = 1f

    /**
     * (for [HorizontalCandidateMode.AutoFillWidth] only)
     * Second layout pass is needed when:
     * [^1] total candidates count < maxSpanCount && [^2] RecyclerView cannot display all of them
     * In that case, displayed candidates should be stretched evenly (by setting flexGrow to 1.0f).
     */
    private var secondLayoutPassNeeded = false
    private var secondLayoutPassDone = false
    private var highlightMovedInCurrentComposition = false
    private var lastPagedCandidatesSnapshot: List<CandidateWord> = emptyList()
    private var lastPagedCursor = -1
    private var lastPagedHasPrev = false
    private var lastPagedData: PagedCandidateEvent.Data? = null
    private var pagedCandidateFlowActive = false
    private var lastPagedEventUptimeMs = 0L
    private var lastRenderedCandidatesSnapshot: List<CandidateWord> = emptyList()
    private var lastRenderedActiveIndex = Int.MIN_VALUE
    private var pendingLegacyCandidateUpdate: Runnable? = null
    private var lastPreeditRaw: String = ""
    // Maps merged candidate index -> injected symbol/emoji text (e.g. "beta" -> "β")
    private val injectedSymbolByIndex = HashMap<Int, String>()
    private val fcitxIndexByMergedIndex = HashMap<Int, Int>()
    private var realFcitxTotal: Int = -1

    override fun onInputPanelUpdate(data: FcitxEvent.InputPanelEvent.Data) {
        lastPreeditRaw = data.preedit.strings.joinToString("")
    }

    override fun onStartInput(info: EditorInfo, capFlags: CapabilityFlags) {
        lastPreeditRaw = ""
        injectedSymbolByIndex.clear()
        fcitxIndexByMergedIndex.clear()
        realFcitxTotal = -1
        // New input session should not inherit paged-candidate flow state from previous one.
        pagedCandidateFlowActive = false
        lastPagedEventUptimeMs = 0L
        lastPagedData = null
    }

    // Since expanded candidate window is created once the expand button was clicked,
    // we need to replay the last offset
    private val _expandedCandidateOffset = MutableSharedFlow<Int>(
        replay = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    val expandedCandidateOffset = _expandedCandidateOffset.asSharedFlow()

    private fun countRealCandidatesBefore(mergedEndExclusive: Int): Int {
        if (injectedSymbolByIndex.isEmpty()) return mergedEndExclusive.coerceAtLeast(0)
        var realCount = 0
        for (i in 0 until mergedEndExclusive) {
            if (!injectedSymbolByIndex.containsKey(i)) {
                realCount++
            }
        }
        return realCount
    }

    private fun refreshExpanded(childCount: Int) {
        val mergedVisibleEnd = (adapter.indexOffset + childCount).coerceAtLeast(0)
        val expandedOffset = countRealCandidatesBefore(mergedVisibleEnd)
        _expandedCandidateOffset.tryEmit(expandedOffset)
        val effectiveTotal = realFcitxTotal
        bar.expandButtonStateMachine.push(
            ExpandedCandidatesUpdated,
            ExpandedCandidatesEmpty to (effectiveTotal >= 0 && effectiveTotal <= expandedOffset)
        )
    }

    private fun firstRowVisibleSlotCount(totalCandidates: Int): Int {
        val rv = view
        val lm = layoutManager
        val childCnt = lm.childCount
        if (childCnt <= 0) return 0
        val rightBound = rv.width - rv.paddingRight
        var firstRowTop = Int.MIN_VALUE
        var visible = 0
        for (i in 0 until childCnt) {
            val child = lm.getChildAt(i) ?: continue
            if (firstRowTop == Int.MIN_VALUE) {
                firstRowTop = child.top
            }
            if (child.top != firstRowTop) break
            if (child.right <= rightBound) {
                visible++
            } else {
                break
            }
        }
        return visible.coerceIn(0, totalCandidates)
    }

    private fun ensureActiveCandidateVisible(
        originalCandidates: Array<CandidateWord>,
        total: Int,
        activeIndex: Int,
    ) {
        if (activeIndex !in originalCandidates.indices) {
            return
        }
        val visibleCount = firstRowVisibleSlotCount(adapter.candidates.size)
        if (visibleCount <= 0 || visibleCount >= adapter.candidates.size) {
            return
        }
        val relativeActiveIndex = activeIndex - adapter.indexOffset
        if (relativeActiveIndex in 0 until visibleCount) {
            return
        }
        val shift = relativeActiveIndex - visibleCount + 1
        if (shift <= 0) {
            return
        }
        val oldOffset = adapter.indexOffset
        val newOffset = (oldOffset + shift).coerceAtMost(originalCandidates.lastIndex)
        if (newOffset == oldOffset) {
            return
        }
        val windowedCandidates = originalCandidates.copyOfRange(newOffset, originalCandidates.size)
        val windowedActiveIndex = activeIndex - newOffset
        adapter.updateCandidates(windowedCandidates, total, windowedActiveIndex, newOffset)
        view.post {
            ensureActiveCandidateVisible(originalCandidates, total, activeIndex)
        }
    }

    val adapter: HorizontalCandidateViewAdapter by lazy {
        object : HorizontalCandidateViewAdapter(theme) {
            override fun onBindViewHolder(holder: CandidateViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                holder.itemView.updateLayoutParams<FlexboxLayoutManager.LayoutParams> {
                    minWidth = layoutMinWidth
                    flexGrow = layoutFlexGrow
                }
                holder.itemView.setOnClickListener {
                    val idx = holder.idx
                    val injected = injectedSymbolByIndex[idx]
                    if (injected != null) {
                        fcitx.launchOnReady {
                            it.reset()
                            service.lifecycleScope.launch {
                                service.commitText(injected)
                            }
                        }
                        return@setOnClickListener
                    }
                    val realIdx = fcitxIndexByMergedIndex[idx] ?: idx
                    val total = realFcitxTotal
                    if (realIdx < 0 || (total >= 0 && realIdx >= total)) {
                        return@setOnClickListener
                    }
                    fcitx.launchOnReady { it.select(realIdx) }
                }
                holder.itemView.setOnLongClickListener {
                    val idx = holder.idx
                    if (injectedSymbolByIndex.containsKey(idx)) {
                        return@setOnLongClickListener false
                    }
                    val realIdx = fcitxIndexByMergedIndex[idx] ?: idx
                    inputView.showCandidateActionMenu(realIdx, holder.candidate.text, holder.ui.root)
                    true
                }
            }

            override fun onViewRecycled(holder: CandidateViewHolder) {
                holder.itemView.setOnClickListener(null)
                holder.itemView.setOnLongClickListener(null)
                super.onViewRecycled(holder)
            }
        }
    }

    val layoutManager: FlexboxLayoutManager by lazy {
        object : FlexboxLayoutManager(context) {
            override fun canScrollVertically() = false
            override fun canScrollHorizontally() = false
            override fun onLayoutCompleted(state: RecyclerView.State) {
                super.onLayoutCompleted(state)
                val cnt = this.childCount
                if (secondLayoutPassNeeded) {
                    if (cnt < adapter.candidates.size) {
                        // [^2] RecyclerView can't display all candidates
                        // update LayoutParams in onLayoutCompleted would trigger another
                        // onLayoutCompleted, skip the second one to avoid infinite loop
                        if (secondLayoutPassDone) return
                        secondLayoutPassDone = true
                        for (i in 0 until cnt) {
                            getChildAt(i)!!.updateLayoutParams<LayoutParams> {
                                flexGrow = 1f
                            }
                        }
                    } else {
                        secondLayoutPassNeeded = false
                    }
                }
                refreshExpanded(cnt)
            }
            // no need to override `generate{,Default}LayoutParams`, because HorizontalCandidateViewAdapter
            // guarantees ViewHolder's layoutParams to be `FlexboxLayoutManager.LayoutParams`
        }
    }

    private val dividerDrawable by lazy {
        ShapeDrawable(RectShape()).apply {
            val intrinsicSize = max(1, context.dp(1))
            intrinsicWidth = intrinsicSize
            intrinsicHeight = intrinsicSize
            paint.color = theme.dividerColor
        }
    }

    override val view by lazy {
        object : RecyclerView(context) {
            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                if (fillStyle == AutoFillWidth) {
                    val maxSpanCount = maxSpanCountPref.getValue()
                    layoutMinWidth = w / maxSpanCount - dividerDrawable.intrinsicWidth
                }
            }
        }.apply {
            id = R.id.candidate_view
            itemAnimator = null
            adapter = this@HorizontalCandidateComponent.adapter
            layoutManager = this@HorizontalCandidateComponent.layoutManager
            addItemDecoration(FlexboxVerticalDecoration(dividerDrawable))
        }
    }

    override fun onCandidateUpdate(data: FcitxEvent.CandidateListEvent.Data) {
        if (pagedCandidateFlowActive && data.total == -1) {
            val now = SystemClock.uptimeMillis()
            // Keep preferring paged events only when they are still arriving.
            // If paged stream is stale (e.g. engine/plugin restarted), fallback to legacy list updates.
            if (now - lastPagedEventUptimeMs <= 500L) {
                pendingLegacyCandidateUpdate?.let(view::removeCallbacks)
                pendingLegacyCandidateUpdate = null
                return
            }
            pagedCandidateFlowActive = false
            lastPagedData = null
            pendingLegacyCandidateUpdate?.let(view::removeCallbacks)
        }
        lastPagedData = null
        lastRenderedCandidatesSnapshot = emptyList()
        lastRenderedActiveIndex = Int.MIN_VALUE
        val candidates = data.candidates
        val total = data.total
        pendingLegacyCandidateUpdate?.let(view::removeCallbacks)
        pendingLegacyCandidateUpdate = Runnable {
            pendingLegacyCandidateUpdate = null
            // CandidateListEvent doesn't provide cursor info.
            updateCandidates(candidates, total, -1)
        }.also(view::post)
    }

    override fun onPagedCandidateUpdate(data: PagedCandidateEvent.Data) {
        pagedCandidateFlowActive = true
        lastPagedEventUptimeMs = SystemClock.uptimeMillis()
        pendingLegacyCandidateUpdate?.let(view::removeCallbacks)
        pendingLegacyCandidateUpdate = null
        if (data == lastPagedData) {
            return
        }
        lastPagedData = data
        val candidates = data.candidates
        val cursorIndex = data.cursorIndex
        val normalizedCursor = when {
            cursorIndex in candidates.indices -> cursorIndex
            // Some engines may expose a global cursor index in paged mode.
            cursorIndex >= 0 && candidates.isNotEmpty() -> cursorIndex % candidates.size
            else -> -1
        }

        val isNewFirstPageSnapshot =
            !data.hasPrev && candidates.asList() != lastPagedCandidatesSnapshot
        if (isNewFirstPageSnapshot) {
            // New composing snapshot on the first page; keep it unhighlighted until moved.
            highlightMovedInCurrentComposition = false
            // Reset movement baseline for the new snapshot to avoid false positive move detection.
            lastPagedCursor = normalizedCursor
            lastPagedHasPrev = data.hasPrev
        }

        if (!highlightMovedInCurrentComposition && !isNewFirstPageSnapshot) {
            val cursorChanged = lastPagedCursor >= 0 && normalizedCursor >= 0 && normalizedCursor != lastPagedCursor
            val pageChanged = data.hasPrev != lastPagedHasPrev
            if (cursorChanged || pageChanged) {
                highlightMovedInCurrentComposition = true
            }
        }

        val effectiveActiveIndex = if (!highlightMovedInCurrentComposition && normalizedCursor == 0) {
            -1
        } else {
            normalizedCursor
        }

        val renderedCandidates = candidates.asList()
        if (
            renderedCandidates == lastRenderedCandidatesSnapshot &&
            effectiveActiveIndex == lastRenderedActiveIndex
        ) {
            return
        }

        lastPagedCandidatesSnapshot = candidates.asList()
        lastPagedCursor = normalizedCursor
        lastPagedHasPrev = data.hasPrev
        lastRenderedCandidatesSnapshot = renderedCandidates
        lastRenderedActiveIndex = effectiveActiveIndex

        updateCandidates(candidates, -1, effectiveActiveIndex)
    }

    private fun containsCjk(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF') return true
        }
        return false
    }

    private fun mergeInlineSymbolCandidates(
        candidates: Array<CandidateWord>,
        activeIndex: Int
    ): Pair<Array<CandidateWord>, Int> {
        injectedSymbolByIndex.clear()
        fcitxIndexByMergedIndex.clear()
        if (candidates.isEmpty()) {
            return candidates to activeIndex
        }
        val hasCjk = candidates.take(6).any { containsCjk(it.text) }
        val matched = EmojiSymbolSearchDict.matchInlineCandidates(
            rawPreedit = lastPreeditRaw,
            limit = 2,
            hasCjkCandidates = hasCjk
        )
        if (matched.isEmpty()) {
            candidates.indices.forEach { fcitxIndexByMergedIndex[it] = it }
            return candidates to activeIndex
        }
        val existingTexts = candidates.mapTo(HashSet()) { it.text }
        val toInject = matched.filter { it !in existingTexts }
        if (toInject.isEmpty()) {
            candidates.indices.forEach { fcitxIndexByMergedIndex[it] = it }
            return candidates to activeIndex
        }
        // When real CJK candidates exist, never steal the top slots (1..4); place symbols
        // after the top 4 real words (and expandedOffset excludes injected symbols so zero
        // real candidates are ever skipped). For non-CJK symbol keywords (e.g. "beta"),
        // place right after slot 1 so "β" is immediately visible.
        val insertAt = if (hasCjk) minOf(4, candidates.size) else minOf(1, candidates.size)
        val merged = ArrayList<CandidateWord>(candidates.size + toInject.size)
        var newActiveIndex = activeIndex
        for (i in 0 until insertAt) {
            fcitxIndexByMergedIndex[merged.size] = i
            merged.add(candidates[i])
        }
        toInject.forEach { sym ->
            injectedSymbolByIndex[merged.size] = sym
            merged.add(CandidateWord("", sym, "", false))
        }
        for (i in insertAt until candidates.size) {
            if (activeIndex == i) {
                newActiveIndex = merged.size
            }
            fcitxIndexByMergedIndex[merged.size] = i
            merged.add(candidates[i])
        }
        return merged.toTypedArray() to newActiveIndex
    }

    private fun updateCandidates(
        rawCandidates: Array<CandidateWord>,
        total: Int,
        rawActiveIndex: Int,
    ) {
        realFcitxTotal = total
        val (candidates, activeIndex) = mergeInlineSymbolCandidates(rawCandidates, rawActiveIndex)
        val adjustedTotal = if (total >= 0) total + injectedSymbolByIndex.size else -1
        val maxSpanCount = maxSpanCountPref.getValue()
        when (fillStyle) {
            NeverFillWidth -> {
                layoutMinWidth = 0
                layoutFlexGrow = 0f
                secondLayoutPassNeeded = false
            }
            AutoFillWidth -> {
                layoutMinWidth = view.width / maxSpanCount - dividerDrawable.intrinsicWidth
                layoutFlexGrow = if (candidates.size < maxSpanCount) 0f else 1f
                // [^1] total candidates count < maxSpanCount
                secondLayoutPassNeeded = candidates.size < maxSpanCount
                secondLayoutPassDone = false
            }
            AlwaysFillWidth -> {
                layoutMinWidth = 0
                layoutFlexGrow = 1f
                secondLayoutPassNeeded = false
            }
        }
        adapter.updateCandidates(candidates, adjustedTotal, activeIndex, 0)
        view.post {
            ensureActiveCandidateVisible(candidates, adjustedTotal, activeIndex)
        }
        // not sure why empty candidates won't trigger `FlexboxLayoutManager#onLayoutCompleted()`
        if (candidates.isEmpty()) {
            refreshExpanded(0)
        }
    }
}
