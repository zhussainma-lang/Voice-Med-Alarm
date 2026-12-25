package com.example

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.alarm.AlarmScheduler
import com.example.ui.AppNavigation

class MainActivity : ComponentActivity() {

    private var launchMedicineId by mutableLongStateOf(-1L)
    private var launchSlotKey by mutableStateOf("MORNING")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before rendering Compose UI or creating ViewModels
        configureAppCheck(this, intent)

        handleAlarmExtras(intent)
        enableEdgeToEdge()

        setContent {
            AppNavigation(
                launchAlarmMedicineId = launchMedicineId,
                launchAlarmSlotKey = launchSlotKey,
                onConsumeLaunchAlarm = { launchMedicineId = -1L },
                onAlarmActiveChanged = { isActive -> applyAlarmWindowFlags(isActive) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmExtras(intent)
    }

    private fun handleAlarmExtras(intent: Intent?) {
        val medId = intent?.getLongExtra(AlarmScheduler.EXTRA_MEDICINE_ID, -1L) ?: -1L
        if (medId > 0L) {
            launchMedicineId = medId
            launchSlotKey = intent?.getStringExtra(AlarmScheduler.EXTRA_SLOT_KEY) ?: "MORNING"
            applyAlarmWindowFlags(isActive = true)
        }
    }

    private fun applyAlarmWindowFlags(isActive: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(isActive)
            setTurnScreenOn(isActive)
            if (isActive) {
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                runCatching { km?.requestDismissKeyguard(this, null) }
            }
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            if (isActive) {
                window.addFlags(flags)
            } else {
                window.clearFlags(flags)
            }
        }

        if (isActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
