package com.example.localization

enum class TimeSlot(
    val key: String,
    val defaultHour: Int,
    val defaultMinute: Int
) {
    MORNING("MORNING", 8, 0),
    AFTERNOON("AFTERNOON", 13, 0),
    EVENING("EVENING", 18, 0),
    BEDTIME("BEDTIME", 21, 30);

    companion object {
        fun fromKey(key: String): TimeSlot =
            entries.firstOrNull { it.key == key } ?: MORNING
    }
}

enum class MealTiming(val key: String) {
    BEFORE_FOOD("BEFORE_FOOD"),
    AFTER_FOOD("AFTER_FOOD"),
    WITH_FOOD("WITH_FOOD"),
    ANYTIME("ANYTIME");

    companion object {
        fun fromKey(key: String): MealTiming =
            entries.firstOrNull { it.key == key } ?: AFTER_FOOD
    }
}

data class LocalizedStrings(
    val tabToday: String,
    val tabVoices: String,
    val tabVitals: String,
    val tabMedicines: String,
    val greetingTitle: String,
    val offlineReadyBadge: String,
    val nextDoseLabel: String,
    val allDoneToday: String,
    val markTaken: String,
    val takenLabel: String,
    val testAlarm: String,
    val addMedicine: String,
    val scanPrescription: String,
    val morning: String,
    val afternoon: String,
    val evening: String,
    val bedtime: String,
    val beforeFood: String,
    val afterFood: String,
    val withFood: String,
    val anytime: String,
    val familyVoicesTitle: String,
    val recordVoiceCta: String,
    val stopRecordingCta: String,
    val testLanguageVoiceTitle: String,
    val vitalsTitle: String,
    val logBpTitle: String,
    val logSugarTitle: String,
    val saveReading: String,
    val medicinesTitle: String,
    val languageLabel: String,
    val largeTextLabel: String,
    val alarmBannerTitle: String,
    val iTookIt: String,
    val dismissAlarm: String,
    val reminderSpokenTemplate: (medName: String, dosage: String, mealCue: String) -> String
) {
    fun slotLabel(slot: TimeSlot): String = when (slot) {
        TimeSlot.MORNING -> morning
        TimeSlot.AFTERNOON -> afternoon
        TimeSlot.EVENING -> evening
        TimeSlot.BEDTIME -> bedtime
    }

    fun mealLabel(meal: MealTiming): String = when (meal) {
        MealTiming.BEFORE_FOOD -> beforeFood
        MealTiming.AFTER_FOOD -> afterFood
        MealTiming.WITH_FOOD -> withFood
        MealTiming.ANYTIME -> anytime
    }
}

