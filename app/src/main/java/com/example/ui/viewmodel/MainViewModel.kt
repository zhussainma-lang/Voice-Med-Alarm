package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduler
import com.example.audio.MultiLanguageTtsManager
import com.example.audio.VoiceRecorderManager
import com.example.data.ai.PrescriptionScanResult
import com.example.data.ai.PrescriptionScannerRepository
import com.example.data.ai.ScannedMedicineDraft
import com.example.data.local.DoseLogEntity
import com.example.data.local.MedicineEntity
import com.example.data.local.MedicineRepository
import com.example.data.local.UserPreferences
import com.example.data.local.UserSettings
import com.example.data.local.VitalReadingEntity
import com.example.data.local.VoiceRecordingEntity
import com.example.data.remote.CaregiverRepository
import com.example.data.remote.ReminderChangeRequest
import com.example.localization.AppLanguage
import com.example.localization.MealTiming
import com.example.localization.StringsProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private const val TAG = "MainViewModel"

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Loading : ScanUiState
    data class Success(val result: PrescriptionScanResult) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

data class ActiveAlarmUi(
    val medicine: MedicineEntity,
    val slotKey: String,
    val voiceTitle: String?
)

class MainViewModel(
    private val appContext: Context,
    private val repository: MedicineRepository,
    private val preferences: UserPreferences,
    private val caregiverRepo: CaregiverRepository,
    private val scannerRepo: PrescriptionScannerRepository,
    val voiceRecorder: VoiceRecorderManager,
    val ttsManager: MultiLanguageTtsManager
) : ViewModel() {

    val userSettings: StateFlow<UserSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserSettings())

    val medicines: StateFlow<List<MedicineEntity>> = repository.allMedicines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val todayLogs: StateFlow<List<DoseLogEntity>> = repository.observeTodayLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val voices: StateFlow<List<VoiceRecordingEntity>> = repository.allVoices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val vitals: StateFlow<List<VitalReadingEntity>> = repository.allVitals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _activeAlarm = MutableStateFlow<ActiveAlarmUi?>(null)
    val activeAlarm: StateFlow<ActiveAlarmUi?> = _activeAlarm.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            com.example.alarm.AlarmPlaybackService.activeAlarmEvent.collect { event ->
                if (event == null) {
                    if (_activeAlarm.value != null) {
                        _activeAlarm.value = null
                    }
                } else {
                    val current = _activeAlarm.value
                    if (current == null ||
                        current.medicine.id != event.medicineId ||
                        current.slotKey != event.slotKey
                    ) {
                        val med = repository.getMedicineById(event.medicineId) ?: return@collect
                        val voice = med.voiceRecordingId?.let { repository.getVoiceById(it) }
                        _activeAlarm.value = ActiveAlarmUi(
                            medicine = med,
                            slotKey = event.slotKey,
                            voiceTitle = voice?.title
                        )
                    }
                }
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferences.setLanguage(language)
        }
    }

    fun setLargeTextMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setLargeTextMode(enabled)
        }
    }

    fun setSpeakAfterVoice(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setSpeakAfterVoice(enabled)
        }
    }

    fun saveMedicine(medicine: MedicineEntity) {
        viewModelScope.launch {
            val id = repository.saveMedicine(medicine)
            val saved = medicine.copy(id = id)
            AlarmScheduler.scheduleMedicineAlarms(appContext, saved)
            val currentList = repository.allMedicines.first()
            caregiverRepo.syncAllMedicinesToCloud(currentList)
        }
    }

    fun deleteMedicine(medicine: MedicineEntity) {
        viewModelScope.launch {
            AlarmScheduler.cancelMedicineAlarms(appContext, medicine.id)
            repository.deleteMedicine(medicine.id)
            val currentList = repository.allMedicines.first()
            caregiverRepo.syncAllMedicinesToCloud(currentList)
        }
    }

    fun toggleDoseTaken(medicine: MedicineEntity, slotKey: String, currentlyTaken: Boolean) {
        viewModelScope.launch {
            val today = MedicineRepository.currentDateKey()
            if (currentlyTaken) {
                repository.unmarkDose(medicine.id, slotKey, today)
                caregiverRepo.syncDoseTakenToCloud(medicine, today, slotKey, taken = false)
            } else {
                repository.markDoseTaken(medicine.id, slotKey, today)
                caregiverRepo.syncDoseTakenToCloud(medicine, today, slotKey, taken = true)
            }
        }
    }

    fun checkAndPublishMissedDoses() {
        viewModelScope.launch {
            val meds = medicines.value.filter { it.isActive }
            val logs = todayLogs.value
            val now = Calendar.getInstance()
            val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val today = MedicineRepository.currentDateKey()
            var publishedCount = 0

            meds.forEach { med ->
                med.activeSlots().forEach { slot ->
                    val (h, m) = med.timeForSlot(slot)
                    val slotMinutes = h * 60 + m
                    val isTaken = logs.any { it.medicineId == med.id && it.slotKey == slot }
                    // Consider missed if > 30 minutes past scheduled slot today and not taken
                    if (!isTaken && nowMinutes - slotMinutes >= 30) {
                        val timeText = String.format(Locale.US, "%02d:%02d", h, m)
                        val res = caregiverRepo.publishMissedDoseAlert(med, today, slot, timeText)
                        if (res.isSuccess) publishedCount++
                    }
                }
            }
            _statusBanner.value = if (publishedCount > 0) {
                "Checked schedule: notified consented caregivers about overdue doses."
            } else {
                "All due doses so far are on track."
            }
        }
    }

    fun importApprovedCaregiverRequest(request: ReminderChangeRequest) {
        viewModelScope.launch {
            val existing = if (request.targetMedicineId.isNotBlank()) {
                val localId = request.targetMedicineId.removePrefix("med_").toLongOrNull()
                if (localId != null) repository.getMedicineById(localId) else null
            } else {
                medicines.value.firstOrNull {
                    it.name.equals(request.medicineName, ignoreCase = true)
                }
            }

            val updated = (existing ?: MedicineEntity(
                name = request.medicineName,
                dosage = request.dosage
            )).copy(
                name = request.medicineName,
                dosage = request.dosage,
                mealTiming = request.mealTiming,
                slotKeys = request.slotKeys.ifBlank { "MORNING" },
                notes = request.notes,
                languageCode = userSettings.value.language.code,
                isActive = true
            )
            saveMedicine(updated)
            _statusBanner.value = "Added '${request.medicineName}' to your schedule & alarms."
        }
    }

    fun startVoiceRecording() {
        val result = voiceRecorder.startRecording(viewModelScope)
        if (result.isFailure) {
            _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                ?: "Could not start microphone recording."
        }
    }

    fun stopAndSaveVoiceRecording(title: String, relation: String, language: AppLanguage) {
        viewModelScope.launch {
            val recorded = voiceRecorder.stopRecording()
            if (recorded != null) {
                val (path, duration) = recorded
                val cleanTitle = title.trim().ifBlank { "$relation Voice Reminder" }
                repository.saveVoiceRecording(
                    VoiceRecordingEntity(
                        title = cleanTitle,
                        speakerRelation = relation,
                        filePath = path,
                        durationSeconds = duration,
                        languageCode = language.code
                    )
                )
                _statusBanner.value = "Saved '$cleanTitle' (${duration}s) offline."
            } else {
                _statusBanner.value = "Recording was too short or empty."
            }
        }
    }

    fun playOrStopVoice(voice: VoiceRecordingEntity) {
        if (voiceRecorder.playingVoiceId.value == voice.id) {
            voiceRecorder.stopPlayback()
        } else {
            voiceRecorder.playFile(voice.id, voice.filePath)
        }
    }

    fun deleteVoice(voice: VoiceRecordingEntity) {
        viewModelScope.launch {
            if (voiceRecorder.playingVoiceId.value == voice.id) {
                voiceRecorder.stopPlayback()
            }
            repository.deleteVoiceRecording(voice)
        }
    }

    fun testLanguageVoice(language: AppLanguage, sampleMedName: String = "Metformin 500mg") {
        val strings = StringsProvider.forLanguage(language)
        val text = strings.reminderSpokenTemplate(sampleMedName, "1 tablet", strings.afterFood)
        ttsManager.speak(text, language)
    }

    fun triggerInAppAlarm(medicine: MedicineEntity, slotKey: String) {
        viewModelScope.launch {
            val voice = medicine.voiceRecordingId?.let { repository.getVoiceById(it) }
            _activeAlarm.value = ActiveAlarmUi(
                medicine = medicine,
                slotKey = slotKey,
                voiceTitle = voice?.title
            )
            // Use the same looping foreground service so "Hear Alert" behaves just like a real alarm
            runCatching {
                com.example.alarm.AlarmPlaybackService.startAlarmService(
                    context = appContext,
                    medicineId = medicine.id,
                    slotKey = slotKey,
                    isTest = true
                )
            }.onFailure {
                Log.w(TAG, "Unable to start foreground alarm service for preview; falling back to in-app audio", it)
                val lang = AppLanguage.fromCode(medicine.languageCode)
                val strings = StringsProvider.forLanguage(lang)
                val mealCue = strings.mealLabel(MealTiming.fromKey(medicine.mealTiming))
                val spoken = strings.reminderSpokenTemplate(medicine.name, medicine.dosage, mealCue)
                if (voice != null) {
                    voiceRecorder.playFile(voice.id, voice.filePath, useAlarmStream = true) {
                        if (userSettings.value.speakMedicineDetailsAfterVoice) {
                            ttsManager.speak(spoken, lang)
                        }
                    }
                } else {
                    ttsManager.speak(spoken, lang)
                }
            }
        }
    }

    fun openAlarmFromIntent(medicineId: Long, slotKey: String) {
        if (medicineId <= 0L) return
        viewModelScope.launch {
            val med = repository.getMedicineById(medicineId) ?: return@launch
            val voice = med.voiceRecordingId?.let { repository.getVoiceById(it) }
            _activeAlarm.value = ActiveAlarmUi(med, slotKey, voice?.title)
        }
    }

    fun dismissActiveAlarm(markTaken: Boolean) {
        val active = _activeAlarm.value
        com.example.alarm.AlarmPlaybackService.stopAlarmService(appContext)
        voiceRecorder.stopPlayback()
        ttsManager.stop()
        if (markTaken && active != null) {
            toggleDoseTaken(active.medicine, active.slotKey, currentlyTaken = false)
        }
        _activeAlarm.value = null
    }

    fun logBloodPressure(systolic: Int, diastolic: Int, pulse: Int?, notes: String) {
        viewModelScope.launch {
            repository.saveVitalReading(
                VitalReadingEntity(
                    type = "BP",
                    systolic = systolic,
                    diastolic = diastolic,
                    pulse = pulse,
                    notes = notes.trim()
                )
            )
            _statusBanner.value = "Saved BP reading: $systolic/$diastolic mmHg"
        }
    }

    fun logBloodSugar(value: Int, sugarContext: String, notes: String) {
        viewModelScope.launch {
            repository.saveVitalReading(
                VitalReadingEntity(
                    type = "SUGAR",
                    sugarValue = value,
                    sugarContext = sugarContext,
                    notes = notes.trim()
                )
            )
            _statusBanner.value = "Saved Blood Sugar: $value mg/dL"
        }
    }

    fun deleteVital(id: Long) {
        viewModelScope.launch {
            repository.deleteVitalReading(id)
        }
    }

    fun scanPrescription(imageUri: Uri) {
        viewModelScope.launch {
            _scanState.value = ScanUiState.Loading
            try {
                val res = scannerRepo.scanPrescription(
                    context = appContext,
                    imageUri = imageUri,
                    language = userSettings.value.language
                )
                _scanState.value = ScanUiState.Success(res)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prescription scan failed", e)
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Could not scan prescription. Check internet connection and try again."
                )
            }
        }
    }

    fun resetScanState() {
        _scanState.value = ScanUiState.Idle
    }

    fun importScannedMedicines(drafts: List<ScannedMedicineDraft>, voiceId: Long?) {
        viewModelScope.launch {
            val langCode = userSettings.value.language.code
            drafts.filter { it.selected }.forEach { draft ->
                val med = MedicineEntity(
                    name = draft.name,
                    dosage = draft.dosage,
                    mealTiming = draft.mealTiming,
                    slotKeys = draft.timeSlots.joinToString(","),
                    voiceRecordingId = voiceId,
                    languageCode = langCode,
                    notes = draft.notes,
                    isActive = true
                )
                val id = repository.saveMedicine(med)
                AlarmScheduler.scheduleMedicineAlarms(appContext, med.copy(id = id))
            }
            val currentList = repository.allMedicines.first()
            caregiverRepo.syncAllMedicinesToCloud(currentList)
            _scanState.value = ScanUiState.Idle
            _statusBanner.value = "Imported ${drafts.count { it.selected }} medicine(s) and set offline alarms."
        }
    }

    override fun onCleared() {
        voiceRecorder.release()
        ttsManager.shutdown()
        super.onCleared()
    }
}
