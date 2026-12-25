package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.MedicineEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CaregiverRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to use the Caregiver Portal.")
    }

    private fun currentDisplayName(): String {
        val raw = auth.currentUser?.displayName?.trim().orEmpty()
        return if (raw.isNotBlank()) raw.take(60) else "Family Member"
    }

    suspend fun ensureUserProfileAndInvite(): Result<UserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val name = currentDisplayName()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val snap = userRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) {
                    val inviteRef = db.collection("care_invites").document(existing.careCode)
                    if (!inviteRef.get().await().exists()) {
                        inviteRef.set(
                            mapOf(
                                "patientUid" to uid,
                                "patientName" to existing.displayName.ifBlank { name },
                                "active" to true,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    return Result.success(existing)
                }
            }

            val code = generateCareCode()
            val profileMap = mapOf(
                "userId" to uid,
                "displayName" to name,
                "careCode" to code,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            userRef.set(profileMap).await()
            db.collection("care_invites").document(code).set(
                mapOf(
                    "patientUid" to uid,
                    "patientName" to name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(UserProfile(id = uid, userId = uid, displayName = name, careCode = code))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateCareCode(oldCode: String?): Result<String> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val name = currentDisplayName()
            val newCode = generateCareCode()
            val userRef = db.collection("users").document(uid)
            path = userRef.path

            if (!oldCode.isNullOrBlank()) {
                runCatching {
                    db.collection("care_invites").document(oldCode).update(
                        mapOf(
                            "active" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            db.collection("care_invites").document(newCode).set(
                mapOf(
                    "patientUid" to uid,
                    "patientName" to name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            userRef.update(
                mapOf(
                    "careCode" to newCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.GET, path, uid) }
        )
    }

    fun observeMyCaregivers(patientUid: String): Flow<List<CaregiverLink>> = flow {
        val path = "caregiver_links"
        emitAll(
            db.collection(path)
                .whereEqualTo("patientUid", patientUid)
                .snapshots()
                .map { snap -> snap.toObjects(CaregiverLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, patientUid) }
        )
    }

    fun observePatientsICareFor(caregiverUid: String): Flow<List<CaregiverLink>> = flow {
        val path = "caregiver_links"
        emitAll(
            db.collection(path)
                .whereEqualTo("caregiverUid", caregiverUid)
                .snapshots()
                .map { snap -> snap.toObjects(CaregiverLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, caregiverUid) }
        )
    }

    suspend fun requestCaregiverLink(inviteCodeRaw: String, relationRaw: String): Result<Unit> {
        var path = "care_invites"
        return try {
            val caregiverUid = requireUserId()
            val caregiverName = currentDisplayName()
            val code = inviteCodeRaw.trim().uppercase().filter { it.isLetterOrDigit() }
            require(code.length in 6..16) { "Enter a valid 8-character Care Code." }
            val relation = relationRaw.trim().ifBlank { "Family" }.take(40)

            val inviteSnap = db.collection("care_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Care Code not found. Please check with your family member."))
            }
            val invite = inviteSnap.toObject(CareInvite::class.java)
                ?: return Result.failure(IllegalArgumentException("Invalid Care Code."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("This Care Code is no longer active."))
            }
            if (invite.patientUid == caregiverUid) {
                return Result.failure(IllegalArgumentException("You cannot link to your own Care Code."))
            }

            val linkId = "${invite.patientUid}_$caregiverUid"
            val linkRef = db.collection("caregiver_links").document(linkId)
            path = linkRef.path

            val payload = mapOf(
                "patientUid" to invite.patientUid,
                "patientName" to invite.patientName.ifBlank { "Primary User" }.take(80),
                "caregiverUid" to caregiverUid,
                "caregiverName" to caregiverName,
                "relation" to relation,
                "inviteCode" to code,
                "status" to "PENDING",
                "canViewSchedule" to false,
                "canViewDoseStatus" to false,
                "canReceiveMissedAlerts" to false,
                "canEditReminders" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            linkRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCaregiverPermissions(
        link: CaregiverLink,
        status: String,
        canViewSchedule: Boolean,
        canViewDoseStatus: Boolean,
        canReceiveMissedAlerts: Boolean,
        canEditReminders: Boolean
    ): Result<Unit> {
        var path = "caregiver_links/${link.id}"
        return try {
            val uid = requireUserId()
            check(uid == link.patientUid) { "Only the primary user can change privacy controls." }

            val linkRef = db.collection("caregiver_links").document(link.id)
            path = linkRef.path
            linkRef.update(
                mapOf(
                    "status" to status,
                    "canViewSchedule" to canViewSchedule,
                    "canViewDoseStatus" to canViewDoseStatus,
                    "canReceiveMissedAlerts" to canReceiveMissedAlerts,
                    "canEditReminders" to canEditReminders,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            refreshAudienceListsForPatient(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeCaregiverLink(link: CaregiverLink): Result<Unit> {
        val path = "caregiver_links/${link.id}"
        return try {
            val uid = requireUserId()
            db.collection("caregiver_links").document(link.id).delete().await()
            if (uid == link.patientUid) {
                refreshAudienceListsForPatient(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAllMedicinesToCloud(
        medicines: List<MedicineEntity>
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val name = currentDisplayName()
            val linksSnap = db.collection("caregiver_links")
                .whereEqualTo("patientUid", uid)
                .get()
                .await()
            val links = linksSnap.toObjects(CaregiverLink::class.java)
            val scheduleViewerUids = links
                .filter { it.status == "APPROVED" && it.canViewSchedule }
                .map { it.caregiverUid }
                .distinct()
                .take(10)

            val colRef = db.collection("users").document(uid).collection("shared_medicines")
            path = colRef.path
            val existingDocs = colRef.get().await().documents
            val activeDocIds = medicines.map { "med_${it.id}" }.toSet()

            // Remove deleted local medicines from shared_medicines
            existingDocs.filter { it.id !in activeDocIds }.forEach { doc ->
                doc.reference.delete().await()
            }

            medicines.forEach { med ->
                val docId = "med_${med.id}"
                val docRef = colRef.document(docId)
                val existing = existingDocs.firstOrNull { it.id == docId }
                if (existing != null && existing.exists()) {
                    docRef.update(
                        mapOf(
                            "localMedicineId" to med.id,
                            "name" to med.name.take(100),
                            "dosage" to med.dosage.take(60),
                            "mealTiming" to med.mealTiming,
                            "slotKeys" to med.slotKeys.take(80),
                            "morningHour" to med.morningHour.toLong(),
                            "morningMinute" to med.morningMinute.toLong(),
                            "afternoonHour" to med.afternoonHour.toLong(),
                            "afternoonMinute" to med.afternoonMinute.toLong(),
                            "eveningHour" to med.eveningHour.toLong(),
                            "eveningMinute" to med.eveningMinute.toLong(),
                            "bedtimeHour" to med.bedtimeHour.toLong(),
                            "bedtimeMinute" to med.bedtimeMinute.toLong(),
                            "languageCode" to med.languageCode,
                            "notes" to med.notes.take(300),
                            "active" to med.isActive,
                            "viewerUids" to scheduleViewerUids,
                            "updatedByUid" to uid,
                            "updatedByName" to name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "patientUid" to uid,
                            "localMedicineId" to med.id,
                            "name" to med.name.take(100),
                            "dosage" to med.dosage.take(60),
                            "mealTiming" to med.mealTiming,
                            "slotKeys" to med.slotKeys.take(80),
                            "morningHour" to med.morningHour.toLong(),
                            "morningMinute" to med.morningMinute.toLong(),
                            "afternoonHour" to med.afternoonHour.toLong(),
                            "afternoonMinute" to med.afternoonMinute.toLong(),
                            "eveningHour" to med.eveningHour.toLong(),
                            "eveningMinute" to med.eveningMinute.toLong(),
                            "bedtimeHour" to med.bedtimeHour.toLong(),
                            "bedtimeMinute" to med.bedtimeMinute.toLong(),
                            "languageCode" to med.languageCode,
                            "notes" to med.notes.take(300),
                            "active" to med.isActive,
                            "viewerUids" to scheduleViewerUids,
                            "updatedByUid" to uid,
                            "updatedByName" to name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncDoseTakenToCloud(
        medicine: MedicineEntity,
        dateKey: String,
        slotKey: String,
        taken: Boolean
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val statusId = "${dateKey}_${medicine.id}_$slotKey"
            val docRef = db.collection("users").document(uid)
                .collection("shared_dose_status").document(statusId)
            path = docRef.path

            if (!taken) {
                docRef.delete().await()
                return Result.success(Unit)
            }

            val linksSnap = db.collection("caregiver_links")
                .whereEqualTo("patientUid", uid)
                .get()
                .await()
            val doseViewerUids = linksSnap.toObjects(CaregiverLink::class.java)
                .filter { it.status == "APPROVED" && it.canViewDoseStatus }
                .map { it.caregiverUid }
                .distinct()
                .take(10)

            docRef.set(
                mapOf(
                    "patientUid" to uid,
                    "dateKey" to dateKey,
                    "medicineName" to medicine.name.take(100),
                    "slotKey" to slotKey,
                    "status" to "TAKEN",
                    "viewerUids" to doseViewerUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishMissedDoseAlert(
        medicine: MedicineEntity,
        dateKey: String,
        slotKey: String,
        scheduledTimeText: String
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val patientName = currentDisplayName()
            val linksSnap = db.collection("caregiver_links")
                .whereEqualTo("patientUid", uid)
                .get()
                .await()
            val recipients = linksSnap.toObjects(CaregiverLink::class.java)
                .filter { it.status == "APPROVED" && it.canReceiveMissedAlerts }
                .map { it.caregiverUid }
                .distinct()
                .take(10)

            if (recipients.isEmpty()) return Result.success(Unit)

            val alertId = "missed_${dateKey}_${medicine.id}_$slotKey"
            val docRef = db.collection("users").document(uid)
                .collection("missed_alerts").document(alertId)
            path = docRef.path

            if (!docRef.get().await().exists()) {
                docRef.set(
                    mapOf(
                        "patientUid" to uid,
                        "patientName" to patientName,
                        "medicineName" to medicine.name.take(100),
                        "dosage" to medicine.dosage.take(60),
                        "slotKey" to slotKey,
                        "dateKey" to dateKey,
                        "scheduledTimeText" to scheduledTimeText.take(20),
                        "alertRecipientUids" to recipients,
                        "acknowledgedByUids" to emptyList<String>(),
                        "status" to "OPEN",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeSharedMedicinesForPatient(
        patientUid: String,
        viewerUid: String,
        isPatient: Boolean
    ): Flow<List<SharedMedicine>> = flow {
        val path = "users/$patientUid/shared_medicines"
        val query = if (isPatient) {
            db.collection("users").document(patientUid).collection("shared_medicines")
        } else {
            db.collection("users").document(patientUid).collection("shared_medicines")
                .whereArrayContains("viewerUids", viewerUid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(SharedMedicine::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, viewerUid) }
        )
    }

    fun observeSharedDoseStatusForPatient(
        patientUid: String,
        dateKey: String,
        viewerUid: String
    ): Flow<List<SharedDoseStatus>> = flow {
        val path = "users/$patientUid/shared_dose_status"
        emitAll(
            db.collection("users").document(patientUid).collection("shared_dose_status")
                .whereEqualTo("dateKey", dateKey)
                .whereArrayContains("viewerUids", viewerUid)
                .snapshots()
                .map { snap -> snap.toObjects(SharedDoseStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, viewerUid) }
        )
    }

    fun observeIncomingReminderRequests(patientUid: String): Flow<List<ReminderChangeRequest>> = flow {
        val path = "users/$patientUid/reminder_requests"
        emitAll(
            db.collection("users").document(patientUid).collection("reminder_requests")
                .snapshots()
                .map { snap -> snap.toObjects(ReminderChangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, patientUid) }
        )
    }

    fun observeMySubmittedRequests(
        patientUid: String,
        caregiverUid: String
    ): Flow<List<ReminderChangeRequest>> = flow {
        val path = "users/$patientUid/reminder_requests"
        emitAll(
            db.collection("users").document(patientUid).collection("reminder_requests")
                .whereEqualTo("caregiverUid", caregiverUid)
                .snapshots()
                .map { snap -> snap.toObjects(ReminderChangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, caregiverUid) }
        )
    }

    fun observeMissedAlertsForRecipient(
        patientUid: String,
        recipientUid: String
    ): Flow<List<MissedDoseAlert>> = flow {
        val path = "users/$patientUid/missed_alerts"
        emitAll(
            db.collection("users").document(patientUid).collection("missed_alerts")
                .whereArrayContains("alertRecipientUids", recipientUid)
                .snapshots()
                .map { snap -> snap.toObjects(MissedDoseAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> unwrapAndLogStreamError(error, OperationType.LIST, path, recipientUid) }
        )
    }

    suspend fun acknowledgeMissedAlert(alert: MissedDoseAlert): Result<Unit> {
        val path = "users/${alert.patientUid}/missed_alerts/${alert.id}"
        return try {
            val uid = requireUserId()
            val updatedAck = (alert.acknowledgedByUids + uid).distinct().take(10)
            db.collection("users").document(alert.patientUid)
                .collection("missed_alerts").document(alert.id)
                .update(
                    mapOf(
                        "status" to "ACKNOWLEDGED",
                        "acknowledgedByUids" to updatedAck,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReminderProposal(
        patientUid: String,
        actionType: String,
        targetMedicineId: String,
        medicineName: String,
        dosage: String,
        mealTiming: String,
        slotKeys: String,
        notes: String
    ): Result<Unit> {
        var path = "users/$patientUid/reminder_requests"
        return try {
            val caregiverUid = requireUserId()
            val caregiverName = currentDisplayName()
            require(medicineName.isNotBlank()) { "Medicine name is required." }
            require(dosage.isNotBlank()) { "Dosage is required." }

            val reqRef = db.collection("users").document(patientUid)
                .collection("reminder_requests").document()
            path = reqRef.path
            reqRef.set(
                mapOf(
                    "patientUid" to patientUid,
                    "caregiverUid" to caregiverUid,
                    "caregiverName" to caregiverName,
                    "actionType" to actionType,
                    "targetMedicineId" to targetMedicineId.take(128),
                    "medicineName" to medicineName.trim().take(100),
                    "dosage" to dosage.trim().take(60),
                    "mealTiming" to mealTiming,
                    "slotKeys" to slotKeys.ifBlank { "MORNING" }.take(80),
                    "notes" to notes.trim().take(300),
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToReminderRequest(
        request: ReminderChangeRequest,
        approve: Boolean
    ): Result<Unit> {
        val path = "users/${request.patientUid}/reminder_requests/${request.id}"
        return try {
            val uid = requireUserId()
            check(uid == request.patientUid) { "Only the primary user can approve or decline proposals." }
            db.collection("users").document(request.patientUid)
                .collection("reminder_requests").document(request.id)
                .update(
                    mapOf(
                        "status" to if (approve) "APPROVED" else "DECLINED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun caregiverDirectSaveMedicine(
        patientUid: String,
        existingMed: SharedMedicine?,
        name: String,
        dosage: String,
        mealTiming: String,
        slotKeys: String,
        notes: String
    ): Result<Unit> {
        var path = "users/$patientUid/shared_medicines"
        return try {
            val caregiverUid = requireUserId()
            val caregiverName = currentDisplayName()
            require(name.isNotBlank()) { "Medicine name is required." }
            require(dosage.isNotBlank()) { "Dosage is required." }

            val colRef = db.collection("users").document(patientUid).collection("shared_medicines")
            if (existingMed != null && existingMed.id.isNotBlank()) {
                val docRef = colRef.document(existingMed.id)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "name" to name.trim().take(100),
                        "dosage" to dosage.trim().take(60),
                        "mealTiming" to mealTiming,
                        "slotKeys" to slotKeys.ifBlank { "MORNING" }.take(80),
                        "morningHour" to existingMed.morningHour,
                        "morningMinute" to existingMed.morningMinute,
                        "afternoonHour" to existingMed.afternoonHour,
                        "afternoonMinute" to existingMed.afternoonMinute,
                        "eveningHour" to existingMed.eveningHour,
                        "eveningMinute" to existingMed.eveningMinute,
                        "bedtimeHour" to existingMed.bedtimeHour,
                        "bedtimeMinute" to existingMed.bedtimeMinute,
                        "languageCode" to existingMed.languageCode,
                        "notes" to notes.trim().take(300),
                        "active" to existingMed.active,
                        "updatedByUid" to caregiverUid,
                        "updatedByName" to caregiverName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val viewerUids = listOf(caregiverUid)

                val docRef = colRef.document("cg_${System.currentTimeMillis()}")
                path = docRef.path
                docRef.set(
                    mapOf(
                        "patientUid" to patientUid,
                        "localMedicineId" to 0L,
                        "name" to name.trim().take(100),
                        "dosage" to dosage.trim().take(60),
                        "mealTiming" to mealTiming,
                        "slotKeys" to slotKeys.ifBlank { "MORNING" }.take(80),
                        "morningHour" to 8L,
                        "morningMinute" to 0L,
                        "afternoonHour" to 13L,
                        "afternoonMinute" to 0L,
                        "eveningHour" to 18L,
                        "eveningMinute" to 0L,
                        "bedtimeHour" to 21L,
                        "bedtimeMinute" to 30L,
                        "languageCode" to "en",
                        "notes" to notes.trim().take(300),
                        "active" to true,
                        "viewerUids" to viewerUids,
                        "updatedByUid" to caregiverUid,
                        "updatedByName" to caregiverName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun refreshAudienceListsForPatient(patientUid: String) {
        val linksSnap = db.collection("caregiver_links")
            .whereEqualTo("patientUid", patientUid)
            .get()
            .await()
        val links = linksSnap.toObjects(CaregiverLink::class.java)

        val scheduleViewers = links
            .filter { it.status == "APPROVED" && it.canViewSchedule }
            .map { it.caregiverUid }
            .distinct()
            .take(10)

        val doseViewers = links
            .filter { it.status == "APPROVED" && it.canViewDoseStatus }
            .map { it.caregiverUid }
            .distinct()
            .take(10)

        val alertRecipients = links
            .filter { it.status == "APPROVED" && it.canReceiveMissedAlerts }
            .map { it.caregiverUid }
            .distinct()
            .take(10)

        db.collection("users").document(patientUid).collection("shared_medicines")
            .get().await().documents.forEach { doc ->
                doc.reference.update(
                    mapOf(
                        "viewerUids" to scheduleViewers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

        db.collection("users").document(patientUid).collection("shared_dose_status")
            .get().await().documents.forEach { doc ->
                doc.reference.update(
                    mapOf(
                        "viewerUids" to doseViewers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

        db.collection("users").document(patientUid).collection("missed_alerts")
            .get().await().documents.forEach { doc ->
                doc.reference.update(
                    mapOf(
                        "alertRecipientUids" to alertRecipients,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
    }

    private fun unwrapAndLogStreamError(
        error: Throwable,
        op: OperationType,
        path: String,
        scopedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == scopedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    private fun generateCareCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            append("VM")
            repeat(6) {
                append(chars.random())
            }
        }
    }
}
