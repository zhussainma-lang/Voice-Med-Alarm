package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines ORDER BY isActive DESC, createdAt DESC")
    fun observeAllMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines WHERE isActive = 1")
    suspend fun getActiveMedicinesSync(): List<MedicineEntity>

    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    suspend fun getMedicineById(id: Long): MedicineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedicine(medicine: MedicineEntity): Long

    @Update
    suspend fun updateMedicine(medicine: MedicineEntity)

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun deleteMedicineById(id: Long)
}

@Dao
interface DoseLogDao {
    @Query("SELECT * FROM dose_logs WHERE dateKey = :dateKey")
    fun observeLogsForDate(dateKey: String): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs ORDER BY takenAtMillis DESC LIMIT 60")
    fun observeRecentLogs(): Flow<List<DoseLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: DoseLogEntity): Long

    @Query("DELETE FROM dose_logs WHERE medicineId = :medicineId AND dateKey = :dateKey AND slotKey = :slotKey")
    suspend fun deleteLogForDose(medicineId: Long, dateKey: String, slotKey: String)
}

@Dao
interface VoiceRecordingDao {
    @Query("SELECT * FROM voice_recordings ORDER BY createdAt DESC")
    fun observeAllVoices(): Flow<List<VoiceRecordingEntity>>

    @Query("SELECT * FROM voice_recordings WHERE id = :id LIMIT 1")
    suspend fun getVoiceById(id: Long): VoiceRecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoice(voice: VoiceRecordingEntity): Long

    @Query("DELETE FROM voice_recordings WHERE id = :id")
    suspend fun deleteVoiceById(id: Long)
}

@Dao
interface VitalReadingDao {
    @Query("SELECT * FROM vital_readings ORDER BY recordedAt DESC")
    fun observeAllReadings(): Flow<List<VitalReadingEntity>>

    @Query("SELECT * FROM vital_readings WHERE type = :type ORDER BY recordedAt DESC")
    fun observeReadingsByType(type: String): Flow<List<VitalReadingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: VitalReadingEntity): Long

    @Query("DELETE FROM vital_readings WHERE id = :id")
    suspend fun deleteReadingById(id: Long)
}
