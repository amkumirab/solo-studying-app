package com.amkumirab.solostudying.focus

internal enum class DistractionDelay(val millis: Long, val label: String) {
    Immediate(0L, "As soon as detected"),
    FiveSeconds(5_000L, "5 seconds"),
    TenSeconds(10_000L, "10 seconds"),
    ThirtySeconds(30_000L, "30 seconds"),
}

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

    fun alertDue(elapsedMillis: Long, delay: DistractionDelay = DistractionDelay.FiveSeconds): String? =
        selectedAppInFront?.takeIf {
            !warnedDuringVisit && elapsedMillis >= nextAlertAtMillis &&
                elapsedMillis - observedAtMillis >= delay.millis
        }

    fun markAlerted(elapsedMillis: Long) {
        warnedDuringVisit = true
        nextAlertAtMillis = elapsedMillis + COOLDOWN_MILLIS
    }

    private companion object {
        const val COOLDOWN_MILLIS = 60_000L
    }
}

internal fun isDistractionMonitorWindow(
    snapshot: FocusSessionSnapshot?,
    nowMillis: Long,
    duringBreak: Boolean = false,
): Boolean = !duringBreak && snapshot != null && snapshot.isActive && !snapshot.isPaused &&
    snapshot.lastTickTimeMillis > 0L && reconcileFocusSession(snapshot, nowMillis).timeLeftSeconds > 0L
