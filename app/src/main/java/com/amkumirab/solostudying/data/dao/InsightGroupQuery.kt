package com.amkumirab.solostudying.data.dao

import androidx.room.RoomRawQuery
import com.amkumirab.solostudying.domain.insights.MAX_INSIGHT_BATCH_DAYS

internal fun insightGroupsQuery(starts: List<Long>): RoomRawQuery {
    require(starts.size in 2..(MAX_INSIGHT_BATCH_DAYS + 1))
    val days = starts.zipWithNext()
    val placeholders = days.joinToString(", ") { "(?, ?)" }
    return RoomRawQuery(
        """
        WITH days(dayStart, dayEnd) AS (VALUES $placeholders),
        grouped AS (
            SELECT d.dayStart, s.bossName, s.isFreeStudy,
                   SUM(s.durationSeconds) AS studySeconds, COUNT(*) AS sessionCount,
                   SUM(s.xpEarned) AS xp, SUM(s.goldEarned) AS gold,
                   MAX(s.timestamp) AS newestTimestamp
            FROM days AS d
            JOIN study_sessions AS s ON s.timestamp >= d.dayStart AND s.timestamp < d.dayEnd
            GROUP BY d.dayStart, s.bossName, s.isFreeStudy
        )
        SELECT g.dayStart, g.bossName, g.isFreeStudy, g.studySeconds, g.sessionCount, g.xp, g.gold
        FROM grouped AS g
        ORDER BY g.newestTimestamp DESC, (
            SELECT MIN(s.id) FROM study_sessions AS s
            WHERE s.timestamp = g.newestTimestamp
                  AND s.bossName IS g.bossName AND s.isFreeStudy = g.isFreeStudy
        ) ASC
        """.trimIndent(),
    ) { statement ->
        days.forEachIndexed { index, (start, end) ->
            statement.bindLong(index * 2 + 1, start)
            statement.bindLong(index * 2 + 2, end)
        }
    }
}

internal fun studyDayTotalsQuery(starts: List<Long>): RoomRawQuery {
    require(starts.size in 2..367)
    val days = starts.zipWithNext()
    val placeholders = days.joinToString(", ") { "(?, ?)" }
    return RoomRawQuery(
        """
        WITH days(dayStart, dayEnd) AS (VALUES $placeholders)
        SELECT d.dayStart, SUM(s.durationSeconds) AS studySeconds, COUNT(*) AS sessionCount
        FROM days AS d
        JOIN study_sessions AS s ON s.timestamp >= d.dayStart AND s.timestamp < d.dayEnd
        GROUP BY d.dayStart
        ORDER BY d.dayStart
        """.trimIndent(),
    ) { statement ->
        days.forEachIndexed { index, (start, end) ->
            statement.bindLong(index * 2 + 1, start)
            statement.bindLong(index * 2 + 2, end)
        }
    }
}
