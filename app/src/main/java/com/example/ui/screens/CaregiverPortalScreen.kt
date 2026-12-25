package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.CaregiverLink
import com.example.data.remote.MissedDoseAlert
import com.example.data.remote.ReminderChangeRequest
import com.example.data.remote.SharedDoseStatus
import com.example.data.remote.SharedMedicine
import com.example.data.remote.UserProfile
import com.example.localization.MealTiming
import com.example.localization.TimeSlot
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberCautionBg
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.RoseAlertBg
import com.example.ui.theme.SageSuccess
import com.example.ui.theme.SageSuccessBg
import com.example.ui.viewmodel.PortalUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaregiverPortalScreen(
    profileState: PortalUiState<UserProfile?>,
    myCaregiversState: PortalUiState<List<CaregiverLink>>,
    patientsICareForState: PortalUiState<List<CaregiverLink>>,
    incomingRequestsState: PortalUiState<List<ReminderChangeRequest>>,
    selectedPatientLink: CaregiverLink?,
    remoteMedicinesState: PortalUiState<List<SharedMedicine>>,
    remoteDoseStatusState: PortalUiState<List<SharedDoseStatus>>,
    remoteMissedAlertsState: PortalUiState<List<MissedDoseAlert>>,
    mySubmittedRequestsState: PortalUiState<List<ReminderChangeRequest>>,
    isBusy: Boolean,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    onRegenerateCareCode: (String?) -> Unit,
    onRequestLink: (code: String, relation: String) -> Unit,
    onApproveCaregiver: (CaregiverLink) -> Unit,
    onRevokeCaregiver: (CaregiverLink) -> Unit,
    onUpdatePrivacy: (CaregiverLink, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onRemoveCaregiver: (CaregiverLink) -> Unit,
    onRespondProposal: (ReminderChangeRequest, Boolean) -> Unit,
    onSelectPatient: (String) -> Unit,
    onAcknowledgeAlert: (MissedDoseAlert) -> Unit,
    onSubmitProposal: (patientUid: String, actionType: String, targetMedId: String, name: String, dosage: String, meal: String, slots: String, notes: String) -> Unit,
    onDirectSaveMedicine: (patientUid: String, existing: SharedMedicine?, name: String, dosage: String, meal: String, slots: String, notes: String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var portalMode by remember { mutableIntStateOf(0) } // 0 = My Care Team & Privacy, 1 = Family I Care For
    var inviteCodeInput by remember { mutableStateOf("") }
    var relationInput by remember { mutableStateOf("Daughter") }

    var showCaregiverMedDialog by remember { mutableStateOf(false) }
    var editingRemoteMed by remember { mutableStateOf<SharedMedicine?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Caregiver Portal", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Securely share schedules, missed-dose alerts & consented reminder updates.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = portalMode == 0,
                        onClick = { portalMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Privacy & Care Team")
                    }
                    SegmentedButton(
                        selected = portalMode == 1,
                        onClick = { portalMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Family I Care For")
                    }
                }
            }

            if (actionMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(actionMessage, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onClearMessage) { Text("OK") }
                        }
                    }
                }
            }

            if (portalMode == 0) {
                // --- MODE 0: PRIMARY USER'S PRIVACY CONTROLS & CARE TEAM ---
                item {
                    val profile = (profileState as? PortalUiState.Success)?.data
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                Text(
                                    "Your Private Care Code",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Text(
                                text = "Share this code only with trusted family. Every request still requires your explicit approval and privacy toggles.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            )
                            Text(
                                text = profile?.careCode ?: "Generating...",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        profile?.careCode?.let { clipboard.setText(AnnotatedString(it)) }
                                    },
                                    enabled = profile?.careCode != null,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                                ) {
                                    Text("Copy Code")
                                }
                                OutlinedButton(
                                    onClick = { onRegenerateCareCode(profile?.careCode) },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                    Text("New Code")
                                }
                            }
                        }
                    }
                }

                // Incoming Reminder Change Proposals
                val pendingProposals = (incomingRequestsState as? PortalUiState.Success)?.data
                    ?.filter { it.status == "PENDING" }.orEmpty()
                if (pendingProposals.isNotEmpty()) {
                    item {
                        Text("Consent Requests for Reminders", style = MaterialTheme.typography.titleLarge)
                    }
                    items(pendingProposals, key = { it.id }) { proposal ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "${proposal.caregiverName} proposes ${proposal.actionType.lowercase()}: ${proposal.medicineName}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text("${proposal.dosage} • ${proposal.slotKeys}", style = MaterialTheme.typography.bodyLarge)
                                if (proposal.notes.isNotBlank()) {
                                    Text(proposal.notes, style = MaterialTheme.typography.bodyMedium)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { onRespondProposal(proposal, true) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Approve") }
                                    OutlinedButton(
                                        onClick = { onRespondProposal(proposal, false) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Decline") }
                                }
                            }
                        }
                    }
                }

                // Caregiver Links & Granular Privacy Toggles
                item {
                    Text("Caregivers & Privacy Controls", style = MaterialTheme.typography.titleLarge)
                }

                when (myCaregiversState) {
                    PortalUiState.Loading -> item { CircularProgressIndicator() }
                    is PortalUiState.Error -> item {
                        Text(myCaregiversState.message, color = MaterialTheme.colorScheme.error)
                    }
                    is PortalUiState.Success -> {
                        val links = myCaregiversState.data
                        if (links.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Text(
                                        "No caregivers linked yet. Share your Care Code above with a family member.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        } else {
                            items(links, key = { it.id }) { link ->
                                CaregiverPrivacyCard(
                                    link = link,
                                    onApprove = { onApproveCaregiver(link) },
                                    onRevoke = { onRevokeCaregiver(link) },
                                    onRemove = { onRemoveCaregiver(link) },
                                    onUpdatePrivacy = { vSched, vDose, vAlerts, vEdit ->
                                        onUpdatePrivacy(link, vSched, vDose, vAlerts, vEdit)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                // --- MODE 1: FAMILY I CARE FOR (DESIGNATED CAREGIVER VIEW) ---
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Link a Family Member", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(
                                value = inviteCodeInput,
                                onValueChange = { inviteCodeInput = it.uppercase().take(16) },
                                label = { Text("Enter 8-Character Care Code") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("care_code_input")
                            )
                            OutlinedTextField(
                                value = relationInput,
                                onValueChange = { relationInput = it.take(40) },
                                label = { Text("Your Relation (e.g. Daughter, Son, Nurse)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onRequestLink(inviteCodeInput, relationInput)
                                    inviteCodeInput = ""
                                },
                                enabled = inviteCodeInput.trim().length >= 6 && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("request_care_link_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Request Caregiver Access")
                            }
                        }
                    }
                }

                when (patientsICareForState) {
                    PortalUiState.Loading -> item { CircularProgressIndicator() }
                    is PortalUiState.Error -> item {
                        Text(patientsICareForState.message, color = MaterialTheme.colorScheme.error)
                    }
                    is PortalUiState.Success -> {
                        val allLinks = patientsICareForState.data
                        val approved = allLinks.filter { it.status == "APPROVED" }
                        val pending = allLinks.filter { it.status == "PENDING" }

                        if (pending.isNotEmpty()) {
                            item {
                                Surface(shape = RoundedCornerShape(16.dp), color = AmberCautionBg) {
                                    Text(
                                        text = "Pending Approval: Waiting for ${pending.joinToString { it.patientName }} to accept your request.",
                                        color = AmberCaution,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        if (approved.isNotEmpty()) {
                            item {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    approved.forEach { link ->
                                        FilterChip(
                                            selected = selectedPatientLink?.patientUid == link.patientUid,
                                            onClick = { onSelectPatient(link.patientUid) },
                                            label = { Text(link.patientName) }
                                        )
                                    }
                                }
                            }
                        } else if (pending.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Text(
                                        "No linked family members yet. Enter their Care Code above to monitor their schedule.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Selected Patient Portal View
                if (selectedPatientLink != null && selectedPatientLink.status == "APPROVED") {
                    // Missed Dose Alerts
                    val alerts = (remoteMissedAlertsState as? PortalUiState.Success)?.data.orEmpty()
                    val openAlerts = alerts.filter { it.status == "OPEN" }
                    if (selectedPatientLink.canReceiveMissedAlerts && openAlerts.isNotEmpty()) {
                        item {
                            Text("Missed Dose Alerts", style = MaterialTheme.typography.titleLarge, color = RoseAlert)
                        }
                        items(openAlerts, key = { it.id }) { alert ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = RoseAlertBg)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = RoseAlert)
                                            Text(
                                                "${alert.medicineName} (${alert.dosage})",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = RoseAlert
                                            )
                                        }
                                        Text(
                                            "Missed ${alert.slotKey} dose at ${alert.scheduledTimeText} on ${alert.dateKey}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = RoseAlert
                                        )
                                    }
                                    Button(
                                        onClick = { onAcknowledgeAlert(alert) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RoseAlert)
                                    ) {
                                        Text("Acknowledge")
                                    }
                                }
                            }
                        }
                    }

                    // Remote Schedule Header + Add/Propose Button
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${selectedPatientLink.patientName}'s Schedule",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    editingRemoteMed = null
                                    showCaregiverMedDialog = true
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text(if (selectedPatientLink.canEditReminders) "Add Reminder" else "Propose")
                            }
                        }
                    }

                    if (!selectedPatientLink.canViewSchedule) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null)
                                    Text(
                                        "${selectedPatientLink.patientName} has paused schedule sharing in their Privacy Controls.",
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        }
                    } else {
                        val meds = (remoteMedicinesState as? PortalUiState.Success)?.data.orEmpty()
                        val takenStatuses = (remoteDoseStatusState as? PortalUiState.Success)?.data.orEmpty()
                        if (meds.isEmpty()) {
                            item {
                                Text("No shared medicines yet.", style = MaterialTheme.typography.bodyLarge)
                            }
                        } else {
                            items(meds, key = { it.id }) { med ->
                                val takenTodaySlots = takenStatuses
                                    .filter { it.medicineName.equals(med.name, ignoreCase = true) }
                                    .map { it.slotKey }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(med.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${med.dosage} • ${med.slotKeys} • ${med.mealTiming.replace("_", " ")}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (selectedPatientLink.canViewDoseStatus && takenTodaySlots.isNotEmpty()) {
                                                Surface(shape = RoundedCornerShape(50), color = SageSuccessBg) {
                                                    Text(
                                                        "Taken today: ${takenTodaySlots.joinToString(", ")}",
                                                        color = SageSuccess,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(onClick = {
                                            editingRemoteMed = med
                                            showCaregiverMedDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit or propose adjustment")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Caregiver's Submitted Proposals
                    val submitted = (mySubmittedRequestsState as? PortalUiState.Success)?.data.orEmpty()
                    if (submitted.isNotEmpty()) {
                        item {
                            Text("Your Sent Proposals", style = MaterialTheme.typography.titleMedium)
                        }
                        items(submitted, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${req.medicineName} (${req.dosage})", style = MaterialTheme.typography.bodyMedium)
                                    Text(req.status, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showCaregiverMedDialog && selectedPatientLink != null) {
        CaregiverReminderDialog(
            patientName = selectedPatientLink.patientName,
            hasDirectConsent = selectedPatientLink.canEditReminders,
            existingMedicine = editingRemoteMed,
            onDismiss = { showCaregiverMedDialog = false },
            onConfirm = { name, dosage, meal, slots, notes ->
                showCaregiverMedDialog = false
                if (selectedPatientLink.canEditReminders) {
                    onDirectSaveMedicine(
                        selectedPatientLink.patientUid,
                        editingRemoteMed,
                        name,
                        dosage,
                        meal,
                        slots,
                        notes
                    )
                } else {
                    onSubmitProposal(
                        selectedPatientLink.patientUid,
                        if (editingRemoteMed == null) "ADD" else "UPDATE",
                        editingRemoteMed?.id.orEmpty(),
                        name,
                        dosage,
                        meal,
                        slots,
                        notes
                    )
                }
            }
        )
    }
}

@Composable
private fun CaregiverPrivacyCard(
    link: CaregiverLink,
    onApprove: () -> Unit,
    onRevoke: () -> Unit,
    onRemove: () -> Unit,
    onUpdatePrivacy: (Boolean, Boolean, Boolean, Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(link.caregiverName, style = MaterialTheme.typography.titleLarge)
                    Text("${link.relation} • Status: ${link.status}", style = MaterialTheme.typography.bodyMedium)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when (link.status) {
                        "APPROVED" -> SageSuccessBg
                        "PENDING" -> AmberCautionBg
                        else -> RoseAlertBg
                    }
                ) {
                    Text(
                        text = link.status,
                        color = when (link.status) {
                            "APPROVED" -> SageSuccess
                            "PENDING" -> AmberCaution
                            else -> RoseAlert
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (link.status == "PENDING") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onApprove, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text("Approve")
                    }
                    OutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Decline")
                    }
                }
            } else if (link.status == "APPROVED") {
                PrivacyToggleRow(
                    label = "Share Medication Schedule",
                    checked = link.canViewSchedule,
                    onCheckedChange = { v ->
                        onUpdatePrivacy(v, link.canViewDoseStatus, link.canReceiveMissedAlerts, link.canEditReminders)
                    }
                )
                PrivacyToggleRow(
                    label = "Share Taken / Missed Status",
                    checked = link.canViewDoseStatus,
                    onCheckedChange = { v ->
                        onUpdatePrivacy(link.canViewSchedule, v, link.canReceiveMissedAlerts, link.canEditReminders)
                    }
                )
                PrivacyToggleRow(
                    label = "Send Missed-Dose Alerts",
                    checked = link.canReceiveMissedAlerts,
                    onCheckedChange = { v ->
                        onUpdatePrivacy(link.canViewSchedule, link.canViewDoseStatus, v, link.canEditReminders)
                    }
                )
                PrivacyToggleRow(
                    label = "Consent: Allow Direct Reminder Edits",
                    checked = link.canEditReminders,
                    onCheckedChange = { v ->
                        onUpdatePrivacy(link.canViewSchedule, link.canViewDoseStatus, link.canReceiveMissedAlerts, v)
                    }
                )
                OutlinedButton(
                    onClick = onRevoke,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseAlert)
                ) {
                    Text("Revoke Caregiver Access")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onApprove, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Restore Access")
                    }
                    OutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaregiverReminderDialog(
    patientName: String,
    hasDirectConsent: Boolean,
    existingMedicine: SharedMedicine?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, dosage: String, meal: String, slots: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf(existingMedicine?.name ?: "") }
    var dosage by remember { mutableStateOf(existingMedicine?.dosage ?: "1 tablet") }
    var notes by remember { mutableStateOf(existingMedicine?.notes ?: "") }
    var meal by remember { mutableStateOf(existingMedicine?.mealTiming ?: MealTiming.AFTER_FOOD.key) }
    val slots = remember {
        mutableStateListOf<String>().apply {
            val initial = existingMedicine?.slotKeys?.split(",")?.filter { it.isNotBlank() }
                ?.ifEmpty { listOf("MORNING") } ?: listOf("MORNING")
            addAll(initial)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (hasDirectConsent) "Save Reminder for $patientName"
                else "Propose Reminder for $patientName"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (hasDirectConsent) "You have consent to save directly."
                    else "This will be sent to $patientName for approval.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Medicine Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage") },
                    singleLine = true
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimeSlot.entries.forEach { slot ->
                        val selected = slot.key in slots
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected && slots.size > 1) slots.remove(slot.key)
                                else if (!selected) slots.add(slot.key)
                            },
                            label = { Text(slot.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, dosage, meal, slots.joinToString(","), notes)
                    }
                },
                enabled = name.isNotBlank()
            ) {
                Text(if (hasDirectConsent) "Save" else "Send Proposal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
