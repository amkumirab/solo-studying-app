package com.amkumirab.solostudying.backup

import android.content.Context
import androidx.core.util.AtomicFile
import androidx.room.Room
import androidx.room.withTransaction
import com.amkumirab.solostudying.breaks.BreakSessionStore
import com.amkumirab.solostudying.breaks.remainingSeconds
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.focus.FocusSessionStore
import com.amkumirab.solostudying.focuscycle.FocusCyclePhase
import com.amkumirab.solostudying.focuscycle.FocusCycleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class BackupPreview internal constructor(val summary: BackupSummary, internal val bytes: ByteArray)

internal class RestoreSettingsPending : IOException("Restored preferences still need to be applied")

internal class BackupService(
    context: Context,
    private val database: SoloStudyingDatabase,
    recoveryFile: File = File(context.noBackupFilesDir, "previous-study-backup.json"),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val appContext = context.applicationContext
    private val preferences = BackupPreferences(appContext)
    private val archive = BackupArchive(preferences)
    private val recovery = AtomicFile(recoveryFile)

    val hasRecoveryCopy: Boolean get() = recovery.baseFile.isFile

    suspend fun exportTo(output: OutputStream) = withContext(io) {
        operations.withLock {
            finishPendingSettingsLocked()
            val saved = ByteArrayOutputStream()
            database.withTransaction {
                archive.export(database.openHelper.writableDatabase, saved, System.currentTimeMillis())
            }
            val bytes = saved.toByteArray()
            validate(bytes)
            output.write(bytes)
            output.flush()
        }
    }

    suspend fun preview(input: InputStream): BackupPreview = withContext(io) {
        val bytes = input.readBackupBytes()
        BackupPreview(validate(bytes), bytes)
    }

    suspend fun previewRecovery(): BackupPreview = withContext(io) {
        operations.withLock {
            recovery.openRead().use { preview(it) }
        }
    }

    suspend fun restore(preview: BackupPreview) {
        operations.withLock {
            withContext(io) {
                ensureNoTimer()
                finishPendingSettingsLocked()
                // Complete or leave a durable recovery marker if the screen closes.
                withContext(NonCancellable) {
                    database.withTransaction {
                        ensureNoTimer()
                        val db = database.openHelper.writableDatabase
                        val oldData = ByteArrayOutputStream().also {
                            archive.export(db, it, System.currentTimeMillis())
                        }.toByteArray()
                        validate(oldData)
                        val output = recovery.startWrite()
                        try {
                            output.write(oldData)
                            recovery.finishWrite(output)
                        } catch (failure: Exception) {
                            recovery.failWrite(output)
                            throw failure
                        }
                        if (!recovery.openRead().use { it.readBackupBytes().contentEquals(oldData) }) {
                            throw IOException("Could not verify the recovery copy")
                        }
                        val restored = archive.replaceIn(db, preview.bytes.inputStream())
                        db.execSQL(
                            "INSERT OR REPLACE INTO pending_backup_settings (id, payload) VALUES (1, ?)",
                            arrayOf(preferences.encode(restored.settings)),
                        )
                    }
                    try {
                        finishPendingSettingsLocked()
                    } catch (_: Exception) {
                        throw RestoreSettingsPending()
                    }
                }
            }
        }
    }

    suspend fun finishPendingSettings() = withContext(io) {
        operations.withLock { finishPendingSettingsLocked() }
    }

    private suspend fun finishPendingSettingsLocked() {
        val pending = database.withTransaction {
            database.openHelper.writableDatabase.query("SELECT payload FROM pending_backup_settings WHERE id = 1")
                .use { if (it.moveToFirst()) it.getString(0) else null }
        } ?: return
        preferences.apply(preferences.decode(pending))
        database.withTransaction {
            database.openHelper.writableDatabase.execSQL("DELETE FROM pending_backup_settings WHERE id = 1")
        }
    }

    private suspend fun validate(bytes: ByteArray): BackupSummary {
        val scratch = Room.inMemoryDatabaseBuilder(appContext, SoloStudyingDatabase::class.java).build()
        try {
            return scratch.withTransaction {
                archive.replaceIn(scratch.openHelper.writableDatabase, bytes.inputStream()).summary
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: InvalidBackup) {
            throw failure
        } catch (_: Exception) {
            invalidBackup("The backup is incomplete or contains invalid records")
        } finally {
            scratch.close()
        }
    }

    private fun ensureNoTimer() {
        val running = FocusSessionStore(appContext).read() != null ||
            (BreakSessionStore(appContext).readSession()?.remainingSeconds(System.currentTimeMillis()) ?: 0L) > 0L ||
            FocusCycleStore(appContext).read()?.phase?.let { it != FocusCyclePhase.COMPLETE } == true
        checkBackup(!running, "Finish or cancel the current focus session, break, or cycle before restoring.")
    }

    private companion object {
        val operations = Mutex()
    }
}
