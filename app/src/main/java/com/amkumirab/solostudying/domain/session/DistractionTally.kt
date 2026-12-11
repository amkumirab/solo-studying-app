package com.amkumirab.solostudying.domain.session

data class DistractionTally(val visits: Int = 0, val estimatedMillis: Long = 0L) {
    operator fun plus(other: DistractionTally): DistractionTally =
        DistractionTally(visits + other.visits, estimatedMillis + other.estimatedMillis)
}

data class DistractionReport(val byPackage: Map<String, DistractionTally> = emptyMap()) {
    val total: DistractionTally
        get() = byPackage.values.fold(DistractionTally(), DistractionTally::plus)

    val topApps: List<Map.Entry<String, DistractionTally>>
        get() = byPackage.entries.sortedWith(
            compareByDescending<Map.Entry<String, DistractionTally>> { it.value.visits }
                .thenByDescending { it.value.estimatedMillis }
                .thenBy { it.key },
        ).take(5)
}
