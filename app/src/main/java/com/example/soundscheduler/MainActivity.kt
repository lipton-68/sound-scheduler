package com.example.soundscheduler

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.soundscheduler.data.RuleRepository
import com.example.soundscheduler.scheduler.AlarmScheduler
import com.example.soundscheduler.service.NotificationHelper
import com.example.soundscheduler.ui.MainScreen
import com.example.soundscheduler.ui.theme.SoundSchedulerTheme

class MainActivity : ComponentActivity() {

    private var canScheduleExact by mutableStateOf(true)
    private var hasNotificationPermission by mutableStateOf(true)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RuleRepository.ensureInitialized(this)
        NotificationHelper.ensureChannels(this)
        enableEdgeToEdge()
        refreshPermissionState()

        setContent {
            SoundSchedulerTheme {
                MainScreen(
                    canScheduleExact = canScheduleExact,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestExactAlarm = { openExactAlarmSettings() },
                    onRequestNotificationPermission = { requestNotificationsIfNeeded() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionState()
        if (canScheduleExact) {
            AlarmScheduler.rescheduleAll(this)
        }
    }

    private fun refreshPermissionState() {
        canScheduleExact = AlarmScheduler.canScheduleExact(this)
        hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
