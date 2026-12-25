package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.VitalReadingEntity
import com.example.localization.LocalizedStrings
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberCautionBg
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.RoseAlertBg
import com.example.ui.theme.SageSuccess
import com.example.ui.theme.SageSuccessBg
import com.example.ui.theme.WarmTerracotta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VitalsScreen(
    vitals: List<VitalReadingEntity>,
    strings: LocalizedStrings,
    onLogBp: (systolic: Int, diastolic: Int, pulse: Int?, notes: String) -> Unit,
    onLogSugar: (value: Int, context: String, notes: String) -> Unit,
    onDeleteVital: (Long) -> Unit
) {
    var systolicText by remember { mutableStateOf("120") }
    var diastolicText by remember { mutableStateOf("80") }
    var pulseText by remember { mutableStateOf("72") }

    var sugarText by remember { mutableStateOf("110") }
    var sugarContext by remember { mutableStateOf("FASTING") }

    val bpReadings = remember(vitals) { vitals.filter { it.type == "BP" }.take(14).reversed() }
    val sugarReadings = remember(vitals) { vitals.filter { it.type == "SUGAR" }.take(14).reversed() }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(strings.vitalsTitle, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Private on-device tracking for daily Blood Pressure & Blood Sugar.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // Log Blood Pressure Card
            item {
                val sys = systolicText.toIntOrNull()
                val dia = diastolicText.toIntOrNull()
                val (bpLabel, bpBg, bpFg) = classifyBp(sys, dia)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(strings.logBpTitle, style = MaterialTheme.typography.titleLarge)
                            }
                            Surface(shape = RoundedCornerShape(50), color = bpBg) {
                                Text(
                                    text = bpLabel,
                                    color = bpFg,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = systolicText,
                                onValueChange = { systolicText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("Systolic") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bp_systolic_input")
                            )
                            OutlinedTextField(
                                value = diastolicText,
                                onValueChange = { diastolicText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("Diastolic") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bp_diastolic_input")
                            )
                            OutlinedTextField(
                                value = pulseText,
                                onValueChange = { pulseText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("Pulse") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        Button(
                            onClick = {
                                val s = systolicText.toIntOrNull() ?: return@Button
                                val d = diastolicText.toIntOrNull() ?: return@Button
                                val p = pulseText.toIntOrNull()
                                if (s in 50..280 && d in 30..180) {
                                    onLogBp(s, d, p, "")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_bp_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("${strings.saveReading} (BP)")
                        }
                    }
                }
            }

            // Log Blood Sugar Card
            item {
                val sugarVal = sugarText.toIntOrNull()
                val (sugarLabel, sugarBg, sugarFg) = classifySugar(sugarVal, sugarContext)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Bloodtype, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(strings.logSugarTitle, style = MaterialTheme.typography.titleLarge)
                            }
                            Surface(shape = RoundedCornerShape(50), color = sugarBg) {
                                Text(
                                    text = sugarLabel,
                                    color = sugarFg,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = sugarText,
                            onValueChange = { sugarText = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("Blood Sugar (mg/dL)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sugar_value_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("FASTING" to "Fasting", "AFTER_MEAL" to "After Meal", "RANDOM" to "Random")
                                .forEach { (key, label) ->
                                    FilterChip(
                                        selected = sugarContext == key,
                                        onClick = { sugarContext = key },
                                        label = { Text(label) }
                                    )
                                }
                        }

                        Button(
                            onClick = {
                                val v = sugarText.toIntOrNull() ?: return@Button
                                if (v in 30..600) {
                                    onLogSugar(v, sugarContext, "")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_sugar_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("${strings.saveReading} (Sugar)")
                        }
                    }
                }
            }

            // Trend Charts (BP & Sugar)
            if (bpReadings.size >= 2) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Blood Pressure Trend", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Teal: Systolic • Terracotta: Diastolic",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BpTrendChart(readings = bpReadings)
                        }
                    }
                }
            }

            if (sugarReadings.size >= 2) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Blood Sugar Trend (mg/dL)", style = MaterialTheme.typography.titleMedium)
                            SugarTrendChart(readings = sugarReadings)
                        }
                    }
                }
            }

            // History
            item {
                Text("Recent Readings", style = MaterialTheme.typography.titleLarge)
            }

            if (vitals.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "No BP or Sugar readings logged yet. Save your daily reading above to see trend charts.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(vitals, key = { it.id }) { item ->
                    val dateStr = remember(item.recordedAt) {
                        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(item.recordedAt))
                    }
                    val summary = if (item.type == "BP") {
                        "BP: ${item.systolic ?: 0}/${item.diastolic ?: 0} mmHg" +
                            (item.pulse?.let { " • Pulse $it" } ?: "")
                    } else {
                        "Sugar: ${item.sugarValue ?: 0} mg/dL (${item.sugarContext.replace("_", " ")})"
                    }
                    val (badgeText, badgeBg, badgeFg) = if (item.type == "BP") {
                        classifyBp(item.systolic, item.diastolic)
                    } else {
                        classifySugar(item.sugarValue, item.sugarContext)
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(summary, style = MaterialTheme.typography.titleMedium)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        dateStr,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                                        Text(
                                            text = badgeText,
                                            color = badgeFg,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onDeleteVital(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete reading")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun BpTrendChart(readings: List<VitalReadingEntity>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .padding(vertical = 8.dp)
    ) {
        val count = readings.size
        if (count < 2) return@Canvas
        val minVal = 50f
        val maxVal = 200f
        val stepX = size.width / (count - 1).coerceAtLeast(1)

        fun yFor(v: Int): Float {
            val norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
            return size.height - norm * size.height
        }

        // Reference line at 120 and 80
        drawLine(
            color = Color(0xFFD6CEC2),
            start = Offset(0f, yFor(120)),
            end = Offset(size.width, yFor(120)),
            strokeWidth = 2f
        )
        drawLine(
            color = Color(0xFFD6CEC2),
            start = Offset(0f, yFor(80)),
            end = Offset(size.width, yFor(80)),
            strokeWidth = 2f
        )

        val sysPath = Path()
        val diaPath = Path()

        readings.forEachIndexed { idx, r ->
            val x = idx * stepX
            val ySys = yFor(r.systolic ?: 120)
            val yDia = yFor(r.diastolic ?: 80)
            if (idx == 0) {
                sysPath.moveTo(x, ySys)
                diaPath.moveTo(x, yDia)
            } else {
                sysPath.lineTo(x, ySys)
                diaPath.lineTo(x, yDia)
            }
            drawCircle(color = DeepTeal, radius = 7f, center = Offset(x, ySys))
            drawCircle(color = WarmTerracotta, radius = 7f, center = Offset(x, yDia))
        }

        drawPath(sysPath, color = DeepTeal, style = Stroke(width = 6f, cap = StrokeCap.Round))
        drawPath(diaPath, color = WarmTerracotta, style = Stroke(width = 6f, cap = StrokeCap.Round))
    }
}

@Composable
private fun SugarTrendChart(readings: List<VitalReadingEntity>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(vertical = 8.dp)
    ) {
        val count = readings.size
        if (count < 2) return@Canvas
        val minVal = 60f
        val maxVal = 300f
        val stepX = size.width / (count - 1).coerceAtLeast(1)

        fun yFor(v: Int): Float {
            val norm = ((v - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
            return size.height - norm * size.height
        }

        drawLine(
            color = Color(0xFFD6CEC2),
            start = Offset(0f, yFor(140)),
            end = Offset(size.width, yFor(140)),
            strokeWidth = 2f
        )

        val path = Path()
        readings.forEachIndexed { idx, r ->
            val x = idx * stepX
            val y = yFor(r.sugarValue ?: 110)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color = DeepTeal, radius = 7f, center = Offset(x, y))
        }
        drawPath(path, color = DeepTeal, style = Stroke(width = 6f, cap = StrokeCap.Round))
    }
}

private fun classifyBp(sys: Int?, dia: Int?): Triple<String, Color, Color> {
    if (sys == null || dia == null) return Triple("Enter BP", AmberCautionBg, AmberCaution)
    return when {
        sys >= 140 || dia >= 90 -> Triple("High", RoseAlertBg, RoseAlert)
        sys >= 120 || dia >= 80 -> Triple("Elevated", AmberCautionBg, AmberCaution)
        else -> Triple("Normal", SageSuccessBg, SageSuccess)
    }
}

private fun classifySugar(value: Int?, context: String): Triple<String, Color, Color> {
    if (value == null) return Triple("Enter Sugar", AmberCautionBg, AmberCaution)
    return when {
        value < 70 -> Triple("Low", RoseAlertBg, RoseAlert)
        context == "FASTING" && value >= 126 -> Triple("High", RoseAlertBg, RoseAlert)
        context == "FASTING" && value >= 100 -> Triple("Borderline", AmberCautionBg, AmberCaution)
        context != "FASTING" && value >= 200 -> Triple("High", RoseAlertBg, RoseAlert)
        context != "FASTING" && value >= 140 -> Triple("Elevated", AmberCautionBg, AmberCaution)
        else -> Triple("Normal", SageSuccessBg, SageSuccess)
    }
}
