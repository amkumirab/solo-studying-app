package com.amkumirab.solostudying.focus

import com.amkumirab.solostudying.domain.session.DistractionTally

internal data class DistractionForeground(
    val packageName: String?,
    val leftPrevious: Boolean = false,
    val totals: Map<String, DistractionTally> = emptyMap(),
)

/** Reduces one bounded usage-event query to foreground state and optional estimates. */
internal class DistractionTimeline(
    startMillis: Long,
    private val endMillis: Long,
    previous: String?,
    private val selection: Set<String>,
    private val record: Boolean,
) {
    private var foreground = previous?.takeIf { it in selection }
    private val initial = foreground
    private var lastResumed = foreground
    private var leftPrevious = false
    private var cursor = startMillis
    private val totals = mutableMapOf<String, DistractionTally>()

    fun resume(packageName: String, atMillis: Long) {
        if (atMillis < cursor || atMillis >= endMillis) return
        val next = packageName.takeIf { it in selection }
        if (initial != null && next != initial) leftPrevious = true
        if (record && next != null && lastResumed != next) add(next, DistractionTally(visits = 1))
        lastResumed = next
        transition(next, atMillis)
    }

    fun pause(packageName: String, atMillis: Long) {
        if (packageName == foreground) transition(null, atMillis)
    }

    private fun transition(next: String?, atMillis: Long) {
        if (atMillis < cursor || atMillis >= endMillis || next == foreground) return
        creditUntil(atMillis)
        foreground = next
    }

    private fun creditUntil(atMillis: Long) {
        val active = foreground
        if (record && active != null && atMillis > cursor) {
            add(active, DistractionTally(estimatedMillis = atMillis - cursor))
        }
        cursor = atMillis
    }

    private fun add(packageName: String, sample: DistractionTally) {
        totals[packageName] = (totals[packageName] ?: DistractionTally()) + sample
    }

    fun finish(): DistractionForeground {
        creditUntil(endMillis)
        return DistractionForeground(foreground, leftPrevious, totals.toMap())
    }
}
