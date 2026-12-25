package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.localization.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "RxScannerRepo"

data class ScannedMedicineDraft(
    val name: String,
    val dosage: String,
    val mealTiming: String,
    val timeSlots: List<String>,
    val notes: String,
    val selected: Boolean = true
)

data class PrescriptionScanResult(
    val summary: String,
    val medicines: List<ScannedMedicineDraft>
)

class PrescriptionScannerRepository {

    private val prescriptionSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(
                description = "Short, warm plain-language summary of the prescription for an elderly patient or caregiver"
            ),
            "medicines" to Schema.array(
                description = "List of extracted medicines from the prescription",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Medicine name"),
                        "dosage" to Schema.string(description = "Strength and dose per intake, e.g. 500 mg, 1 tablet"),
                        "mealTiming" to Schema.enumeration(
                            values = listOf("BEFORE_FOOD", "AFTER_FOOD", "WITH_FOOD", "ANYTIME"),
                            description = "When to take relative to meals"
                        ),
                        "timeSlots" to Schema.array(
                            items = Schema.enumeration(
                                values = listOf("MORNING", "AFTERNOON", "EVENING", "BEDTIME")
                            ),
                            description = "Daily time slots for this medicine"
                        ),
                        "notes" to Schema.string(description = "Simple instruction or duration note")
                    ),
                    optionalProperties = listOf("notes")
                )
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = prescriptionSchema
            }
        )
    }

    suspend fun scanPrescription(
        context: Context,
        imageUri: Uri,
        language: AppLanguage
    ): PrescriptionScanResult {
        val bitmap = withContext(Dispatchers.IO) {
            loadScaledBitmap(context, imageUri)
        } ?: throw IllegalStateException("Could not read the selected prescription image.")

        val promptText = """
            Analyze this medical prescription image carefully.
            Extract every medicine name, dosage per intake, meal timing (BEFORE_FOOD, AFTER_FOOD, WITH_FOOD, or ANYTIME),
            and daily schedule slots (MORNING, AFTERNOON, EVENING, BEDTIME).
            Write the summary and short notes in simple, elder-friendly ${language.englishLabel} (${language.nativeLabel}).
            Keep medicine names clear and accurate in English letters so the senior can verify the pill strip.
            If a field is unclear on the prescription, make a safe, clear best estimate and mention verifying with the doctor in notes.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            model.generateContent(
                content {
                    image(bitmap)
                    text(promptText)
                }
            )
        }

        val rawJson = response.text
        if (rawJson.isNullOrBlank()) {
            throw IllegalStateException("Prescription scanner returned an empty response.")
        }

        return parsePrescriptionJson(rawJson)
    }

    private fun parsePrescriptionJson(jsonString: String): PrescriptionScanResult {
        val root = JSONObject(jsonString)
        val summary = root.optString("summary", "Prescription analyzed.")
        val arr = root.optJSONArray("medicines")
        val items = mutableListOf<ScannedMedicineDraft>()

        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isBlank()) continue
                val dosage = obj.optString("dosage", "1 tablet").ifBlank { "1 tablet" }
                val mealTiming = obj.optString("mealTiming", "AFTER_FOOD")
                val slotsJson = obj.optJSONArray("timeSlots")
                val slots = mutableListOf<String>()
                if (slotsJson != null) {
                    for (j in 0 until slotsJson.length()) {
                        val slot = slotsJson.optString(j)
                        if (slot.isNotBlank()) slots.add(slot)
                    }
                }
                if (slots.isEmpty()) slots.add("MORNING")
                val notes = obj.optString("notes", "")
                items.add(
                    ScannedMedicineDraft(
                        name = name,
                        dosage = dosage,
                        mealTiming = mealTiming,
                        timeSlots = slots.distinct(),
                        notes = notes
                    )
                )
            }
        }

        return PrescriptionScanResult(
            summary = summary,
            medicines = items
        )
    }

    private fun loadScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val maxDim = 1600
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode prescription bitmap", e)
            null
        }
    }
}
