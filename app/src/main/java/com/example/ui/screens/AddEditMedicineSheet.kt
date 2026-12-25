package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.MedicineEntity
import com.example.data.local.VoiceRecordingEntity
import com.example.localization.AppLanguage
import com.example.localization.LocalizedStrings
import com.example.localization.MealTiming
import com.example.localization.TimeSlot
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditMedicineSheet(
    existingMedicine: MedicineEntity?,
    voices: List<VoiceRecordingEntity>,
    defaultLanguage: AppLanguage,
    strings: LocalizedStrings,
    onDismiss: () -> Unit,
    onSave: (MedicineEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf(existingMedicine?.name ?: "") }
    var dosage by remember { mutableStateOf(existingMedicine?.dosage ?: "1 tablet") }
    var notes by remember { mutableStateOf(existingMedicine?.notes ?: "") }
    var mealTiming by remember {
        mutableStateOf(MealTiming.fromKey(existingMedicine?.mealTiming ?: "AFTER_FOOD"))
    }
    var selectedLanguage by remember {
        mutableStateOf(AppLanguage.fromCode(existingMedicine?.languageCode ?: defaultLanguage.code))
    }
    var selectedVoiceId by remember { mutableStateOf(existingMedicine?.voiceRecordingId) }

    val selectedSlots = remember {
        mutableStateListOf<String>().apply {
            val initial = existingMedicine?.activeSlots()?.ifEmpty { listOf("MORNING") }
                ?: listOf("MORNING")
            addAll(initial)
        }
    }

    var morningHour by remember { mutableIntStateOf(existingMedicine?.morningHour ?: 8) }
    var morningMinute by remember { mutableIntStateOf(existingMedicine?.morningMinute ?: 0) }
    var afternoonHour by remember { mutableIntStateOf(existingMedicine?.afternoonHour ?: 13) }
    var afternoonMinute by remember { mutableIntStateOf(existingMedicine?.afternoonMinute ?: 0) }
    var eveningHour by remember { mutableIntStateOf(existingMedicine?.eveningHour ?: 18) }
    var eveningMinute by remember { mutableIntStateOf(existingMedicine?.eveningMinute ?: 0) }
    var bedtimeHour by remember { mutableIntStateOf(existingMedicine?.bedtimeHour ?: 21) }
    var bedtimeMinute by remember { mutableIntStateOf(existingMedicine?.bedtimeMinute ?: 30) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingMedicine == null) strings.addMedicine else "Edit Medicine",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Medicine Name (e.g. Metformin 500mg)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("medicine_name_input")
            )

            OutlinedTextField(
                value = dosage,
                onValueChange = { dosage = it },
                label = { Text("Dosage (e.g. 1 tablet, 5 ml)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("medicine_dosage_input")
            )

            Text("Daily Reminder Times", style = MaterialTheme.typography.titleMedium)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeSlot.entries.forEach { slot ->
                    val isSelected = slot.key in selectedSlots
                    val (h, m) = when (slot) {
                        TimeSlot.MORNING -> morningHour to morningMinute
                        TimeSlot.AFTERNOON -> afternoonHour to afternoonMinute
                        TimeSlot.EVENING -> eveningHour to eveningMinute
                        TimeSlot.BEDTIME -> bedtimeHour to bedtimeMinute
                    }
                    val formattedTime = String.format(Locale.US, "%02d:%02d", h, m)

                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (isSelected && selectedSlots.size > 1) {
                                selectedSlots.remove(slot.key)
                            } else if (!isSelected) {
                                selectedSlots.add(slot.key)
                            }
                        },
                        label = { Text("${strings.slotLabel(slot)} ($formattedTime)") },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null
                    )
                }
            }

            // Customize clock time for active slots
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectedSlots.forEach { slotKey ->
                    val slot = TimeSlot.fromKey(slotKey)
                    val (h, m) = when (slot) {
                        TimeSlot.MORNING -> morningHour to morningMinute
                        TimeSlot.AFTERNOON -> afternoonHour to afternoonMinute
                        TimeSlot.EVENING -> eveningHour to eveningMinute
                        TimeSlot.BEDTIME -> bedtimeHour to bedtimeMinute
                    }
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, pickedHour, pickedMin ->
                                    when (slot) {
                                        TimeSlot.MORNING -> {
                                            morningHour = pickedHour; morningMinute = pickedMin
                                        }
                                        TimeSlot.AFTERNOON -> {
                                            afternoonHour = pickedHour; afternoonMinute = pickedMin
                                        }
                                        TimeSlot.EVENING -> {
                                            eveningHour = pickedHour; eveningMinute = pickedMin
                                        }
                                        TimeSlot.BEDTIME -> {
                                            bedtimeHour = pickedHour; bedtimeMinute = pickedMin
                                        }
                                    }
                                },
                                h,
                                m,
                                false
                            ).show()
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(String.format(Locale.US, "%s: %02d:%02d", strings.slotLabel(slot), h, m))
                    }
                }
            }

            Text("Meal Instruction", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MealTiming.entries.forEach { timing ->
                    FilterChip(
                        selected = mealTiming == timing,
                        onClick = { mealTiming = timing },
                        label = { Text(strings.mealLabel(timing)) }
                    )
                }
            }

            Text("Custom Family Voice Alarm", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedVoiceId == null,
                    onClick = { selectedVoiceId = null },
                    label = { Text("Spoken Language Only") },
                    leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null) }
                )
                voices.forEach { voice ->
                    FilterChip(
                        selected = selectedVoiceId == voice.id,
                        onClick = { selectedVoiceId = voice.id },
                        label = { Text("${voice.speakerRelation}: ${voice.title}") }
                    )
                }
            }

            Text("Alert Language", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = selectedLanguage == lang,
                        onClick = { selectedLanguage = lang },
                        label = { Text(lang.nativeLabel) }
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Extra Notes (optional, e.g. with warm water)") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    val entity = (existingMedicine ?: MedicineEntity(name = name, dosage = dosage)).copy(
                        name = name.trim(),
                        dosage = dosage.trim().ifBlank { "1 tablet" },
                        mealTiming = mealTiming.key,
                        slotKeys = selectedSlots.joinToString(","),
                        morningHour = morningHour,
                        morningMinute = morningMinute,
                        afternoonHour = afternoonHour,
                        afternoonMinute = afternoonMinute,
                        eveningHour = eveningHour,
                        eveningMinute = eveningMinute,
                        bedtimeHour = bedtimeHour,
                        bedtimeMinute = bedtimeMinute,
                        voiceRecordingId = selectedVoiceId,
                        languageCode = selectedLanguage.code,
                        notes = notes.trim(),
                        isActive = true
                    )
                    onSave(entity)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("save_medicine_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Save Medicine & Set Offline Alarm", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
