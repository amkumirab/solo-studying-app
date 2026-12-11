package com.amkumirab.solostudying.focus

import android.content.Context
import androidx.core.content.edit
import com.amkumirab.solostudying.domain.session.DistractionReport
import com.amkumirab.solostudying.domain.session.DistractionTally
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Private daily totals, separate from the study database and its backups. */
internal class DistractionHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "solo_studying_distraction_history", Context.MODE_PRIVATE,
    )

    fun revision(): Long = preferences.getLong("clear_revision", 0L)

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
            if (active.isNotEmpty()) putString(dayKey, encode(merge(load(dayKey), active)))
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

    fun hasData(today: LocalDate): Boolean {
        prune(today)
        return preferences.all.keys.any { it.startsWith(DAY_PREFIX) } || load("active_totals").isNotEmpty()
    }

    fun clear() {
        val next = revision() + 1
        preferences.edit {
            clear()
            putLong("clear_revision", next)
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

    private fun load(key: String): Map<String, DistractionTally> {
        val text = preferences.getString(key, null) ?: return emptyMap()
        val json = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return emptyMap()
        }
        return buildMap {
            json.keys().forEach { packageName ->
                val value = json.optJSONArray(packageName) ?: return@forEach
                put(packageName, DistractionTally(value.optInt(0).coerceAtLeast(0), value.optLong(1).coerceAtLeast(0)))
            }
        }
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
    }
}
