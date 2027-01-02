package com.amkumirab.solostudying.data

import androidx.sqlite.db.SupportSQLiteDatabase
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import org.json.JSONObject

internal fun SupportSQLiteDatabase.createReleasedTables(version: Int, except: Set<String> = emptySet()) {
    val type = SoloStudyingDatabase::class.java
    val path = "/${type.name}/$version.json"
    val schema = checkNotNull(type.getResourceAsStream(path)) { "Missing released schema: $path" }
        .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
    val tables = schema.getJSONArray("entities")
    for (i in 0 until tables.length()) {
        val table = tables.getJSONObject(i)
        val name = table.getString("tableName")
        if (name in except) continue
        fun execute(sql: String) = execSQL(sql.replace("\${TABLE_NAME}", name))
        execute(table.getString("createSql"))
        val indices = table.optJSONArray("indices") ?: continue
        for (j in 0 until indices.length()) {
            execute(indices.getJSONObject(j).getString("createSql"))
        }
    }
    if (except.isEmpty()) {
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) execSQL(setup.getString(i))
    }
}
