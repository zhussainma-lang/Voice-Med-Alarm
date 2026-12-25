package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "medicines")
data class MedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val dosage: String,
    val mealTiming: String = "AFTER_FOOD",
    val slotKeys: String = "MORNING",
    val morningHour: Int = 8,
    val morningMinute: Int = 0,
    val afternoonHour: Int = 13,
    val afternoonMinute: Int = 0,
    val eveningHour: Int = 18,
    val eveningMinute: Int = 0,
    val bedtimeHour: Int = 21,
    val bedtimeMinute: Int = 30,
    val voiceRecordingId: Long? = null,
    val languageCode: String = "en",
    val notes: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun activeSlots(): List<String> =
        slotKeys.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    fun timeForSlot(slotKey: String): Pair<Int, Int> = when (slotKey) {
        "MORNING" -> morningHour to morningMinute
        "AFTERNOON" -> afternoonHour to afternoonMinute
        "EVENING" -> eveningHour to eveningMinute
        "BEDTIME" -> bedtimeHour to bedtimeMinute
        else -> morningHour to morningMinute
    }
}

@Entity(tableName = "dose_logs")
data class DoseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val medicineId: Long,
    val dateKey: String,
    val slotKey: String,
    val status: String = "TAKEN",
    val takenAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_recordings")
data class VoiceRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val speakerRelation: String,
    val filePath: String,
    val durationSeconds: Int,
    val languageCode: String = "en",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vital_readings")
data class VitalReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String, // "BP" or "SUGAR"
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val pulse: Int? = null,
    val sugarValue: Int? = null,
    val sugarContext: String = "FASTING", // "FASTING", "AFTER_MEAL", "RANDOM"
    val notes: String = "",
    val recordedAt: Long = System.currentTimeMillis()
)
