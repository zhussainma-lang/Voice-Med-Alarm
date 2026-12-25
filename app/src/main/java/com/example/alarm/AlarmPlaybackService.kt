package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.MultiLanguageTtsManager
import com.example.audio.VoiceRecorderManager
import com.example.data.local.AppDatabase
import com.example.data.local.MedicineRepository
import com.example.data.local.UserPreferences
import com.example.data.remote.CaregiverRepository
import com.example.localization.AppLanguage
import com.example.localization.MealTiming
import com.example.localization.StringsProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

private const val TAG = "AlarmPlaybackService"
const val ALARM_CHANNEL_ID = "medicine_voice_alarm_v2_channel"
const val ALARM_NOTIFICATION_ID = 7001

data class AlarmServiceEvent(
    val medicineId: Long,
    val slotKey: String,
    val isTest: Boolean
)

class AlarmPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var playbackJob: Job? = null
    private var voiceManager: VoiceRecorderManager? = null
    private var ttsManager: MultiLanguageTtsManager? = null
    private var alarmRingtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    @Volatile
    private var isStopped = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        voiceManager = VoiceRecorderManager(this)
        ttsManager = MultiLanguageTtsManager(this)
        vibrator = resolveVibrator()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val medicineId = intent?.getLongExtra(AlarmScheduler.EXTRA_MEDICINE_ID, -1L) ?: -1L
        val slotKey = intent?.getStringExtra(AlarmScheduler.EXTRA_SLOT_KEY) ?: "MORNING"
        val isTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false) ?: false

        if (action == ACTION_STOP_ALARM) {
            stopEverything()
            return START_NOT_STICKY
        }

        if (action == ACTION_MARK_TAKEN && medicineId > 0L) {
            isStopped = true
            _activeAlarmEvent.value = null
            playbackJob?.cancel()
            stopAudioAndVibration()
            serviceScope.launch {
                withContext(Dispatchers.IO) {
                    val repo = MedicineRepository(AppDatabase.getInstance(applicationContext))
                    val today = MedicineRepository.currentDateKey()
                    repo.markDoseTaken(medicineId, slotKey, today)
                    val med = repo.getMedicineById(medicineId)
                    if (med != null) {
                        runCatching {
                            CaregiverRepository(applicationContext)
                                .syncDoseTakenToCloud(med, today, slotKey, taken = true)
                        }
                    }
                }
                stopEverything()
            }
            return START_NOT_STICKY
        }

        // Start/restart alarm playback loop
        isStopped = false
        playbackJob?.cancel()
        stopAudioAndVibration()
        acquireWakeLocks()

        // Start foreground immediately with full-screen intent notification
        startForeground(
            ALARM_NOTIFICATION_ID,
            buildAlarmNotification(
                medicineId = medicineId,
                slotKey = slotKey,
                title = getString(R.string.app_name),
                body = getString(R.string.alarm_repeating_hint)
            )
        )

        if (medicineId > 0L) {
            _activeAlarmEvent.value = AlarmServiceEvent(medicineId, slotKey, isTest)
            if (!isTest) {
                launchAlarmActivity(medicineId, slotKey)
            }
        }

        playbackJob = serviceScope.launch {
            val repo = MedicineRepository(AppDatabase.getInstance(applicationContext))
            val prefs = UserPreferences(applicationContext)
            val medicine = if (medicineId > 0L) repo.getMedicineById(medicineId) else null

            if (medicine == null) {
                startVibrationLoop()
                while (!isStopped && currentCoroutineContext().isActive) {
                    playAlarmToneFor(3500L)
                    if (isStopped) break
                    delay(1500L)
                }
                return@launch
            }

            // Re-schedule tomorrow's daily alarm immediately (only for real scheduled triggers)
            if (!isTest) {
                AlarmScheduler.scheduleMedicineAlarms(applicationContext, medicine)
            }

            val lang = AppLanguage.fromCode(medicine.languageCode)
            val strings = StringsProvider.forLanguage(lang)
            val mealCue = strings.mealLabel(MealTiming.fromKey(medicine.mealTiming))
            val spokenMessage = strings.reminderSpokenTemplate(medicine.name, medicine.dosage, mealCue)
            val speakAfterVoice = runCatching {
                prefs.settingsFlow.first().speakMedicineDetailsAfterVoice
            }.getOrDefault(true)

            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(
                ALARM_NOTIFICATION_ID,
                buildAlarmNotification(
                    medicineId = medicine.id,
                    slotKey = slotKey,
                    title = "${strings.alarmBannerTitle}: ${medicine.name}",
                    body = "${medicine.dosage} • $mealCue • ${getString(R.string.alarm_repeating_hint)}"
                )
            )

            val voice = medicine.voiceRecordingId?.let { repo.getVoiceById(it) }
            val hasValidVoiceFile = voice != null && File(voice.filePath).exists()

            startVibrationLoop()

            // Repeat continuously until the patient presses Stop or I Took It
            while (!isStopped && currentCoroutineContext().isActive) {
                if (hasValidVoiceFile && voice != null) {
                    // Play a brief gentle chime first to get attention, then play the family voice
                    playAlarmToneFor(1200L)
                    if (isStopped || !currentCoroutineContext().isActive) break
                    playVoiceSuspend(voice.id, voice.filePath)
                    if (isStopped || !currentCoroutineContext().isActive) break
                    if (speakAfterVoice) {
                        delay(450L)
                        if (isStopped || !currentCoroutineContext().isActive) break
                        speakSuspend(spokenMessage, lang)
                    }
                } else {
                    playAlarmToneFor(3000L)
                    if (isStopped || !currentCoroutineContext().isActive) break
                    delay(350L)
                    if (isStopped || !currentCoroutineContext().isActive) break
                    speakSuspend(spokenMessage, lang)
                }

                if (isStopped || !currentCoroutineContext().isActive) break
                delay(2200L)
            }
        }

        return START_NOT_STICKY
    }

    private fun launchAlarmActivity(medicineId: Long, slotKey: String) {
        val openIntent = buildOpenAppIntent(this, medicineId, slotKey)
        try {
            startActivity(openIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Direct startActivity blocked; relying on full-screen intent notification", e)
        }
    }

    private suspend fun playAlarmToneFor(durationMs: Long) {
        if (isStopped) return
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val tone = RingtoneManager.getRingtone(applicationContext, uri)
            if (tone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    tone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                alarmRingtone = tone
                tone.play()
            }
            delay(durationMs)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to play alarm tone", e)
        } finally {
            stopAlarmTone()
        }
    }

    private suspend fun playVoiceSuspend(voiceId: Long, filePath: String) {
        if (isStopped) return
        withTimeoutOrNull(60_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val mgr = voiceManager
                if (mgr == null || isStopped) {
                    if (cont.isActive) cont.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                mgr.playFile(
                    voiceId = voiceId,
                    filePath = filePath,
                    useAlarmStream = true,
                    onFinished = {
                        if (cont.isActive) cont.resume(Unit)
                    }
                )
                cont.invokeOnCancellation {
                    mgr.stopPlayback()
                }
            }
        }
    }

    private suspend fun speakSuspend(text: String, lang: AppLanguage) {
        if (isStopped) return
        withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val mgr = ttsManager
                if (mgr == null || isStopped) {
                    if (cont.isActive) cont.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                mgr.speak(text, lang) {
                    if (cont.isActive) cont.resume(Unit)
                }
                cont.invokeOnCancellation {
                    mgr.stop()
                }
            }
        }
    }

    private fun stopAlarmTone() {
        runCatching { alarmRingtone?.stop() }
        alarmRingtone = null
    }

    private fun startVibrationLoop() {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val pattern = longArrayOf(0L, 700L, 500L, 700L, 1200L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
    }

    private fun resolveVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun acquireWakeLocks() {
        releaseWakeLocks()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:MedicineAlarmCpuLock"
            ).apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L) // Safety ceiling; released immediately on Stop
            }
        }
        if (!pm.isInteractive) {
            runCatching {
                @Suppress("DEPRECATION")
                screenWakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "$packageName:MedicineAlarmScreenWake"
                ).apply {
                    setReferenceCounted(false)
                    acquire(5_000L)
                }
            }
        }
    }

    private fun releaseWakeLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        }
        screenWakeLock = null
    }

    private fun stopAudioAndVibration() {
        stopAlarmTone()
        voiceManager?.stopPlayback()
        ttsManager?.stop()
        stopVibration()
    }

    private fun stopEverything() {
        isStopped = true
        _activeAlarmEvent.value = null
        playbackJob?.cancel()
        playbackJob = null
        stopAudioAndVibration()
        releaseWakeLocks()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun buildAlarmNotification(
        medicineId: Long,
        slotKey: String,
        title: String,
        body: String
    ): Notification {
        val openAppIntent = buildOpenAppIntent(this, medicineId, slotKey)
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takenIntent = Intent(this, AlarmPlaybackService::class.java).apply {
            action = ACTION_MARK_TAKEN
            putExtra(AlarmScheduler.EXTRA_MEDICINE_ID, medicineId)
            putExtra(AlarmScheduler.EXTRA_SLOT_KEY, slotKey)
        }
        val takenPending = PendingIntent.getService(
            this,
            102,
            takenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AlarmPlaybackService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPending = PendingIntent.getService(
            this,
            103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPending)
            .setFullScreenIntent(openPending, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(0, getString(R.string.action_mark_taken), takenPending)
            .addAction(0, getString(R.string.action_stop_alarm), stopPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALARM_CHANNEL_ID,
                getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.alarm_channel_description)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                setSound(null, null) // Audio is managed directly by the looping alarm service
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isStopped = true
        _activeAlarmEvent.value = null
        playbackJob?.cancel()
        stopAudioAndVibration()
        releaseWakeLocks()
        voiceManager?.release()
        ttsManager?.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_ALARM = "com.example.alarm.ACTION_START_ALARM"
        const val ACTION_MARK_TAKEN = "com.example.alarm.ACTION_MARK_TAKEN"
        const val ACTION_STOP_ALARM = "com.example.alarm.ACTION_STOP_ALARM"

        private val _activeAlarmEvent = MutableStateFlow<AlarmServiceEvent?>(null)
        val activeAlarmEvent: StateFlow<AlarmServiceEvent?> = _activeAlarmEvent.asStateFlow()

        fun buildOpenAppIntent(context: Context, medicineId: Long, slotKey: String): Intent {
            return Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                putExtra(AlarmScheduler.EXTRA_MEDICINE_ID, medicineId)
                putExtra(AlarmScheduler.EXTRA_SLOT_KEY, slotKey)
                putExtra(AlarmScheduler.EXTRA_FROM_ALARM, true)
            }
        }

        fun startAlarmService(
            context: Context,
            medicineId: Long,
            slotKey: String,
            isTest: Boolean = false
        ) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_START_ALARM
                putExtra(AlarmScheduler.EXTRA_MEDICINE_ID, medicineId)
                putExtra(AlarmScheduler.EXTRA_SLOT_KEY, slotKey)
                putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopAlarmService(context: Context) {
            _activeAlarmEvent.value = null
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
            runCatching { context.stopService(intent) }
        }
    }
}