object StringsProvider {
    fun forLanguage(language: AppLanguage): LocalizedStrings = when (language) {
        AppLanguage.ENGLISH -> LocalizedStrings(
            tabToday = "Today",
            tabVoices = "Voices",
            tabVitals = "BP & Sugar",
            tabMedicines = "Medicines",
            greetingTitle = "Your Daily Care",
            offlineReadyBadge = "Offline Alarms Active",
            nextDoseLabel = "Up Next",
            allDoneToday = "All scheduled doses taken today!",
            markTaken = "Mark Taken",
            takenLabel = "Taken",
            testAlarm = "Hear Alert",
            addMedicine = "Add Medicine",
            scanPrescription = "Scan Rx",
            morning = "Morning",
            afternoon = "Afternoon",
            evening = "Evening",
            bedtime = "Bedtime",
            beforeFood = "Before Food",
            afterFood = "After Food",
            withFood = "With Food",
            anytime = "Anytime",
            familyVoicesTitle = "Family Voice Alarms",
            recordVoiceCta = "Hold or Tap to Record",
            stopRecordingCta = "Stop & Save Voice",
            testLanguageVoiceTitle = "Test Voice Language",
            vitalsTitle = "Daily BP & Sugar",
            logBpTitle = "Blood Pressure (mmHg)",
            logSugarTitle = "Blood Sugar (mg/dL)",
            saveReading = "Save Reading",
            medicinesTitle = "My Medicines",
            languageLabel = "Alert & App Language",
            largeTextLabel = "Extra Large Elder Text",
            alarmBannerTitle = "Time for Your Medicine",
            iTookIt = "I Took It",
            dismissAlarm = "Stop Sound",
            reminderSpokenTemplate = { med, dosage, meal ->
                "Please take your medicine now. $med, $dosage, $meal."
            }
        )

        AppLanguage.TELUGU -> LocalizedStrings(
            tabToday = "ఈరోజు",
            tabVoices = "గొంతు",
            tabVitals = "బీపీ / షుగర్",
            tabMedicines = "మందులు",
            greetingTitle = "మీ ఆరోగ్య సమయం",
            offlineReadyBadge = "ఆఫ్‌లైన్ అలారం సిద్ధం",
            nextDoseLabel = "తదుపరి మందు",
            allDoneToday = "ఈరోజు మందులన్నీ వేసుకున్నారు!",
            markTaken = "వేసుకున్నాను",
            takenLabel = "వేసుకున్నారు",
            testAlarm = "వినండి",
            addMedicine = "మందు చేర్చు",
            scanPrescription = "ప్రిస్క్రిప్షన్ స్కాన్",
            morning = "ఉదయం",
            afternoon = "మధ్యాహ్నం",
            evening = "సాయంత్రం",
            bedtime = "రాత్రి",
            beforeFood = "భోజనానికి ముందు",
            afterFood = "భోజనం తర్వాత",
            withFood = "భోజనంతో పాటు",
            anytime = "ఎప్పుడైనా",
            familyVoicesTitle = "కుటుంబ గొంతు అలారాలు",
            recordVoiceCta = "గొంతు రికార్డ్ చేయండి",
            stopRecordingCta = "ఆపి సేవ్ చేయండి",
            testLanguageVoiceTitle = "భాష వాయిస్ పరీక్ష",
            vitalsTitle = "రోజువారీ బీపీ & షుగర్",
            logBpTitle = "బ్లడ్ ప్రెషర్ (mmHg)",
            logSugarTitle = "బ్లడ్ షుగర్ (mg/dL)",
            saveReading = "నమోదు చేయండి",
            medicinesTitle = "నా మందులు",
            languageLabel = "యాప్ & అలారం భాష",
            largeTextLabel = "పెద్ద అక్షరాలు",
            alarmBannerTitle = "మందు వేసుకునే సమయం",
            iTookIt = "వేసుకున్నాను",
            dismissAlarm = "ఆపండి",
            reminderSpokenTemplate = { med, dosage, meal ->
                "దయచేసి ఇప్పుడు మీ మందు వేసుకోండి. $med, $dosage, $meal."
            }
        )

        AppLanguage.TAMIL -> LocalizedStrings(
            tabToday = "இன்று",
            tabVoices = "குரல்",
            tabVitals = "BP / சர்க்கரை",
            tabMedicines = "மருந்துகள்",
            greetingTitle = "தினசரி பராமரிப்பு",
            offlineReadyBadge = "ஆஃப்லைன் அலாரம் தயார்",
            nextDoseLabel = "அடுத்த மருந்து",
            allDoneToday = "இன்றைய மருந்துகள் அனைத்தும் எடுக்கப்பட்டது!",
            markTaken = "எடுத்தேன்",
            takenLabel = "எடுக்கப்பட்டது",
            testAlarm = "கேட்கவும்",
            addMedicine = "மருந்து சேர்",
            scanPrescription = "சீட்டு ஸ்கேன்",
            morning = "காலை",
            afternoon = "மதியம்",
            evening = "மாலை",
            bedtime = "இரவு",
            beforeFood = "உணவுக்கு முன்",
            afterFood = "உணவுக்கு பின்",
            withFood = "உணவுடன்",
            anytime = "எப்போதும்",
            familyVoicesTitle = "குடும்ப குரல் அலாரம்",
            recordVoiceCta = "குரலை பதிவு செய்",
            stopRecordingCta = "நிறுத்தி சேமி",
            testLanguageVoiceTitle = "மொழி குரல் சோதனை",
            vitalsTitle = "தினசரி BP & சர்க்கரை",
            logBpTitle = "ரத்த அழுத்தம் (mmHg)",
            logSugarTitle = "ரத்த சர்க்கரை (mg/dL)",
            saveReading = "பதிவு செய்",
            medicinesTitle = "என் மருந்துகள்",
            languageLabel = "மொழி தேர்வு",
            largeTextLabel = "பெரிய எழுத்துகள்",
            alarmBannerTitle = "மருந்து எடுக்கும் நேரம்",
            iTookIt = "எடுத்துவிட்டேன்",
            dismissAlarm = "நிறுத்து",
            reminderSpokenTemplate = { med, dosage, meal ->
                "தயவுசெய்து இப்போது உங்கள் மருந்தை எடுத்துக்கொள்ளுங்கள். $med, $dosage, $meal."
            }
        )

        AppLanguage.KANNADA -> LocalizedStrings(
            tabToday = "ಇಂದು",
            tabVoices = "ಧ್ವನಿ",
            tabVitals = "ಬಿಪಿ / ಶುಗರ್",
            tabMedicines = "ಔಷಧಿಗಳು",
            greetingTitle = "ದೈನಂದಿನ ಆರೈಕೆ",
            offlineReadyBadge = "ಆಫ್‌ಲೈನ್ ಅಲಾರಾಂ ಸಿದ್ಧ",
            nextDoseLabel = "ಮುಂದಿನ ಔಷಧಿ",
            allDoneToday = "ಇಂದಿನ ಎಲ್ಲಾ ಔಷಧಿಗಳನ್ನು ತೆಗೆದುಕೊಂಡಿದ್ದೀರಿ!",
            markTaken = "ತೆಗೆದುಕೊಂಡೆ",
            takenLabel = "ತೆಗೆದುಕೊಂಡಿದೆ",
            testAlarm = "ಕೇಳಿ",
            addMedicine = "ಔಷಧಿ ಸೇರಿಸಿ",
            scanPrescription = "ಪ್ರಿಸ್ಕ್ರಿಪ್ಷನ್ ಸ್ಕ್ಯಾನ್",
            morning = "ಬೆಳಿಗ್ಗೆ",
            afternoon = "ಮಧ್ಯಾಹ್ನ",
            evening = "ಸಂಜೆ",
            bedtime = "ರಾತ್ರಿ",
            beforeFood = "ಊಟಕ್ಕೆ ಮೊದಲು",
            afterFood = "ಊಟದ ನಂತರ",
            withFood = "ಊಟದ ಜೊತೆ",
            anytime = "ಯಾವಾಗಲಾದರೂ",
            familyVoicesTitle = "ಕುಟುಂಬ ಧ್ವನಿ ಅಲಾರಾಂ",
            recordVoiceCta = "ಧ್ವನಿ ರೆಕಾರ್ಡ್ ಮಾಡಿ",
            stopRecordingCta = "ನಿಲ್ಲಿಸಿ ಉಳಿಸಿ",
            testLanguageVoiceTitle = "ಭಾಷಾ ಧ್ವನಿ ಪರೀಕ್ಷೆ",
            vitalsTitle = "ದೈನಂದಿನ ಬಿಪಿ & ಶುಗರ್",
            logBpTitle = "ರಕ್ತದೊತ್ತಡ (mmHg)",
            logSugarTitle = "ರಕ್ತದ ಸಕ್ಕರೆ (mg/dL)",
            saveReading = "ಉಳಿಸಿ",
            medicinesTitle = "ನನ್ನ ಔಷಧಿಗಳು",
            languageLabel = "ಭಾಷೆ ಆಯ್ಕೆ",
            largeTextLabel = "ದೊಡ್ಡ ಅಕ್ಷರಗಳು",
            alarmBannerTitle = "ಔಷಧಿ ತೆಗೆದುಕೊಳ್ಳುವ ಸಮಯ",
            iTookIt = "ತೆಗೆದುಕೊಂಡೆ",
            dismissAlarm = "ನಿಲ್ಲಿಸಿ",
            reminderSpokenTemplate = { med, dosage, meal ->
                "ದಯವಿಟ್ಟು ಈಗ ನಿಮ್ಮ ಔಷಧಿಯನ್ನು ತೆಗೆದುಕೊಳ್ಳಿ. $med, $dosage, $meal."
            }
        )

        AppLanguage.HINDI -> LocalizedStrings(
            tabToday = "आज",
            tabVoices = "आवाज़",
            tabVitals = "BP / शुगर",
            tabMedicines = "दवाइयाँ",
            greetingTitle = "आपकी दैनिक देखभाल",
            offlineReadyBadge = "ऑफ़लाइन अलार्म चालू",
            nextDoseLabel = "अगली खुराक",
            allDoneToday = "आज की सभी दवाइयाँ ली जा चुकी हैं!",
            markTaken = "दवाई ली",
            takenLabel = "ली गई",
            testAlarm = "सुनें",
            addMedicine = "दवाई जोड़ें",
            scanPrescription = "पर्चा स्कैन",
            morning = "सुबह",
            afternoon = "दोपहर",
            evening = "शाम",
            bedtime = "रात",
            beforeFood = "खाने से पहले",
            afterFood = "खाने के बाद",
            withFood = "खाने के साथ",
            anytime = "किसी भी समय",
            familyVoicesTitle = "परिवार की आवाज़ अलार्म",
            recordVoiceCta = "आवाज़ रिकॉर्ड करें",
            stopRecordingCta = "रोकें और सेव करें",
            testLanguageVoiceTitle = "भाषा आवाज़ जाँच",
            vitalsTitle = "दैनिक BP और शुगर",
            logBpTitle = "ब्लड प्रेशर (mmHg)",
            logSugarTitle = "ब्लड शुगर (mg/dL)",
            saveReading = "दर्ज करें",
            medicinesTitle = "मेरी दवाइयाँ",
            languageLabel = "भाषा चुनें",
            largeTextLabel = "बड़े अक्षर",
            alarmBannerTitle = "दवाई लेने का समय",
            iTookIt = "मैंने ले ली",
            dismissAlarm = "बंद करें",
            reminderSpokenTemplate = { med, dosage, meal ->
                "कृपया अब अपनी दवाई लें। $med, $dosage, $meal।"
            }
        )
    }
}
