package com.amkumirab.solostudying.focus

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.amkumirab.solostudying.domain.insights.DistractionTrend
import com.amkumirab.solostudying.domain.insights.MonthlyStudyPeriod
import com.amkumirab.solostudying.domain.insights.WeeklyStudyPeriod
import com.amkumirab.solostudying.domain.insights.monthlyDistractionReport
import com.amkumirab.solostudying.domain.insights.weeklyDistractionReport
import com.amkumirab.solostudying.domain.session.DistractionReport
import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Private daily totals, separate from the study database and its backups. */
internal class DistractionHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "solo_studying_distraction_history", Context.MODE_PRIVATE,
    )

    fun revision(): Long = preferences.getLong(CLEAR_REVISION, 0L)

    fun record(sessionId: String, revision: Long, sample: Map<String, DistractionTally>) {
        if (revision != revision()) return
        val sameSession = preferences.getString("active_session", null) == sessionId
        if (sameSession && sample.isEmpty()) return
        val active = if (sameSession) load("active_totals") else emptyMap()
        preferences.edit {
            putString("active_session", sessionId)
            putString("active_totals", encode(merge(active, sample)))
        }
    }

    fun finish(sessionId: String, day: LocalDate): DistractionReport? {
        if (preferences.getString("active_session", null) != sessionId) return null
        val active = load("active_totals")
        val expired = expiredKeys(day)
        val dayKey = DAY_PREFIX + day.toEpochDay()
        preferences.edit {
            remove("active_session")
            remove("active_totals")
            expired.forEach { remove(it) }
            // An empty saved day still means that at least one observation was recorded.
            putString(dayKey, encode(merge(load(dayKey), active)))
        }
        return DistractionReport(active)
    }

    fun discardActive() = preferences.edit {
        remove("active_session")
        remove("active_totals")
    }

    fun report(today: LocalDate, days: Int): DistractionReport {
        require(days in 1..RETENTION_DAYS)
        prune(today)
        val lastDay = today.toEpochDay()
        val totals = (lastDay - days + 1..lastDay).fold(emptyMap<String, DistractionTally>()) { sum, day ->
            merge(sum, load(DAY_PREFIX + day))
        }
        return DistractionReport(totals)
    }

    fun weeklyReport(period: WeeklyStudyPeriod, today: LocalDate): DistractionTrend =
        weeklyDistractionReport(period, savedDayReader(today))

    fun monthlyReport(period: MonthlyStudyPeriod, today: LocalDate): DistractionTrend =
        monthlyDistractionReport(period, savedDayReader(today))

    private fun savedDayReader(today: LocalDate): (LocalDate) -> DistractionTally? {
        val savedDays = preferences.all
        val firstRetainedDay = today.minusDays(RETENTION_DAYS - 1L)
        return { date ->
            if (date < firstRetainedDay || date > today) null
            else (savedDays[DAY_PREFIX + date.toEpochDay()] as? String)?.let(::decode)?.let {
                DistractionReport(it).total
            }
        }
    }

    fun observeSavedDays() = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == CLEAR_REVISION || key.startsWith(DAY_PREFIX)) trySend(Unit)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.conflate()

    fun hasData(today: LocalDate): Boolean {
        prune(today)
        return preferences.all.keys.any { it.startsWith(DAY_PREFIX) } || load("active_totals").isNotEmpty()
    }

    fun clear() {
        val next = revision() + 1
        preferences.edit {
            clear()
            putLong(CLEAR_REVISION, next)
        }
    }

    private fun expiredKeys(today: LocalDate): List<String> {
        val firstDay = today.toEpochDay() - RETENTION_DAYS + 1
        return preferences.all.keys.filter {
            it.startsWith(DAY_PREFIX) && (it.removePrefix(DAY_PREFIX).toLongOrNull() ?: firstDay) < firstDay
        }
    }

    private fun prune(today: LocalDate) {
        val expired = expiredKeys(today)
        if (expired.isNotEmpty()) preferences.edit { expired.forEach { remove(it) } }
    }

    private fun load(key: String): Map<String, DistractionTally> =
        preferences.getString(key, null)?.let(::decode).orEmpty()

    private fun decode(text: String): Map<String, DistractionTally>? {
        val json = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return null
        }
        return buildMap {
            json.keys().forEach { packageName ->
                val value = json.optJSONArray(packageName) ?: return@forEach
                put(packageName, DistractionTally(value.optInt(0).coerceAtLeast(0), value.optLong(1).coerceAtLeast(0)))
            }
        }.takeUnless { json.length() > 0 && it.isEmpty() }
    }

    private fun encode(totals: Map<String, DistractionTally>): String =
        JSONObject().apply {
            totals.forEach { (name, value) ->
                put(name, JSONArray().put(value.visits).put(value.estimatedMillis))
            }
        }.toString()

    private fun merge(
        existing: Map<String, DistractionTally>,
        added: Map<String, DistractionTally>,
    ): Map<String, DistractionTally> = existing.toMutableMap().apply {
        added.forEach { (name, value) -> this[name] = (this[name] ?: DistractionTally()) + value }
    }

    companion object {
        const val RETENTION_DAYS = 90
        private const val DAY_PREFIX = "day_"
        private const val CLEAR_REVISION = "clear_revision"
    }
}
