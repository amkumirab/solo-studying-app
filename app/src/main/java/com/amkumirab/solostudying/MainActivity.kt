package com.amkumirab.solostudying

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.amkumirab.solostudying.data.database.SoloStudyingDatabase
import com.amkumirab.solostudying.backup.BackupService
import com.amkumirab.solostudying.notification.NotificationHelper
import com.amkumirab.solostudying.notification.FocusSessionNotifier
import com.amkumirab.solostudying.notification.TimerAlarmAlerts
import com.amkumirab.solostudying.focus.FocusSessionStore
import com.amkumirab.solostudying.data.repository.SoloStudyingRepository
import com.amkumirab.solostudying.sound.RpgSoundManager
import com.amkumirab.solostudying.ui.screens.MainAppScreen
import com.amkumirab.solostudying.ui.theme.SoloStudyingTheme
import com.amkumirab.solostudying.ui.theme.enableSoloStudyingEdgeToEdge
import com.amkumirab.solostudying.ui.viewmodel.SoloStudyingViewModel
import com.amkumirab.solostudying.ui.viewmodel.SoloStudyingViewModelFactory
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

class MainActivity : ComponentActivity() {
  private lateinit var viewModel: SoloStudyingViewModel

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableSoloStudyingEdgeToEdge()
    finishRestoreAndStart(SoloStudyingDatabase.getDatabase(applicationContext))
  }

  private fun finishRestoreAndStart(database: SoloStudyingDatabase) {
    lifecycleScope.launch {
      try {
        BackupService(applicationContext, database).finishPendingSettings()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        setContent {
          SoloStudyingTheme {
            Scaffold { insets ->
              Column(
                Modifier.fillMaxSize().padding(insets).padding(20.dp),
                verticalArrangement = Arrangement.Center,
              ) {
                Text("Could not finish opening your study data. Your records have not been cleared.")
                Button(onClick = { finishRestoreAndStart(database) }) { Text("Retry") }
              }
            }
          }
        }
        return@launch
      }
      if (!::viewModel.isInitialized) startApp(database)
    }
  }

  private fun startApp(database: SoloStudyingDatabase) {
    RpgSoundManager.initialize(applicationContext)

    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      ActivityCompat.requestPermissions(
        this,
        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
        NOTIFICATION_PERMISSION_REQUEST,
      )
    }

    NotificationHelper.createNotificationChannel(applicationContext)
    FocusSessionNotifier.createChannel(applicationContext)
    NotificationHelper.scheduleDailyAlarms(applicationContext)

    prepareFocusAction(intent)

    val repository = SoloStudyingRepository(database)
    viewModel = ViewModelProvider(
      this,
      SoloStudyingViewModelFactory(repository, applicationContext)
    )[SoloStudyingViewModel::class.java]
    routeNavigationIntent(intent)

    setContent {
      SoloStudyingTheme {
        MainAppScreen(viewModel = viewModel)
      }
    }
    TimerAlarmAlerts.restore(applicationContext)
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.RESUMED) {
        TimerAlarmAlerts.events.collect { event ->
          if (event != null && event.expiresAtMillis > System.currentTimeMillis() &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            startActivity(TimerAlarmAlerts.screenIntent(this@MainActivity, event))
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (prepareFocusAction(intent) && ::viewModel.isInitialized) {
      viewModel.processPendingFocusAction()
    }
    if (::viewModel.isInitialized) routeNavigationIntent(intent)
  }

  private fun prepareFocusAction(intent: Intent?): Boolean {
    if (intent?.action != ACTION_FINISH_FOCUS_SESSION) return false
    intent.action = ACTION_OPEN_FOCUS_SESSION
    return FocusSessionStore(applicationContext).requestFinish()
  }

  private fun routeNavigationIntent(intent: Intent?) {
    when (intent?.action) {
      ACTION_OPEN_FOCUS_SESSION -> viewModel.requestFocusScreen()
      ACTION_START_QUICK_FOCUS -> viewModel.requestQuickFocus()
      ACTION_OPEN_STATS -> viewModel.requestStatsScreen()
    }
  }

  companion object {
    const val ACTION_OPEN_FOCUS_SESSION = "com.amkumirab.solostudying.ACTION_OPEN_FOCUS_SESSION"
    const val ACTION_FINISH_FOCUS_SESSION = "com.amkumirab.solostudying.ACTION_FINISH_FOCUS_SESSION"
    const val ACTION_START_QUICK_FOCUS = "com.amkumirab.solostudying.ACTION_START_QUICK_FOCUS"
    const val ACTION_OPEN_STATS = "com.amkumirab.solostudying.ACTION_OPEN_STATS"
    const val NOTIFICATION_PERMISSION_REQUEST = 101
  }
}
