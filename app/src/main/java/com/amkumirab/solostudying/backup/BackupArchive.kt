package com.amkumirab.solostudying.backup

import android.database.Cursor
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteProgram
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.CodingErrorAction
import java.time.LocalDate

internal class InvalidBackup(message: String) : IllegalArgumentException(message)

internal fun invalidBackup(message: String): Nothing = throw InvalidBackup(message)

internal fun checkBackup(valid: Boolean, message: String) {
    if (!valid) invalidBackup(message)
}

internal data class BackupSummary(val createdAtMillis: Long, val sessionCount: Int, val goalCount: Int)

internal data class RestoredArchive(val summary: BackupSummary, val settings: PortableSettings)

internal const val MAX_BACKUP_BYTES = 16 * 1024 * 1024
private const val MAX_BACKUP_ROWS = 160_000
private const val BACKUP_FORMAT = "solo-studying"
private const val BACKUP_VERSION = 2L
private val freezeDates = setOf("streakFreezePurchasedOn", "lastProtectedDate")
private const val LAST_SUPPORTED_TIMESTAMP = 4_102_444_800_000L

// Parent tables precede their dependents. Only these tables are portable.
private val archiveTables = listOf(
    "user_profile", "dungeons", "bosses", "skills", "boss_steps", "boss_skills",
    "study_sessions", "rewards", "reward_balances", "recurring_quests", "daily_quests",
)
private val sequencedTables = setOf(
    "dungeons", "bosses", "skills", "boss_steps", "study_sessions", "rewards", "recurring_quests", "daily_quests",
)
private val flags = setOf(
    "isCompleted", "isRealBoss", "wasCompleted", "isFreeStudy", "isCustom", "isSkipped",
    "hasCompletedOnboarding", "hasCompletedTutorial", "isRedDungeonBoostActive", "isUnlocked", "isActive",
)

internal class BackupArchive(private val preferences: BackupPreferences) {
    fun export(db: SupportSQLiteDatabase, stream: OutputStream, createdAt: Long) {
        JsonWriter(OutputStreamWriter(LimitedBackupOutput(stream), Charsets.UTF_8)).use { writer ->
            writer.beginObject()
            writer.name("format").value(BACKUP_FORMAT)
            writer.name("version").value(BACKUP_VERSION)
            writer.name("createdAtMillis").value(createdAt)
            writer.name("settings")
            preferences.write(writer, preferences.snapshot())
            writer.name("tables").beginObject()
            var totalRows = 0
            for (table in archiveTables) {
                val columns = db.backupColumns(table)
                val order = columns.filter { it.primaryKey > 0 }.sortedBy { it.primaryKey }.joinToString(", ") { it.sqlName }
                writer.name(table).beginArray()
                db.query("SELECT ${columns.joinToString(", ") { it.sqlName }} FROM `$table` ORDER BY $order").use { cursor ->
                    while (cursor.moveToNext()) {
                        checkBackup(++totalRows <= MAX_BACKUP_ROWS, "Too many records for this backup format")
                        writer.beginArray()
                        columns.forEachIndexed { index, column ->
                            when {
                                cursor.isNull(index) -> writer.nullValue()
                                column.type == "INTEGER" -> writer.value(cursor.getLong(index))
                                column.type == "REAL" -> writer.value(cursor.getDouble(index))
                                else -> writer.value(cursor.getString(index))
                            }
                        }
                        writer.endArray()
                    }
                }
                writer.endArray()
            }
            writer.endObject()
            writer.name("sequences").beginObject()
            db.query("SELECT name, seq FROM sqlite_sequence ORDER BY name").use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(0) in sequencedTables) writer.name(cursor.getString(0)).value(cursor.getLong(1))
                }
            }
            writer.endObject()
            writer.endObject()
        }
    }

    // Called only inside the scratch or live Room transaction.
    fun replaceIn(db: SupportSQLiteDatabase, stream: InputStream): RestoredArchive {
        val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return JsonReader(InputStreamReader(stream, decoder)).use { reader ->
            reader.beginObject()
            reader.expectName("format")
            checkBackup(reader.readText(32) == BACKUP_FORMAT, "This is not a Solo Studying backup")
            reader.expectName("version")
            val version = reader.readInteger(0L..Long.MAX_VALUE)
            checkBackup(version in 1L..BACKUP_VERSION, "Unsupported backup version")
            reader.expectName("createdAtMillis")
            val createdAt = reader.readInteger(0L..LAST_SUPPORTED_TIMESTAMP)
            reader.expectName("settings")
            val settings = preferences.read(reader)
            reader.expectName("tables")
            reader.beginObject()
            archiveTables.asReversed().forEach { db.execSQL("DELETE FROM `$it`") }
            var totalRows = 0
            val counts = mutableMapOf<String, Int>()
            for (table in archiveTables) {
                reader.expectName(table)
                val columns = db.backupColumns(table).filterNot {
                    version == 1L && table == "user_profile" && it.name in freezeDates
                }
                val names = columns.joinToString(", ") { it.sqlName }
                val binders = columns.joinToString(", ") { "?" }
                reader.beginArray()
                var rows = 0
                db.compileStatement("INSERT INTO `$table` ($names) VALUES ($binders)").use { insert ->
                    while (reader.hasNext()) {
                        checkBackup(++totalRows <= MAX_BACKUP_ROWS, "Too many records in backup")
                        reader.beginArray()
                        columns.forEachIndexed { index, column -> column.bind(reader, insert, index + 1, table) }
                        reader.endArray()
                        insert.executeInsert()
                        rows++
                    }
                }
                reader.endArray()
                counts[table] = rows
            }
            reader.endObject()
            reader.expectName("sequences")
            reader.beginObject()
            val seen = hashSetOf<String>()
            while (reader.hasNext()) {
                val name = reader.nextName()
                checkBackup(name in sequencedTables && seen.add(name), "Invalid sequence")
                val next = reader.readInteger(0L until Int.MAX_VALUE.toLong())
                db.execSQL("UPDATE sqlite_sequence SET seq = MAX(seq, ?) WHERE name = ?", arrayOf<Any>(next, name))
                db.execSQL(
                    "INSERT INTO sqlite_sequence (name, seq) SELECT ?, ? WHERE NOT EXISTS " +
                        "(SELECT 1 FROM sqlite_sequence WHERE name = ?)",
                    arrayOf<Any>(name, next, name),
                )
            }
            reader.endObject()
            reader.endObject()
            checkBackup(reader.peek() == JsonToken.END_DOCUMENT, "Unexpected data after backup")
            db.query("PRAGMA foreign_key_check").use { checkBackup(!it.moveToFirst(), "Broken data link") }
            RestoredArchive(BackupSummary(createdAt, counts.getValue("study_sessions"), counts.getValue("bosses")), settings)
        }
    }
}

