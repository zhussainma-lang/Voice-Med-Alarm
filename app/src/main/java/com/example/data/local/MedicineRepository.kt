package com.example.data.local

import kotlinx.coroutines.flow.Flow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MedicineRepository(private val database: AppDatabase) {
    private val medicineDao = database.medicineDao()
    private val doseLogDao = database.doseLogDao()
    private val voiceDao = database.voiceRecordingDao()
    private val vitalDao = database.vitalReadingDao()

    val allMedicines: Flow<List<MedicineEntity>> = medicineDao.observeAllMedicines()
    val allVoices: Flow<List<VoiceRecordingEntity>> = voiceDao.observeAllVoices()
    val allVitals: Flow<List<VitalReadingEntity>> = vitalDao.observeAllReadings()
    val recentLogs: Flow<List<DoseLogEntity>> = doseLogDao.observeRecentLogs()

    fun observeTodayLogs(dateKey: String = currentDateKey()): Flow<List<DoseLogEntity>> =
        doseLogDao.observeLogsForDate(dateKey)

    suspend fun getMedicineById(id: Long): MedicineEntity? = medicineDao.getMedicineById(id)

    suspend fun getActiveMedicinesSync(): List<MedicineEntity> = medicineDao.getActiveMedicinesSync()

    suspend fun saveMedicine(medicine: MedicineEntity): Long {
        return if (medicine.id == 0L) {
            medicineDao.insertMedicine(medicine)
        } else {
            medicineDao.updateMedicine(medicine)
            medicine.id
        }
    }

    suspend fun deleteMedicine(id: Long) {
        medicineDao.deleteMedicineById(id)
    }

    suspend fun markDoseTaken(medicineId: Long, slotKey: String, dateKey: String = currentDateKey()) {
        doseLogDao.insertLog(
            DoseLogEntity(
                medicineId = medicineId,
                dateKey = dateKey,
                slotKey = slotKey,
                status = "TAKEN"
            )
        )
    }

    suspend fun unmarkDose(medicineId: Long, slotKey: String, dateKey: String = currentDateKey()) {
        doseLogDao.deleteLogForDose(medicineId, dateKey, slotKey)
    }

    suspend fun getVoiceById(id: Long): VoiceRecordingEntity? = voiceDao.getVoiceById(id)

    suspend fun saveVoiceRecording(voice: VoiceRecordingEntity): Long = voiceDao.insertVoice(voice)

    suspend fun deleteVoiceRecording(voice: VoiceRecordingEntity) {
        voiceDao.deleteVoiceById(voice.id)
        runCatching {
            val file = File(voice.filePath)
            if (file.exists()) file.delete()
        }
    }

    suspend fun saveVitalReading(reading: VitalReadingEntity): Long = vitalDao.insertReading(reading)

    suspend fun deleteVitalReading(id: Long) = vitalDao.deleteReadingById(id)

    companion object {
        fun currentDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
