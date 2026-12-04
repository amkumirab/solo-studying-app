package com.amkumirab.solostudying.backup

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.amkumirab.solostudying.MainActivity
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import com.amkumirab.solostudying.ui.theme.enableSoloStudyingEdgeToEdge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

class BackupActivity : ComponentActivity() {
    private val model by viewModels<BackupViewModel> {
        viewModelFactory {
            initializer {
                BackupViewModel(
                    BackupService(applicationContext, SoloStudyingDatabase.getDatabase(applicationContext)),
                    contentResolver, Dispatchers.IO,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableSoloStudyingEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
                it?.let(model::export)
            }
            val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
                it?.let(model::preview)
            }
            BackHandler(enabled = state.busy || state.restartRequired) {}
            SoloStudyingTheme {
                BackupScreen(
                    state = state,
                    onBack = ::finish,
                    onExport = { export.launch("solo-studying-${LocalDate.now()}.json") },
                    onImport = { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    onRecovery = model::previewRecovery,
                    onConfirm = model::restore,
                    onCancel = model::cancelPreview,
                    onRestart = ::restartApp,
                )
            }
        }
    }

    private fun restartApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK,
        ))
    }
}

internal data class BackupScreenState(
    val busy: Boolean = false,
    val recoveryAvailable: Boolean = false,
    val summary: BackupSummary? = null,
    val message: String? = null,
    val restartRequired: Boolean = false,
)

internal class BackupViewModel(
    private val service: BackupService,
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BackupScreenState(recoveryAvailable = service.hasRecoveryCopy))
    val state = mutableState.asStateFlow()
    private var prepared: BackupPreview? = null

    fun export(uri: Uri) = run("Could not export. Check the selected location and try again.") {
        withContext(io) {
            checkBackup(uri.scheme == ContentResolver.SCHEME_CONTENT, "Choose a file using the document picker.")
            val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("Could not write document")
            output.use { service.exportTo(it) }
        }
        mutableState.update { it.copy(message = "Backup saved.") }
    }

    fun preview(uri: Uri) = run("Could not read the backup. Choose a valid Solo Studying file.") {
        val result = withContext(io) {
            checkBackup(uri.scheme == ContentResolver.SCHEME_CONTENT, "Choose a file using the document picker.")
            val input = resolver.openInputStream(uri) ?: throw IOException("Could not read document")
            input.use { service.preview(it) }
        }
        showPreview(result)
    }

    fun previewRecovery() = run("Could not open the previous data copy.") {
        showPreview(service.previewRecovery())
    }

    fun cancelPreview() {
        if (state.value.busy) return
        prepared = null
        mutableState.update { it.copy(summary = null) }
    }

    fun restore() {
        val input = prepared ?: return
        run("Could not restore the backup. Your study records were not replaced.") {
            service.restore(input)
            prepared = null
            mutableState.update { it.copy(summary = null, restartRequired = true, message = "Backup restored.") }
        }
    }

    private fun showPreview(preview: BackupPreview) {
        prepared = preview
        mutableState.update { it.copy(summary = preview.summary) }
    }

    private fun run(fallback: String, operation: suspend () -> Unit) {
        if (state.value.busy || state.value.restartRequired) return
        mutableState.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: InvalidBackup) {
                mutableState.update { it.copy(message = failure.message) }
            } catch (_: RestoreSettingsPending) {
                prepared = null
                mutableState.update {
                    it.copy(summary = null, restartRequired = true,
                        message = "Study records were restored. Reopen the app to finish applying settings.")
                }
            } catch (_: Exception) {
                mutableState.update { it.copy(message = fallback) }
            } finally {
                mutableState.update { it.copy(busy = false, recoveryAvailable = service.hasRecoveryCopy) }
            }
        }
    }
}