private data class BackupColumn(val name: String, val type: String, val required: Boolean, val primaryKey: Int) {
    val sqlName get() = "`$name`"

    fun bind(reader: JsonReader, statement: SupportSQLiteProgram, index: Int, table: String) {
        if (reader.peek() == JsonToken.NULL) {
            checkBackup(!required && primaryKey == 0, "Missing required value")
            reader.nextNull()
            statement.bindNull(index)
            return
        }
        when (type) {
            "TEXT" -> {
                val value = reader.readText(1_000_000)
                if (table == "user_profile" && name in freezeDates) {
                    checkBackup(value.length == 10 && runCatching { LocalDate.parse(value) }.isSuccess,
                        "Invalid streak protection date")
                }
                statement.bindString(index, value)
            }
            "REAL" -> statement.bindDouble(index, reader.readReal().also {
                checkBackup(it in -Float.MAX_VALUE.toDouble()..Float.MAX_VALUE.toDouble(), "Invalid decimal")
            })
            "INTEGER" -> statement.bindLong(index, reader.readInteger(when {
                table == "user_profile" && name == "id" -> 1L..1L
                name in flags -> 0L..1L
                name in setOf("id", "dungeonId", "bossId", "skillId", "secondGateOfId", "recurringQuestId") ->
                    1L until Int.MAX_VALUE.toLong()
                name == "level" -> 1L..1_000_000L
                name == "timestamp" || name.endsWith("At") || name.endsWith("AtMillis") ->
                    0L..LAST_SUPPORTED_TIMESTAMP
                name.endsWith("Seconds") -> 0L..LAST_SUPPORTED_TIMESTAMP
                else -> Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()
            }))
            else -> invalidBackup("Unsupported database column")
        }
    }
}

private fun SupportSQLiteDatabase.backupColumns(table: String): List<BackupColumn> =
    query("PRAGMA table_info(`$table`)").use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val name = cursor.textColumn("name")
                checkBackup(name.matches(Regex("[A-Za-z][A-Za-z0-9_]*")), "Invalid database column name")
                add(BackupColumn(name, cursor.textColumn("type"), cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow("pk"))))
            }
        }.sortedBy { it.name }
    }.also { checkBackup(it.isNotEmpty(), "Missing database table") }

private fun Cursor.textColumn(name: String): String = getString(getColumnIndexOrThrow(name))

private fun JsonReader.expectName(name: String) {
    checkBackup(peek() == JsonToken.NAME && nextName() == name, "Missing or unexpected backup field")
}

internal fun JsonReader.readText(max: Int): String {
    checkBackup(peek() == JsonToken.STRING, "Expected text")
    return nextString().also { checkBackup(it.length <= max, "Backup text is too long") }
}

internal fun JsonReader.readInteger(range: LongRange): Long {
    checkBackup(peek() == JsonToken.NUMBER, "Expected a whole number")
    val value = nextString().toLongOrNull() ?: invalidBackup("Invalid whole number")
    checkBackup(value in range, "Backup number is out of range")
    return value
}

internal fun JsonReader.readReal(): Double {
    checkBackup(peek() == JsonToken.NUMBER, "Expected a number")
    return nextDouble().also { checkBackup(it.isFinite(), "Invalid number") }
}

internal fun InputStream.readBackupBytes(): ByteArray {
    val output = ByteArrayOutputStream()
    LimitedBackupInput(this).copyTo(output)
    return output.toByteArray()
}

private class LimitedBackupInput(stream: InputStream) : FilterInputStream(stream) {
    private var remaining = MAX_BACKUP_BYTES

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) checkBackup(remaining-- > 0, "Backup exceeds the file size limit")
        return value
    }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(bytes, offset, minOf(length, remaining + 1))
        if (count > 0) {
            remaining -= count
            checkBackup(remaining >= 0, "Backup exceeds the file size limit")
        }
        return count
    }
}

private class LimitedBackupOutput(stream: OutputStream) : FilterOutputStream(stream) {
    private var remaining = MAX_BACKUP_BYTES

    override fun write(value: Int) {
        checkBackup(remaining-- > 0, "Backup exceeds the file size limit")
        out.write(value)
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        checkBackup(length <= remaining, "Backup exceeds the file size limit")
        remaining -= length
        out.write(bytes, offset, length)
    }

    override fun close() = flush()
}
