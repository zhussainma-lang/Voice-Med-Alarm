package com.example.localization

import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeLabel: String,
    val englishLabel: String,
    val ttsLocale: Locale
) {
    ENGLISH("en", "English", "English", Locale("en", "IN")),
    TELUGU("te", "తెలుగు", "Telugu", Locale("te", "IN")),
    TAMIL("ta", "தமிழ்", "Tamil", Locale("ta", "IN")),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada", Locale("kn", "IN")),
    HINDI("hi", "हिन्दी", "Hindi", Locale("hi", "IN"));

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}
