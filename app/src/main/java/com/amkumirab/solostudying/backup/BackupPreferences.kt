package com.amkumirab.solostudying.backup

import android.annotation.SuppressLint
import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.amkumirab.solostudying.breaks.BreakSessionStore
import com.amkumirab.solostudying.focus.FocusShieldManager
import com.amkumirab.solostudying.focusprofile.FocusProfileStore
import com.amkumirab.solostudying.notification.ReminderSettingsStore
import com.amkumirab.solostudying.notification.TimerAlarmSettingsStore
import com.amkumirab.solostudying.planner.StudyPlannerStore
import com.amkumirab.solostudying.planner.decodePlannerSubjects
import com.amkumirab.solostudying.planner.decodeStudyPlan
import com.amkumirab.solostudying.planner.decodeWeeklyAvailability
import com.amkumirab.solostudying.quickstart.QuickStartPreferences
import com.amkumirab.solostudying.sound.SoundSettingsStore
import java.io.StringReader
import java.io.StringWriter

internal typealias PortableSettings = Map<String, Map<String, Any>>

private enum class SettingKind { Boolean, Hour, Minute, Duration, SkillId, Volume, Json }

internal class BackupPreferences(private val context: Context) {
    private val fields = linkedMapOf(
        StudyPlannerStore.PREFERENCES_NAME to mapOf(
            "plan" to SettingKind.Json, "subjects" to SettingKind.Json, "availability" to SettingKind.Json,
        ),
        SoundSettingsStore.PREFERENCES_NAME to mapOf(
            "sound_enabled" to SettingKind.Boolean, "sound_volume" to SettingKind.Volume,
        ),
        ReminderSettingsStore.PREFERENCES_NAME to
            listOf("morning", "before_study", "evening").flatMap { prefix ->
                listOf("${prefix}_enabled" to SettingKind.Boolean, "${prefix}_hour" to SettingKind.Hour,
                    "${prefix}_minute" to SettingKind.Minute)
            }.toMap(),
        FocusProfileStore.PREFERENCES_NAME to mapOf("profiles" to SettingKind.Json),
        FocusShieldManager.PREFERENCES_NAME to mapOf("enabled" to SettingKind.Boolean),
        BreakSessionStore.PREFERENCES_NAME to mapOf("break_suggestions_enabled" to SettingKind.Boolean),
        TimerAlarmSettingsStore.PREFERENCES_NAME to mapOf("enabled" to SettingKind.Boolean),
        QuickStartPreferences.PREFERENCES_NAME to mapOf(
            "duration_minutes" to SettingKind.Duration, "skill_id" to SettingKind.SkillId,
        ),
        "solo_studying_tutorial_prefs" to mapOf("has_opened_before" to SettingKind.Boolean),
    )

    fun snapshot(): PortableSettings = fields.mapValues { (store, keys) ->
        val saved = preferences(store).all
        keys.keys.mapNotNull { key -> saved[key]?.let { key to it } }.toMap()
    }

    fun write(writer: JsonWriter, settings: PortableSettings) {
        writer.beginObject()
        fields.forEach { (store, keys) ->
            writer.name(store).beginObject()
            keys.keys.forEach { key ->
                when (val value = settings.getValue(store)[key]) {
                    null -> Unit
                    is Boolean -> writer.name(key).value(value)
                    is Number -> writer.name(key).value(value)
                    is String -> writer.name(key).value(value)
                    else -> invalidBackup("Unsupported setting")
                }
            }
            writer.endObject()
        }
        writer.endObject()
    }

    fun read(reader: JsonReader): PortableSettings {
        reader.beginObject()
        val settings = linkedMapOf<String, Map<String, Any>>()
        while (reader.hasNext()) {
            val store = reader.nextName()
            val keys = fields[store] ?: invalidBackup("Unknown settings group")
            checkBackup(store !in settings, "Repeated settings group")
            reader.beginObject()
            val values = linkedMapOf<String, Any>()
            while (reader.hasNext()) {
                val key = reader.nextName()
                val kind = keys[key] ?: invalidBackup("Unknown setting")
                checkBackup(key !in values, "Repeated setting")
                values[key] = when (kind) {
                    SettingKind.Boolean -> reader.nextBoolean()
                    SettingKind.Hour -> reader.readInteger(0L..23L).toInt()
                    SettingKind.Minute -> reader.readInteger(0L..59L).toInt()
                    SettingKind.Duration -> reader.readInteger(1L..480L).toInt()
                    SettingKind.SkillId -> reader.readInteger(-1L..Int.MAX_VALUE.toLong()).toInt()
                    SettingKind.Volume -> reader.readReal().also { checkBackup(it in 0.0..1.0, "Invalid volume") }.toFloat()
                    SettingKind.Json -> reader.readText(MAX_SETTING_CHARS).also { validateJsonSetting(key, it) }
                }
            }
            reader.endObject()
            settings[store] = values
        }
        reader.endObject()
        checkBackup(settings.keys == fields.keys, "Missing settings group")
        return settings
    }

    fun encode(settings: PortableSettings): String = StringWriter().apply {
        JsonWriter(this).use { write(it, settings) }
    }.toString()

    fun decode(encoded: String): PortableSettings = JsonReader(StringReader(encoded)).use {
        read(it).also { _ -> checkBackup(it.peek() == JsonToken.END_DOCUMENT, "Unexpected settings data") }
    }

    @SuppressLint("UseKtx")
    fun apply(settings: PortableSettings) {
        fields.forEach { (store, keys) ->
            val editor = preferences(store).edit()
            val values = settings.getValue(store)
            keys.keys.forEach { key ->
                when (val value = values[key]) {
                    null -> editor.remove(key)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    else -> invalidBackup("Unsupported setting")
                }
            }
            if (!editor.commit()) throw java.io.IOException("Could not save restored settings")
        }
    }

    private fun preferences(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun validateJsonSetting(key: String, raw: String) {
        // Check depth before handing the value to the existing planner decoders.
        JsonReader(StringReader(raw)).use { reader ->
            reader.readBoundedJson(depth = 0)
            checkBackup(reader.peek() == JsonToken.END_DOCUMENT, "Unexpected settings data")
        }
        try {
            when (key) {
                "plan" -> decodeStudyPlan(raw)
                "subjects" -> decodePlannerSubjects(raw)
                "availability" -> decodeWeeklyAvailability(raw)
                "profiles" -> FocusProfileStore(context).validateBackupProfiles(raw)
                else -> invalidBackup("Unsupported setting")
            }
        } catch (_: IllegalArgumentException) {
            invalidBackup("A saved planner or focus setting is invalid")
        } catch (_: org.json.JSONException) {
            invalidBackup("A saved planner or focus setting is invalid")
        }
    }
}

private const val MAX_SETTING_CHARS = 2_000_000

private fun JsonReader.readBoundedJson(depth: Int) {
    checkBackup(depth <= 24, "Settings are nested too deeply")
    when (peek()) {
        JsonToken.BEGIN_ARRAY -> {
            beginArray()
            while (hasNext()) readBoundedJson(depth + 1)
            endArray()
        }
        JsonToken.BEGIN_OBJECT -> {
            beginObject()
            val keys = hashSetOf<String>()
            while (hasNext()) {
                checkBackup(keys.add(nextName()), "Repeated setting field")
                readBoundedJson(depth + 1)
            }
            endObject()
        }
        else -> skipValue()
    }
}
