package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.CaregiverAlertNotifier
import com.example.data.local.MedicineRepository
import com.example.data.remote.CaregiverLink
import com.example.data.remote.CaregiverRepository
import com.example.data.remote.MissedDoseAlert
import com.example.data.remote.ReminderChangeRequest
import com.example.data.remote.SharedDoseStatus
import com.example.data.remote.SharedMedicine
import com.example.data.remote.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "CaregiverPortalVM"

sealed interface PortalUiState<out T> {
    data object Loading : PortalUiState<Nothing>
    data class Success<T>(val data: T) : PortalUiState<T>
    data class Error(val message: String) : PortalUiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class CaregiverPortalViewModel(
    private val appContext: Context,
    private val repository: CaregiverRepository,
    private val currentUserId: String
) : ViewModel() {

    private val notifiedAlertIds = mutableSetOf<String>()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _selectedPatientUid = MutableStateFlow<String?>(null)
    val selectedPatientUid: StateFlow<String?> = _selectedPatientUid.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfileAndInvite()
        }
    }

    val profileState: StateFlow<PortalUiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId)
            .toPortalState("Failed to load profile")

    val myCaregiversState: StateFlow<PortalUiState<List<CaregiverLink>>> =
        repository.observeMyCaregivers(currentUserId)
            .toPortalState("Failed to load caregivers")

    val patientsICareForState: StateFlow<PortalUiState<List<CaregiverLink>>> =
        repository.observePatientsICareFor(currentUserId)
            .onEach { links ->
                val approved = links.filter { it.status == "APPROVED" }
                if (_selectedPatientUid.value == null && approved.isNotEmpty()) {
                    _selectedPatientUid.value = approved.first().patientUid
                }
            }
            .toPortalState("Failed to load linked family members")

    val incomingRequestsState: StateFlow<PortalUiState<List<ReminderChangeRequest>>> =
        repository.observeIncomingReminderRequests(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toPortalState("Failed to load caregiver proposals")

    val selectedPatientLink: StateFlow<CaregiverLink?> = combine(
        patientsICareForState,
        selectedPatientUid
    ) { state, selectedUid ->
        val links = (state as? PortalUiState.Success)?.data.orEmpty()
        links.firstOrNull { it.patientUid == selectedUid }
            ?: links.firstOrNull { it.status == "APPROVED" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val remoteMedicinesState: StateFlow<PortalUiState<List<SharedMedicine>>> =
        selectedPatientLink.flatMapLatest { link ->
            if (link == null || link.status != "APPROVED" || !link.canViewSchedule) {
                flowOf(PortalUiState.Success(emptyList()))
            } else {
                repository.observeSharedMedicinesForPatient(
                    patientUid = link.patientUid,
                    viewerUid = currentUserId,
                    isPatient = false
                ).map<List<SharedMedicine>, PortalUiState<List<SharedMedicine>>> {
                    PortalUiState.Success(it.sortedBy { med -> med.name })
                }.catch { emit(PortalUiState.Error(unwrapFirestoreMessage(it, "Unable to read shared schedule"))) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PortalUiState.Loading)

    val remoteDoseStatusState: StateFlow<PortalUiState<List<SharedDoseStatus>>> =
        selectedPatientLink.flatMapLatest { link ->
            if (link == null || link.status != "APPROVED" || !link.canViewDoseStatus) {
                flowOf(PortalUiState.Success(emptyList()))
            } else {
                repository.observeSharedDoseStatusForPatient(
                    patientUid = link.patientUid,
                    dateKey = MedicineRepository.currentDateKey(),
                    viewerUid = currentUserId
                ).map<List<SharedDoseStatus>, PortalUiState<List<SharedDoseStatus>>> {
                    PortalUiState.Success(it)
                }.catch { emit(PortalUiState.Error(unwrapFirestoreMessage(it, "Unable to read dose status"))) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PortalUiState.Loading)

    val remoteMissedAlertsState: StateFlow<PortalUiState<List<MissedDoseAlert>>> =
        selectedPatientLink.flatMapLatest { link ->
            if (link == null || link.status != "APPROVED" || !link.canReceiveMissedAlerts) {
                flowOf(PortalUiState.Success(emptyList()))
            } else {
                repository.observeMissedAlertsForRecipient(
                    patientUid = link.patientUid,
                    recipientUid = currentUserId
                ).onEach { alerts ->
                    alerts.filter { it.status == "OPEN" && it.id !in notifiedAlertIds }.forEach { alert ->
                        notifiedAlertIds.add(alert.id)
                        CaregiverAlertNotifier.notifyMissedDose(appContext, alert)
                    }
                }.map<List<MissedDoseAlert>, PortalUiState<List<MissedDoseAlert>>> {
                    PortalUiState.Success(it.sortedByDescending { a -> a.createdAt?.seconds ?: 0L })
                }.catch { emit(PortalUiState.Error(unwrapFirestoreMessage(it, "Unable to load missed dose alerts"))) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PortalUiState.Loading)

    val mySubmittedRequestsState: StateFlow<PortalUiState<List<ReminderChangeRequest>>> =
        selectedPatientLink.flatMapLatest { link ->
            if (link == null || link.status != "APPROVED") {
                flowOf(PortalUiState.Success(emptyList()))
            } else {
                repository.observeMySubmittedRequests(link.patientUid, currentUserId)
                    .map<List<ReminderChangeRequest>, PortalUiState<List<ReminderChangeRequest>>> {
                        PortalUiState.Success(it.sortedByDescending { r -> r.createdAt?.seconds ?: 0L })
                    }.catch { emit(PortalUiState.Error(unwrapFirestoreMessage(it, "Unable to load proposals"))) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PortalUiState.Loading)

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun selectPatient(patientUid: String) {
        _selectedPatientUid.value = patientUid
    }

    fun regenerateCareCode(currentCode: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.regenerateCareCode(currentCode)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Generated new Care Code: $it" },
                onFailure = { it.localizedMessage ?: "Failed to regenerate Care Code" }
            )
        }
    }

    fun requestCaregiverLink(inviteCode: String, relation: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.requestCaregiverLink(inviteCode, relation)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Request sent! Ask your family member to approve your access in their Privacy Controls." },
                onFailure = { it.localizedMessage ?: "Could not link Care Code." }
            )
        }
    }

    fun approveCaregiver(link: CaregiverLink) {
        updatePermissions(
            link = link,
            status = "APPROVED",
            canViewSchedule = true,
            canViewDoseStatus = true,
            canReceiveMissedAlerts = true,
            canEditReminders = false
        )
    }

    fun revokeCaregiver(link: CaregiverLink) {
        updatePermissions(
            link = link,
            status = "REVOKED",
            canViewSchedule = false,
            canViewDoseStatus = false,
            canReceiveMissedAlerts = false,
            canEditReminders = false
        )
    }

    fun updatePermissions(
        link: CaregiverLink,
        status: String,
        canViewSchedule: Boolean,
        canViewDoseStatus: Boolean,
        canReceiveMissedAlerts: Boolean,
        canEditReminders: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateCaregiverPermissions(
                link = link,
                status = status,
                canViewSchedule = canViewSchedule,
                canViewDoseStatus = canViewDoseStatus,
                canReceiveMissedAlerts = canReceiveMissedAlerts,
                canEditReminders = canEditReminders
            )
            _isBusy.value = false
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage
                    ?: "Failed to update caregiver permissions."
            }
        }
    }

    fun removeCaregiver(link: CaregiverLink) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.removeCaregiverLink(link)
            _isBusy.value = false
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to remove caregiver."
            }
        }
    }

    fun respondToReminderRequest(
        request: ReminderChangeRequest,
        approve: Boolean,
        onApprovedImportLocal: (ReminderChangeRequest) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.respondToReminderRequest(request, approve)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    if (approve) {
                        onApprovedImportLocal(request)
                    } else {
                        _actionMessage.value = "Declined proposal for ${request.medicineName}."
                    }
                },
                onFailure = {
                    _actionMessage.value = it.localizedMessage ?: "Failed to respond to proposal."
                }
            )
        }
    }

    fun submitReminderProposal(
        patientUid: String,
        actionType: String,
        targetMedicineId: String,
        medicineName: String,
        dosage: String,
        mealTiming: String,
        slotKeys: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitReminderProposal(
                patientUid = patientUid,
                actionType = actionType,
                targetMedicineId = targetMedicineId,
                medicineName = medicineName,
                dosage = dosage,
                mealTiming = mealTiming,
                slotKeys = slotKeys,
                notes = notes
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Sent proposal to primary user for consent approval." },
                onFailure = { it.localizedMessage ?: "Failed to send proposal." }
            )
        }
    }

    fun saveDirectConsentedMedicine(
        patientUid: String,
        existingMed: SharedMedicine?,
        name: String,
        dosage: String,
        mealTiming: String,
        slotKeys: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.caregiverDirectSaveMedicine(
                patientUid = patientUid,
                existingMed = existingMed,
                name = name,
                dosage = dosage,
                mealTiming = mealTiming,
                slotKeys = slotKeys,
                notes = notes
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Saved reminder directly with primary user consent." },
                onFailure = { it.localizedMessage ?: "Unable to update reminder." }
            )
        }
    }

    fun acknowledgeMissedAlert(alert: MissedDoseAlert) {
        viewModelScope.launch {
            val res = repository.acknowledgeMissedAlert(alert)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to acknowledge alert."
            }
        }
    }

    private fun <T> Flow<T>.toPortalState(fallbackError: String): StateFlow<PortalUiState<T>> {
        return map<T, PortalUiState<T>> { PortalUiState.Success(it) }
            .catch { error ->
                emit(PortalUiState.Error(unwrapFirestoreMessage(error, fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = PortalUiState.Loading
            )
    }

    private fun unwrapFirestoreMessage(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        return rootError.message ?: fallback
    }
}
