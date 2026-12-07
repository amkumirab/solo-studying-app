package com.amkumirab.solostudying.focus

internal class DistractionAlertPolicy {
    private var selectedAppInFront: String? = null
    private var observedAtMillis = 0L
    private var warnedDuringVisit = false
    private var nextAlertAtMillis = 0L

    fun observe(selectedPackage: String?, elapsedMillis: Long) {
        if (selectedPackage == selectedAppInFront) return
        selectedAppInFront = selectedPackage
        observedAtMillis = elapsedMillis
        warnedDuringVisit = false
    }

    fun alertDue(elapsedMillis: Long): String? =
        selectedAppInFront?.takeIf {
            !warnedDuringVisit && elapsedMillis >= nextAlertAtMillis &&
                elapsedMillis - observedAtMillis >= VISIT_MILLIS
        }

    fun markAlerted(elapsedMillis: Long) {
        warnedDuringVisit = true
        nextAlertAtMillis = elapsedMillis + COOLDOWN_MILLIS
    }

    private companion object {
        const val VISIT_MILLIS = 5_000L
        const val COOLDOWN_MILLIS = 60_000L
    }
}

internal fun isDistractionMonitorWindow(
    snapshot: FocusSessionSnapshot?,
    nowMillis: Long,
    duringBreak: Boolean = false,
): Boolean = !duringBreak && snapshot != null && snapshot.isActive && !snapshot.isPaused &&
    snapshot.lastTickTimeMillis > 0L && reconcileFocusSession(snapshot, nowMillis).timeLeftSeconds > 0L
