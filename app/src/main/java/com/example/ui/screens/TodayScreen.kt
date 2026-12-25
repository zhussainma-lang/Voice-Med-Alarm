package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DoseLogEntity
import com.example.data.local.MedicineEntity
import com.example.data.local.VoiceRecordingEntity
import com.example.data.remote.ReminderChangeRequest
import com.example.localization.AppLanguage
import com.example.localization.LocalizedStrings
import com.example.localization.MealTiming
import com.example.localization.TimeSlot
import com.example.ui.theme.SageSuccess
import com.example.ui.theme.SageSuccessBg
import java.util.Locale

data class ScheduledDoseItem(
    val medicine: MedicineEntity,
    val slot: TimeSlot,
    val hour: Int,
    val minute: Int,
    val isTaken: Boolean,
    val voiceLabel: String?
)

@Composable
fun TodayScreen(
    medicines: List<MedicineEntity>,
    todayLogs: List<DoseLogEntity>,
    voices: List<VoiceRecordingEntity>,
    pendingProposals: List<ReminderChangeRequest>,
    strings: LocalizedStrings,
    currentLanguage: AppLanguage,
    onCycleLanguage: () -> Unit,
    onToggleDose: (MedicineEntity, String, Boolean) -> Unit,
    onTestAlarm: (MedicineEntity, String) -> Unit,
    onAddMedicine: () -> Unit,
    onScanPrescription: () -> Unit,
    onRespondProposal: (ReminderChangeRequest, Boolean) -> Unit,
    onCheckMissedDoses: () -> Unit
) {
    val activeMedicines = medicines.filter { it.isActive }
    val voiceMap = voices.associateBy { it.id }

    val allDoses = TimeSlot.entries.flatMap { slot ->
        activeMedicines
            .filter { slot.key in it.activeSlots() }
            .map { med ->
                val (h, m) = med.timeForSlot(slot.key)
                val taken = todayLogs.any { it.medicineId == med.id && it.slotKey == slot.key }
                val voice = med.voiceRecordingId?.let { voiceMap[it] }
                ScheduledDoseItem(
                    medicine = med,
                    slot = slot,
                    hour = h,
                    minute = m,
                    isTaken = taken,
                    voiceLabel = voice?.let { "${it.speakerRelation}: ${it.title}" }
                )
            }
            .sortedWith(compareBy({ it.hour }, { it.minute }, { it.medicine.name }))
    }

    val takenCount = allDoses.count { it.isTaken }
    val totalCount = allDoses.size
    val nextDose = allDoses.firstOrNull { !it.isTaken }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header with instant multi-language pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_art),
                            contentDescription = "Medicin Remander logo",
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Medicin Remander",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.greetingTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = SageSuccessBg,
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = SageSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = strings.offlineReadyBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SageSuccess
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onCycleLanguage,
                        modifier = Modifier.testTag("language_cycle_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(currentLanguage.nativeLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Welcome Banner + Progress
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        Image(
                            painter = painterResource(id = R.drawable.img_family_voice_banner),
                            contentDescription = "Family voice medicine care banner",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (totalCount == 0) {
                                        "Add your first medicine or scan a prescription"
                                    } else if (takenCount == totalCount) {
                                        strings.allDoneToday
                                    } else {
                                        "$takenCount of $totalCount doses taken today"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (totalCount > 0) {
                                    Text(
                                        text = "${(takenCount * 100) / totalCount}%",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (totalCount > 0) {
                                LinearProgressIndicator(
                                    progress = { takenCount.toFloat() / totalCount.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                }
            }

            // Caregiver Consent Proposals Banner (when family member proposes a change)
            items(pendingProposals, key = { "proposal_${it.id}" }) { proposal ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Caregiver Proposal from ${proposal.caregiverName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "${proposal.actionType}: ${proposal.medicineName} (${proposal.dosage}) • ${proposal.slotKeys}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (proposal.notes.isNotBlank()) {
                            Text(proposal.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onRespondProposal(proposal, true) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Approve & Add")
                            }
                            OutlinedButton(
                                onClick = { onRespondProposal(proposal, false) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Decline")
                            }
                        }
                    }
                }
            }

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onAddMedicine,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("today_add_medicine_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(strings.addMedicine)
                    }
                    OutlinedButton(
                        onClick = onScanPrescription,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("today_scan_rx_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(strings.scanPrescription)
                    }
                }
            }

            // Next Dose Spotlight
            if (nextDose != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${strings.nextDoseLabel} • ${strings.slotLabel(nextDose.slot)} (${String.format(Locale.US, "%02d:%02d", nextDose.hour, nextDose.minute)})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            )
                            Text(
                                text = nextDose.medicine.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = "${nextDose.medicine.dosage} • ${strings.mealLabel(MealTiming.fromKey(nextDose.medicine.mealTiming))}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onToggleDose(nextDose.medicine, nextDose.slot.key, false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("spotlight_mark_taken_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                                    Text(strings.markTaken, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onTestAlarm(nextDose.medicine, nextDose.slot.key) },
                                    modifier = Modifier.height(54.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Default.VolumeUp, contentDescription = strings.testAlarm)
                                }
                            }
                        }
                    }
                }
            }

            // Grouped Schedule Cards
            if (allDoses.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                "No medicines scheduled yet",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                "Tap 'Add Medicine' or 'Scan Rx' above to build your offline voice reminder schedule.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(allDoses, key = { "${it.medicine.id}_${it.slot.key}" }) { dose ->
                    DoseScheduleCard(
                        dose = dose,
                        strings = strings,
                        onToggle = { onToggleDose(dose.medicine, dose.slot.key, dose.isTaken) },
                        onTestVoice = { onTestAlarm(dose.medicine, dose.slot.key) }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = onCheckMissedDoses,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("check_missed_doses_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Sync & Check Missed Doses with Caregivers")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun DoseScheduleCard(
    dose: ScheduledDoseItem,
    strings: LocalizedStrings,
    onToggle: () -> Unit,
    onTestVoice: () -> Unit
) {
    val timeText = String.format(Locale.US, "%02d:%02d", dose.hour, dose.minute)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dose.isTaken) SageSuccessBg else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${strings.slotLabel(dose.slot)} • $timeText",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = strings.mealLabel(MealTiming.fromKey(dose.medicine.mealTiming)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = dose.medicine.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = dose.medicine.dosage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (dose.voiceLabel != null) {
                    Text(
                        text = "Voice: ${dose.voiceLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggle,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dose.isTaken) SageSuccess else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = if (dose.isTaken) Icons.Default.Undo else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(if (dose.isTaken) "${strings.takenLabel} (Undo)" else strings.markTaken)
                }

                OutlinedButton(
                    onClick = onTestVoice,
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        Icons.Default.VolumeUp,
                        contentDescription = strings.testAlarm,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Text(strings.testAlarm)
                }
            }
        }
    }
}
