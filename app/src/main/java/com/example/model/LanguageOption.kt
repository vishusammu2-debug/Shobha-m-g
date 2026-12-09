package com.example.model

import java.util.Locale

data class LanguageOption(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val greeting: String,
    val samplePrompt: String,
) {
    fun toLocale(): Locale = Locale.forLanguageTag(code)

    companion object {
        // 17 supported languages with full Kannada support
        val ALL_17: List<LanguageOption> = listOf(
            LanguageOption(
                code = "en-IN",
                englishName = "English",
                nativeName = "English",
                greeting = "Hello! I am Aetheron AI. How may I assist you?",
                samplePrompt = "Summarize today's priorities concisely."
            ),
            LanguageOption(
                code = "kn-IN",
                englishName = "Kannada",
                nativeName = "ಕನ್ನಡ",
                greeting = "ನಮಸ್ಕಾರ! ನಾನು ಎಥೆರಾನ್ AI. ನಿಮಗೆ ಹೇಗೆ ಸಹಾಯ ಮಾಡಲಿ?",
                samplePrompt = "ಕರ್ನಾಟಕದ ಪ್ರಮುಖ ತಂತ್ರಜ್ಞಾನ ನಗರಗಳ ಬಗ್ಗೆ ತಿಳಿಸಿ."
            ),
            LanguageOption(
                code = "hi-IN",
                englishName = "Hindi",
                nativeName = "हिन्दी",
                greeting = "नमस्ते! मैं एथेरॉन AI हूँ। आज मैं आपकी क्या सहायता कर सकता हूँ?",
                samplePrompt = "आज की उत्पादकता बढ़ाने के 3 सुझाव दें।"
            ),
            LanguageOption(
                code = "ta-IN",
                englishName = "Tamil",
                nativeName = "தமிழ்",
                greeting = "வணக்கம்! நான் எதெரான் AI. உங்களுக்கு எப்படி உதவட்டும்?",
                samplePrompt = "செயற்கை நுண்ணறிவு பற்றி சுருக்கமாக விளக்குங்கள்."
            ),
            LanguageOption(
                code = "te-IN",
                englishName = "Telugu",
                nativeName = "తెలుగు",
                greeting = "నమస్కారం! నేను ఎథెరాన్ AI. మీకు ఎలా సహాయం చేయగలను?",
                samplePrompt = "రోజువారీ పనులను సులభంగా నిర్వహించే చిట్కాలు చెప్పండి."
            ),
            LanguageOption(
                code = "ml-IN",
                englishName = "Malayalam",
                nativeName = "മലയാളം",
                greeting = "നമസ്കാരം! ഞാൻ എതറോൺ AI ആണ്. എങ്ങനെ സഹായിക്കാം?",
                samplePrompt = "ഇന്നത്തെ പ്രധാന വാർത്താ ആശയങ്ങൾ ചുരുക്കി പറയൂ."
            ),
            LanguageOption(
                code = "mr-IN",
                englishName = "Marathi",
                nativeName = "मराठी",
                greeting = "नमस्कार! मी एथेरॉन AI आहे. मी तुम्हाला कशी मदत करू?",
                samplePrompt = "वेळेचे नियोजन कसे करावे ते थोडक्यात सांगा."
            ),
            LanguageOption(
                code = "bn-IN",
                englishName = "Bengali",
                nativeName = "বাংলা",
                greeting = "নমস্কার! আমি এথেরন AI। কীভাবে সাহায্য করতে পারি?",
                samplePrompt = "কাজের গতি বাড়ানোর তিনটি উপায় বলো।"
            ),
            LanguageOption(
                code = "gu-IN",
                englishName = "Gujarati",
                nativeName = "ગુજરાતી",
                greeting = "નમસ્તે! હું એથેરોન AI છું. હું તમને કેવી રીતે મદદ કરી શકું?",
                samplePrompt = "દૈનિક આયોજન માટે શ્રેષ્ઠ રીત જણાવો."
            ),
            LanguageOption(
                code = "pa-IN",
                englishName = "Punjabi",
                nativeName = "ਪੰਜਾਬੀ",
                greeting = "ਸਤ ਸ੍ਰੀ ਅਕਾਲ! ਮੈਂ ਐਥੇਰੋਨ AI ਹਾਂ। ਕਿਵੇਂ ਮਦਦ ਕਰਾਂ?",
                samplePrompt = "ਅੱਜ ਦੇ ਕੰਮਾਂ ਦੀ ਯੋਜਨਾ ਬਣਾਉਣ ਵਿੱਚ ਮਦਦ ਕਰੋ।"
            ),
            LanguageOption(
                code = "ur-IN",
                englishName = "Urdu",
                nativeName = "اردو",
                greeting = "السلام علیکم! میں ایتھیرون AI ہوں۔ میں آپ کی کیا مدد کر سکتا ہوں؟",
                samplePrompt = "آج کے اہم کاموں کو منظم کرنے کے طریقے بتائیں۔"
            ),
            LanguageOption(
                code = "es-ES",
                englishName = "Spanish",
                nativeName = "Español",
                greeting = "¡Hola! Soy Aetheron AI. ¿En qué puedo ayudarte hoy?",
                samplePrompt = "Resume las ideas clave para organizar mi día."
            ),
            LanguageOption(
                code = "fr-FR",
                englishName = "French",
                nativeName = "Français",
                greeting = "Bonjour ! Je suis Aetheron AI. Comment puis-je vous aider ?",
                samplePrompt = "Donne-moi trois conseils pour rester concentré."
            ),
            LanguageOption(
                code = "de-DE",
                englishName = "German",
                nativeName = "Deutsch",
                greeting = "Hallo! Ich bin Aetheron AI. Wie kann ich Ihnen helfen?",
                samplePrompt = "Gib mir eine kurze Zusammenfassung zu produktivem Arbeiten."
            ),
            LanguageOption(
                code = "ja-JP",
                englishName = "Japanese",
                nativeName = "日本語",
                greeting = "こんにちは！Aetheron AIです。どのようなご用件でしょうか？",
                samplePrompt = "今日のタスクを効率よく進めるコツを教えてください。"
            ),
            LanguageOption(
                code = "ko-KR",
                englishName = "Korean",
                nativeName = "한국어",
                greeting = "안녕하세요! Aetheron AI입니다. 무엇을 도와드릴까요?",
                samplePrompt = "오늘 일정을 효율적으로 정리하는 방법을 알려주세요."
            ),
            LanguageOption(
                code = "ar-SA",
                englishName = "Arabic",
                nativeName = "العربية",
                greeting = "مرحبًا! أنا Aetheron AI. كيف يمكنني مساعدتك اليوم؟",
                samplePrompt = "اقترح خطة سريعة لتنظيم مهام اليوم."
            ),
        )

        fun fromCode(code: String): LanguageOption =
            ALL_17.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ALL_17.first()
    }
}
