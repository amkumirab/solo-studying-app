package com.amkumirab.solostudying.focus

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Process
import androidx.core.content.edit

internal data class DistractionSettings(
    val enabled: Boolean,
    val selectedPackages: Set<String>,
    val showPopup: Boolean = false,
    val delay: DistractionDelay = DistractionDelay.FiveSeconds,
    val feedback: DistractionFeedback = DistractionFeedback.Default,
    val recordHistory: Boolean = false,
    val recordingRevision: Long = 0L,
) {
    fun recordingWindow(historyRevision: Long): DistractionRecordingWindow? =
        if (enabled && recordHistory) DistractionRecordingWindow(recordingRevision, historyRevision) else null
}

internal data class DistractionRecordingWindow(val settingsRevision: Long, val historyRevision: Long)

internal enum class DistractionFeedback(
    val label: String,
    val sound: Boolean = false,
    val vibration: Boolean = false,
) {
    Default("Default", sound = true),
    Silent("Silent"),
    Sound("Sound", sound = true),
    Vibration("Vibration", vibration = true),
    SoundAndVibration("Sound and vibration", sound = true, vibration = true);

    val notifyAlongsidePopup: Boolean
        get() = this != Default && (sound || vibration)
}

internal data class SelectableDistractionApp(val packageName: String, val label: String)

internal class DistractionSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "solo_studying_distraction_alerts", Context.MODE_PRIVATE,
    )

    fun read() = DistractionSettings(
        enabled = preferences.getBoolean("enabled", false),
        selectedPackages = preferences.getStringSet("selected_apps", null)?.toSet().orEmpty(),
        showPopup = preferences.getBoolean("show_popup", false),
        delay = DistractionDelay.entries.firstOrNull { it.name == preferences.getString("warning_delay", null) }
            ?: DistractionDelay.FiveSeconds,
        feedback = DistractionFeedback.entries.firstOrNull { it.name == preferences.getString("warning_feedback", null) }
            ?: DistractionFeedback.Default,
        recordHistory = preferences.getBoolean("record_history", false),
        recordingRevision = preferences.getLong(RECORDING_REVISION, 0L),
    )

    fun setEnabled(enabled: Boolean) = preferences.edit {
        putBoolean("enabled", enabled)
        if (enabled != preferences.getBoolean("enabled", false)) bumpRecordingRevision(this)
    }

    fun setShowPopup(enabled: Boolean) = preferences.edit { putBoolean("show_popup", enabled) }

    fun setDelay(delay: DistractionDelay) = preferences.edit { putString("warning_delay", delay.name) }

    fun setFeedback(feedback: DistractionFeedback) =
        preferences.edit { putString("warning_feedback", feedback.name) }

    fun setRecordHistory(enabled: Boolean) = preferences.edit {
        putBoolean("record_history", enabled)
        if (enabled != preferences.getBoolean("record_history", false)) bumpRecordingRevision(this)
    }

    fun setSelected(packageName: String, selected: Boolean) {
        val current = read().selectedPackages
        val updated = if (selected) current + packageName else current - packageName
        if (updated != current) preferences.edit {
            putStringSet("selected_apps", updated)
            bumpRecordingRevision(this)
        }
    }

    private fun bumpRecordingRevision(editor: SharedPreferences.Editor) {
        editor.putLong(RECORDING_REVISION, preferences.getLong(RECORDING_REVISION, 0L) + 1L)
    }

    private companion object {
        const val RECORDING_REVISION = "recording_revision"
    }
}

@Suppress("DEPRECATION")
internal fun hasDistractionUsageAccess(context: Context): Boolean =
    context.getSystemService(AppOpsManager::class.java)?.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
    ) == AppOpsManager.MODE_ALLOWED

@Suppress("DEPRECATION")
internal fun listDistractionApps(context: Context): List<SelectableDistractionApp> {
    val manager = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return manager.queryIntentActivities(launcher, 0)
        .distinctBy { it.activityInfo.packageName }
        .filterNot { it.activityInfo.packageName == context.packageName }
        .map { result ->
            val name = result.activityInfo.packageName
            val label = result.loadLabel(manager).toString().lineSequence().first().trim().take(80)
            SelectableDistractionApp(name, label.ifBlank { name })
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { app: SelectableDistractionApp -> app.label }
            .thenBy { it.packageName })
}
