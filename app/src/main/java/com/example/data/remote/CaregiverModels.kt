package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val careCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CareInvite(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CaregiverLink(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val caregiverUid: String = "",
    val caregiverName: String = "",
    val relation: String = "Family",
    val inviteCode: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REVOKED
    val canViewSchedule: Boolean = false,
    val canViewDoseStatus: Boolean = false,
    val canReceiveMissedAlerts: Boolean = false,
    val canEditReminders: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedMedicine(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val localMedicineId: Long = 0L,
    val name: String = "",
    val dosage: String = "",
    val mealTiming: String = "AFTER_FOOD",
    val slotKeys: String = "MORNING",
    val morningHour: Long = 8L,
    val morningMinute: Long = 0L,
    val afternoonHour: Long = 13L,
    val afternoonMinute: Long = 0L,
    val eveningHour: Long = 18L,
    val eveningMinute: Long = 0L,
    val bedtimeHour: Long = 21L,
    val bedtimeMinute: Long = 30L,
    val languageCode: String = "en",
    val notes: String = "",
    val active: Boolean = true,
    val viewerUids: List<String> = emptyList(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedDoseStatus(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val dateKey: String = "",
    val medicineName: String = "",
    val slotKey: String = "MORNING",
    val status: String = "TAKEN",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReminderChangeRequest(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val caregiverUid: String = "",
    val caregiverName: String = "",
    val actionType: String = "ADD", // ADD or UPDATE
    val targetMedicineId: String = "",
    val medicineName: String = "",
    val dosage: String = "",
    val mealTiming: String = "AFTER_FOOD",
    val slotKeys: String = "MORNING",
    val notes: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, DECLINED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MissedDoseAlert(
    @DocumentId val id: String = "",
    val patientUid: String = "",
    val patientName: String = "",
    val medicineName: String = "",
    val dosage: String = "",
    val slotKey: String = "MORNING",
    val dateKey: String = "",
    val scheduledTimeText: String = "",
    val alertRecipientUids: List<String> = emptyList(),
    val acknowledgedByUids: List<String> = emptyList(),
    val status: String = "OPEN", // OPEN or ACKNOWLEDGED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
