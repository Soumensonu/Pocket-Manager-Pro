package com.example.domain

import android.content.Context
import com.example.data.ProfileMetadata
import com.example.data.UserAuthState
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ReminderLanguage(
    val code: String,
    val displayLabel: String,
    val nativeChipLabel: String
) {
    ENGLISH("en", "English", "English"),
    BENGALI("bn", "Bengali (বাংলা)", "বাংলা"),
    HINDI("hi", "Hindi (हिन्दी)", "हिन्दी"),
    ODIA("or", "Odia (ଓଡ଼ିଆ)", "ଓଡ଼ିଆ"),
    MALAYALAM("ml", "Malayalam (മലയാളം)", "മലയാളം"),
    TAMIL("ta", "Tamil (தமிழ்)", "தமிழ்"),
    KANNADA("kn", "Kannada (ಕನ್ನಡ)", "ಕನ್ನಡ"),
    TELUGU("te", "Telugu (తెలుగు)", "తెలుగు");

    companion object {
        fun fromCode(code: String?): ReminderLanguage {
            val normalized = code?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.code == normalized } ?: when (normalized) {
                "english" -> ENGLISH
                "bengali", "bangla" -> BENGALI
                "hindi" -> HINDI
                "odia", "oriya" -> ODIA
                "malayalam" -> MALAYALAM
                "tamil" -> TAMIL
                "kannada" -> KANNADA
                "telugu" -> TELUGU
                else -> ENGLISH
            }
        }
    }
}

enum class ReminderTemplateStyle(
    val key: String,
    val label: String,
    val shortLabel: String
) {
    PERSONAL("personal", "Friendly / Personal", "Personal"),
    BUSINESS("business", "Business / Shop Due", "Business / Shop"),
    URGENT("urgent", "Urgent / Final Reminder", "Urgent")
}

data class CustomReminderTemplate(
    val id: String,
    val name: String,
    val languageCode: String,
    val body: String
)

data class ResolvedSenderIdentity(
    val senderName: String,
    val isBusinessWorkspace: Boolean,
    val workspaceLabel: String
)

data class ReminderDraftContext(
    val recipientName: String,
    val phone: String,
    val amount: Double,
    val dueDate: String?,
    val purpose: String?,
    val isOverdue: Boolean = false,
    val isDueToday: Boolean = false,
    val isPayable: Boolean = false,
    val debtId: Int? = null,
    val splitGroupName: String? = null,
    val isSettled: Boolean = false,
    val settledAmount: Double = 0.0,
    val settledDate: String? = null
)

object ReminderTemplates {

    val SUPPORTED_PLACEHOLDERS = listOf(
        "{Recipient}",
        "{Sender}",
        "{Amount}",
        "{DueDate}",
        "{Purpose}"
    )

    val SUPPORTED_RECEIPT_PLACEHOLDERS = listOf(
        "{Recipient}",
        "{Sender}",
        "{SettledAmount}",
        "{SettledDate}",
        "{Purpose}"
    )

    private val BUSINESS_NAME_KEYWORDS = listOf(
        "shop", "store", "business", "mart", "traders", "enterprise",
        "agency", "clinic", "pharmacy", "medical", "hardware", "garments",
        "electronics", "kirana", "cafe", "restaurant", "studio", "office",
        "works", "services", "company", "pvt", "llp", "wholesale", "retail"
    )

    fun isBusinessWorkspace(profile: ProfileMetadata): Boolean =
        profile.isBusinessOrWorkWorkspace()

    fun resolveSenderIdentity(
        activeProfile: ProfileMetadata,
        userAuth: UserAuthState,
        settings: AppSettingsModel
    ): ResolvedSenderIdentity {
        val business = isBusinessWorkspace(activeProfile)
        val personalName = userAuth.userName.trim()
            .ifBlank { userAuth.googleDisplayName.trim() }
            .ifBlank { settings.profileName.trim() }
            .ifBlank { activeProfile.name.trim() }
            .ifBlank { "Pocket Manager" }

        if (!business) {
            return ResolvedSenderIdentity(
                senderName = personalName,
                isBusinessWorkspace = false,
                workspaceLabel = "Personal · $personalName"
            )
        }

        val workspaceName = activeProfile.name.trim()
        val genericBizName = workspaceName.equals("Business", ignoreCase = true) ||
            workspaceName.equals("Store", ignoreCase = true) ||
            workspaceName.equals("Shop", ignoreCase = true)
        val baseBusinessName = if (genericBizName && settings.profileName.isNotBlank() &&
            !settings.profileName.trim().equals(personalName, ignoreCase = true)
        ) {
            settings.profileName.trim()
        } else {
            workspaceName.ifBlank { settings.profileName.trim() }.ifBlank { personalName }
        }

        val subtitle = settings.businessSubtitle.trim()
        val fullSender = if (subtitle.isNotBlank()) {
            "$baseBusinessName ($subtitle)"
        } else {
            baseBusinessName
        }

        return ResolvedSenderIdentity(
            senderName = fullSender,
            isBusinessWorkspace = true,
            workspaceLabel = "Business / Shop · $baseBusinessName"
        )
    }

    fun recommendedStyle(
        draft: ReminderDraftContext,
        senderIdentity: ResolvedSenderIdentity
    ): ReminderTemplateStyle {
        if (draft.isSettled) {
            return if (senderIdentity.isBusinessWorkspace) {
                ReminderTemplateStyle.BUSINESS
            } else {
                ReminderTemplateStyle.PERSONAL
            }
        }
        return when {
            !draft.isPayable && (draft.isOverdue || draft.isDueToday) -> ReminderTemplateStyle.URGENT
            senderIdentity.isBusinessWorkspace -> ReminderTemplateStyle.BUSINESS
            else -> ReminderTemplateStyle.PERSONAL
        }
    }

    fun formatPurposeClause(language: ReminderLanguage, purpose: String?): String {
        val clean = purpose?.trim().orEmpty()
        if (clean.isBlank()) return ""
        return when (language) {
            ReminderLanguage.ENGLISH -> " (for $clean)"
            ReminderLanguage.BENGALI -> " ($clean বাবদ)"
            ReminderLanguage.HINDI -> " ($clean के लिए)"
            ReminderLanguage.ODIA -> " ($clean ପାଇଁ)"
            ReminderLanguage.MALAYALAM -> " ($clean സംബന്ധിച്ച്)"
            ReminderLanguage.TAMIL -> " ($clean தொடர்பாக)"
            ReminderLanguage.KANNADA -> " ($clean ಗಾಗಿ)"
            ReminderLanguage.TELUGU -> " ($clean కోసం)"
        }
    }

    fun formatDueClause(language: ReminderLanguage, dueDate: String?): String {
        val clean = dueDate?.trim().orEmpty()
        if (clean.isBlank()) return ""
        val formatted = FormatUtils.formatDate(clean)
        return when (language) {
            ReminderLanguage.ENGLISH -> " (due date: $formatted)"
            ReminderLanguage.BENGALI -> " (নির্ধারিত তারিখ: $formatted)"
            ReminderLanguage.HINDI -> " (देय तिथि: $formatted)"
            ReminderLanguage.ODIA -> " (ଶେଷ ତାରିଖ: $formatted)"
            ReminderLanguage.MALAYALAM -> " (അവസാന തീയതി: $formatted)"
            ReminderLanguage.TAMIL -> " (கடைசி தேதி: $formatted)"
            ReminderLanguage.KANNADA -> " (ಕೊನೆಯ ದಿನಾಂಕ: $formatted)"
            ReminderLanguage.TELUGU -> " (చివరి తేదీ: $formatted)"
        }
    }

    fun formatSettledDateClause(language: ReminderLanguage, settledDate: String?): String {
        val clean = settledDate?.trim()?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()
        val formatted = FormatUtils.formatDate(clean)
        return when (language) {
            ReminderLanguage.ENGLISH -> " on $formatted"
            ReminderLanguage.BENGALI -> " ($formatted তারিখে)"
            ReminderLanguage.HINDI -> " ($formatted को)"
            ReminderLanguage.ODIA -> " ($formatted ତାରିଖରେ)"
            ReminderLanguage.MALAYALAM -> " ($formatted-ന്)"
            ReminderLanguage.TAMIL -> " ($formatted அன்று)"
            ReminderLanguage.KANNADA -> " ($formatted ರಂದು)"
            ReminderLanguage.TELUGU -> " ($formatted నాడు)"
        }
    }

    fun builtInReceiptRawTemplate(
        language: ReminderLanguage,
        style: ReminderTemplateStyle,
        isPayable: Boolean = false
    ): String {
        if (isPayable) {
            return when (language) {
                ReminderLanguage.ENGLISH ->
                    "Hello {Recipient}, this is {Sender}. I have completed the full payment of {SettledAmount}{PurposeClause}{SettledDateClause}. Our balance is now fully settled ({ZeroBalance} pending). Thank you for your patience and support!"
                ReminderLanguage.BENGALI ->
                    "নমস্কার {Recipient}, আমি {Sender} বলছি। আপনার প্রাপ্য {SettledAmount}{PurposeClause}{SettledDateClause} সম্পূর্ণ পরিশোধ করে দিয়েছি। এখন হিসাব সম্পূর্ণ পরিষ্কার ({ZeroBalance} বাকি)। আপনার সহযোগিতার জন্য ধন্যবাদ!"
                ReminderLanguage.HINDI ->
                    "नमस्ते {Recipient}, मैं {Sender} बोल रहा हूँ। आपका {SettledAmount}{PurposeClause}{SettledDateClause} पूरा भुगतान कर दिया गया है। अब हिसाब चुकता हो गया है ({ZeroBalance} बकाया)। आपके सहयोग के लिए धन्यवाद!"
                ReminderLanguage.ODIA ->
                    "ନମସ୍କାର {Recipient}, ମୁଁ {Sender} କହୁଛି। ଆପଣଙ୍କୁ ଦେବାକୁ ଥିବା {SettledAmount}{PurposeClause}{SettledDateClause} ସମ୍ପୂର୍ଣ୍ଣ ପରିଶୋଧ କରିଦେଇଛି। ବର୍ତ୍ତମାନ ହିସାବ ପରିଷ୍କାର ଅଛି ({ZeroBalance} ବାକି)। ଆପଣଙ୍କ ସହଯୋଗ ପାଇଁ ଧନ୍ୟବାଦ!"
                ReminderLanguage.MALAYALAM ->
                    "നമസ്കാരം {Recipient}, ഞാൻ {Sender} ആണ്. നിങ്ങൾക്ക് നൽകാനുണ്ടായിരുന്ന {SettledAmount}{PurposeClause}{SettledDateClause} പൂർണ്ണമായി അടച്ചുതീർത്തിരിക്കുന്നു (ബാക്കി: {ZeroBalance}). നിങ്ങളുടെ ക്ഷമയ്ക്കും സഹകരണത്തിനും നന്ദി!"
                ReminderLanguage.TAMIL ->
                    "வணக்கம் {Recipient}, நான் {Sender}. உங்களுக்கு செலுத்த வேண்டிய {SettledAmount}{PurposeClause}{SettledDateClause} முழுமையாக செலுத்திவிட்டேன் (நிலுவை: {ZeroBalance}). உங்கள் பொறுமைக்கும் ஒத்துழைப்புக்கும் நன்றி!"
                ReminderLanguage.KANNADA ->
                    "ನಮಸ್ಕಾರ {Recipient}, ನಾನು {Sender}. ನಿಮಗೆ ಪಾವತಿಸಬೇಕಿದ್ದ {SettledAmount}{PurposeClause}{SettledDateClause} ಸಂಪೂರ್ಣವಾಗಿ ಪಾವತಿಸಿದ್ದೇನೆ (ಬಾಕಿ: {ZeroBalance}). ನಿಮ್ಮ ತಾಳ್ಮೆ ಮತ್ತು ಸಹಕಾರಕ್ಕೆ ಧನ್ಯವಾದಗಳು!"
                ReminderLanguage.TELUGU ->
                    "నమస్కారం {Recipient}, నేను {Sender}. మీకు చెల్లించాల్సిన {SettledAmount}{PurposeClause}{SettledDateClause} పూర్తిగా చెల్లించాను (బాకీ: {ZeroBalance}). మీ సహనానికి మరియు సహకారానికి ధన్యవాదాలు!"
            }
        }

        val effectiveStyle = if (style == ReminderTemplateStyle.BUSINESS) {
            ReminderTemplateStyle.BUSINESS
        } else {
            ReminderTemplateStyle.PERSONAL
        }

        return when (language) {
            ReminderLanguage.ENGLISH -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "Payment Receipt — {Sender}\nDear {Recipient}, thank you for your payment of {SettledAmount}{PurposeClause}{SettledDateClause}. Status: Fully Settled (Pending Balance: {ZeroBalance}). We appreciate your business!"
                else ->
                    "Hi {Recipient}, thank you! Payment of {SettledAmount}{PurposeClause}{SettledDateClause} has been received by {Sender}. Your balance is now clear ({ZeroBalance} pending). Thank you!"
            }

            ReminderLanguage.BENGALI -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "পেমেন্ট রসিদ — {Sender}\nপ্রিয় {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} পরিশোধ করার জন্য ধন্যবাদ। আপনার বকেয়া সম্পূর্ণ মিটে গেছে (বাকি: {ZeroBalance})। আমাদের সাথে থাকার জন্য কৃতজ্ঞতা!"
                else ->
                    "ধন্যবাদ {Recipient}! আমি {Sender} জানাচ্ছি যে আপনার {SettledAmount}{PurposeClause}{SettledDateClause} পেমেন্ট সফলভাবে পেয়েছি। এখন আর কোনো বাকি নেই ({ZeroBalance})। সময়মতো পরিশোধ করার জন্য অসংখ্য ধন্যবাদ!"
            }

            ReminderLanguage.HINDI -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "भुगतान रसीद — {Sender}\nप्रिय {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} के भुगतान के लिए धन्यवाद। स्थिति: पूर्ण भुगतान (बकाया: {ZeroBalance})। आपके विश्वास और सहयोग के लिए आभार!"
                else ->
                    "धन्यवाद {Recipient}! मैं {Sender} पुष्टि करता हूँ कि आपका {SettledAmount}{PurposeClause}{SettledDateClause} भुगतान प्राप्त हो गया है। अब कोई बकाया नहीं है ({ZeroBalance})। समय पर भुगतान के लिए बहुत-बहुत धन्यवाद!"
            }

            ReminderLanguage.ODIA -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "ଦେୟ ରସିଦ — {Sender}\nପ୍ରିୟ {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} ପରିଶୋଧ କରିଥିବାରୁ ଧନ୍ୟବାଦ। ସ୍ଥିତି: ସମ୍ପୂର୍ଣ୍ଣ ପରିଶୋଧ (ବାକି: {ZeroBalance})। ଆମ ସହିତ ଜଡ଼ିତ ଥିବାରୁ କୃତଜ୍ଞତା!"
                else ->
                    "ଧନ୍ୟବାଦ {Recipient}! ମୁଁ {Sender} ଜଣାଉଛି ଯେ ଆପଣଙ୍କ {SettledAmount}{PurposeClause}{SettledDateClause} ଦେୟ ସଫଳତାର ସହ ପାଇଛି। ବର୍ତ୍ତମାନ କୌଣସି ବାକି ନାହିଁ ({ZeroBalance})। ସମୟମତେ ପରିଶୋଧ କରିଥିବାରୁ ହୃଦୟରୁ ଧନ୍ୟବାଦ!"
            }

            ReminderLanguage.MALAYALAM -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "പേയ്‌മെന്റ് രസീത് — {Sender}\nപ്രിയ {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} അടച്ചതിന് നന്ദി. സ്ഥിതി: പൂർണ്ണമായി തീർപ്പാക്കി (ബാക്കി: {ZeroBalance}). നിങ്ങളുടെ സഹകരണത്തിന് നന്ദി!"
                else ->
                    "നന്ദി {Recipient}! നിങ്ങളുടെ {SettledAmount}{PurposeClause}{SettledDateClause} പേയ്‌മെന്റ് ലഭിച്ചതായി {Sender} സ്ഥിരീകരിക്കുന്നു. ഇനി ബാക്കി തുകയൊന്നുമില്ല ({ZeroBalance}). കൃത്യസമയത്ത് പണം നൽകിയതിന് ഹൃദയം നിറഞ്ഞ നന്ദി!"
            }

            ReminderLanguage.TAMIL -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "பணம் செலுத்திய ரசீது — {Sender}\nஅன்புள்ள {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} செலுத்தியமைக்கு நன்றி. நிலை: முழுமையாக தீர்க்கப்பட்டது (நிலுவை: {ZeroBalance}). உங்கள் ஒத்துழைப்புக்கு நன்றி!"
                else ->
                    "நன்றி {Recipient}! உங்கள் {SettledAmount}{PurposeClause}{SettledDateClause} தொகை வெற்றிகரமாக பெறப்பட்டது என {Sender} உறுதி செய்கிறேன். இனி நிலுவைத் தொகை ஏதுமில்லை ({ZeroBalance}). சரியான நேரத்தில் செலுத்தியமைக்கு மிக்க நன்றி!"
            }

            ReminderLanguage.KANNADA -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "ಪಾವತಿ ರಸೀದಿ — {Sender}\nಪ್ರಿಯ {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} ಪಾವತಿಸಿದ್ದಕ್ಕಾಗಿ ಧನ್ಯವಾದಗಳು. ಸ್ಥಿತಿ: ಸಂಪೂರ್ಣವಾಗಿ ಇತ್ಯರ್ಥವಾಗಿದೆ (ಬಾಕಿ: {ZeroBalance}). ನಿಮ್ಮ ಸಹಕಾರಕ್ಕೆ ಧನ್ಯವಾದಗಳು!"
                else ->
                    "ಧನ್ಯವಾದಗಳು {Recipient}! ನಿಮ್ಮ {SettledAmount}{PurposeClause}{SettledDateClause} ಪಾವತಿಯನ್ನು ಸ್ವೀಕರಿಸಲಾಗಿದೆ ಎಂದು {Sender} ದೃಢೀಕರಿಸುತ್ತೇನೆ. ಈಗ ಯಾವುದೇ ಬಾಕಿ ಇಲ್ಲ ({ZeroBalance}). ಸಮಯಕ್ಕೆ ಸರಿಯಾಗಿ ಪಾವತಿಸಿದ್ದಕ್ಕಾಗಿ ತುಂಬಾ ಧನ್ಯವಾದಗಳು!"
            }

            ReminderLanguage.TELUGU -> when (effectiveStyle) {
                ReminderTemplateStyle.BUSINESS ->
                    "చెల్లింపు రసీదు — {Sender}\nప్రియమైన {Recipient}, {SettledAmount}{PurposeClause}{SettledDateClause} చెల్లించినందుకు ధన్యవాదాలు. స్థితి: పూర్తిగా సెటిల్ అయింది (బాకీ: {ZeroBalance}). మీ సహకారానికి ధన్యవాదాలు!"
                else ->
                    "ధన్యవాదాలు {Recipient}! మీ {SettledAmount}{PurposeClause}{SettledDateClause} చెల్లింపు అందిందని {Sender} ధృవీకరిస్తున్నాను. ఇప్పుడు ఎలాంటి బాకీ లేదు ({ZeroBalance}). సమయానికి చెల్లించినందుకు హృదయపూర్వక ధన్యవాదాలు!"
            }
        }
    }

    fun builtInRawTemplate(
        language: ReminderLanguage,
        style: ReminderTemplateStyle,
        isPayable: Boolean = false,
        isSettled: Boolean = false
    ): String {
        if (isSettled) {
            return builtInReceiptRawTemplate(language, style, isPayable)
        }
        if (isPayable) {
            return when (language) {
                ReminderLanguage.ENGLISH ->
                    "Hello {Recipient}, this is {Sender}. Just a quick note regarding my pending payment of {Amount}{PurposeClause}{DueClause}. I will settle it shortly. Thank you for your patience!"
                ReminderLanguage.BENGALI ->
                    "নমস্কার {Recipient}, আমি {Sender} বলছি। আপনার প্রাপ্য {Amount}{PurposeClause}{DueClause} আমার মনে আছে। খুব শীঘ্রই পরিশোধ করে দেব। ধন্যবাদ!"
                ReminderLanguage.HINDI ->
                    "नमस्ते {Recipient}, मैं {Sender} बोल रहा हूँ। आपका {Amount}{PurposeClause}{DueClause} भुगतान मुझे याद है। मैं जल्द ही इसे चुकता कर दूँगा। धन्यवाद!"
                ReminderLanguage.ODIA ->
                    "ନମସ୍କାର {Recipient}, ମୁଁ {Sender} କହୁଛି। ଆପଣଙ୍କୁ ଦେବାକୁ ଥିବା {Amount}{PurposeClause}{DueClause} ମୋର ମନେ ଅଛି। ମୁଁ ଶୀଘ୍ର ପରିଶୋଧ କରିଦେବି। ଧନ୍ୟବାଦ!"
                ReminderLanguage.MALAYALAM ->
                    "നമസ്കാരം {Recipient}, ഞാൻ {Sender} ആണ്. നിങ്ങൾക്ക് നൽകാനുള്ള {Amount}{PurposeClause}{DueClause} ഞാൻ ഉടൻ തന്നെ അടച്ചുതീർക്കുന്നതാണ്. ക്ഷമയ്ക്ക് നന്ദി!"
                ReminderLanguage.TAMIL ->
                    "வணக்கம் {Recipient}, நான் {Sender} பேசுகிறேன். உங்களுக்கு செலுத்த வேண்டிய {Amount}{PurposeClause}{DueClause} விரைவில் செலுத்திவிடுவேன். உங்கள் பொறுமைக்கு நன்றி!"
                ReminderLanguage.KANNADA ->
                    "ನಮಸ್ಕಾರ {Recipient}, ನಾನು {Sender}. ನಿಮಗೆ ಪಾವತಿಸಬೇಕಾದ {Amount}{PurposeClause}{DueClause} ಶೀಘ್ರದಲ್ಲೇ ಪಾವತಿಸುತ್ತೇನೆ. ನಿಮ್ಮ ತಾಳ್ಮೆಗೆ ಧನ್ಯವಾದಗಳು!"
                ReminderLanguage.TELUGU ->
                    "నమస్కారం {Recipient}, నేను {Sender}. మీకు చెల్లించాల్సిన {Amount}{PurposeClause}{DueClause} త్వరలోనే చెల్లిస్తాను. మీ సహనానికి ధన్యవాదాలు!"
            }
        }

        return when (language) {
            ReminderLanguage.ENGLISH -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "Hi {Recipient}, this is a gentle reminder from {Sender} regarding the pending amount of {Amount}{PurposeClause}{DueClause}. Please settle it at your convenience. Thank you!"
                ReminderTemplateStyle.BUSINESS ->
                    "Hello {Recipient}, greetings from {Sender}. Your pending due of {Amount}{PurposeClause}{DueClause} is awaiting payment. Kindly clear the balance at your earliest convenience. Thank you for your business!"
                ReminderTemplateStyle.URGENT ->
                    "Urgent reminder from {Sender}: Hi {Recipient}, your payment of {Amount}{PurposeClause}{DueClause} is overdue / due today. Please settle the pending amount today and share confirmation. Thank you."
            }

            ReminderLanguage.BENGALI -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "নমস্কার {Recipient}, {Sender}-এর পক্ষ থেকে একটি বিনীত রিমাইন্ডার — আপনার কাছে {Amount}{PurposeClause} বাকি রয়েছে{DueClause}। সুবিধামতো পরিশোধ করে দিলে কৃতজ্ঞ থাকব। ধন্যবাদ!"
                ReminderTemplateStyle.BUSINESS ->
                    "নমস্কার {Recipient}, {Sender} থেকে জানানো হচ্ছে — আপনার বকেয়া {Amount}{PurposeClause} বাকি রয়েছে{DueClause}। অনুগ্রহ করে দ্রুত পেমেন্ট পরিশোধ করুন। আমাদের সাথে থাকার জন্য ধন্যবাদ!"
                ReminderTemplateStyle.URGENT ->
                    "জরুরি রিমাইন্ডার: প্রিয় {Recipient}, {Sender}-এর প্রাপ্য {Amount}{PurposeClause} পরিশোধের সময় পেরিয়ে গেছে / আজই শেষ তারিখ{DueClause}। অনুগ্রহ করে আজই পেমেন্ট সম্পূর্ণ করে জানান। ধন্যবাদ।"
            }

            ReminderLanguage.HINDI -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "नमस्ते {Recipient}, {Sender} की ओर से एक विनम्र रिमाइंडर — आपके पास {Amount}{PurposeClause} बकाया है{DueClause}। कृपया अपनी सुविधानुसार भुगतान कर दें। धन्यवाद!"
                ReminderTemplateStyle.BUSINESS ->
                    "नमस्ते {Recipient}, {Sender} की तरफ से संदेश — आपका {Amount}{PurposeClause} बकाया है{DueClause}। कृपया जल्द से जल्द भुगतान कर दें। आपके सहयोग के लिए धन्यवाद!"
                ReminderTemplateStyle.URGENT ->
                    "आवश्यक रिमाइंडर: प्रिय {Recipient}, {Sender} का {Amount}{PurposeClause} बकाया समय सीमा पार कर चुका है / आज देय है{DueClause}। कृपया आज ही भुगतान करें और सूचित करें। धन्यवाद।"
            }

            ReminderLanguage.ODIA -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "ନମସ୍କାର {Recipient}, {Sender}ଙ୍କ ପକ୍ଷରୁ ଏକ ବିନମ୍ର ସ୍ମାରକପତ୍ର — ଆପଣଙ୍କ ପାଖରେ {Amount}{PurposeClause} ବାକି ଅଛି{DueClause}। ଦୟାକରି ଆପଣଙ୍କ ସୁବିଧା ଅନୁସାରେ ପରିଶୋଧ କରିଦେବେ। ଧନ୍ୟବାଦ!"
                ReminderTemplateStyle.BUSINESS ->
                    "ନମସ୍କାର {Recipient}, {Sender} ତରଫରୁ ଜଣାଇ ଦିଆଯାଉଛି ଯେ ଆପଣଙ୍କର {Amount}{PurposeClause} ବକେୟା ଅଛି{DueClause}। ଦୟାକରି ଶୀଘ୍ର ଦେୟ ପରିଶୋଧ କରନ୍ତୁ। ଆପଣଙ୍କ ସହଯୋଗ ପାଇଁ ଧନ୍ୟବାଦ!"
                ReminderTemplateStyle.URGENT ->
                    "ଜରୁରୀ ସୂଚନା: ପ୍ରିୟ {Recipient}, {Sender}ଙ୍କର ବକେୟା {Amount}{PurposeClause} ପରିଶୋଧ ସମୟ ଅତିକ୍ରମ ହୋଇଯାଇଛି / ଆଜି ଶେଷ ତାରିଖ{DueClause}। ଦୟାକରି ଆଜି ହିଁ ଦେୟ ପରିଶୋଧ କରି ଜଣାନ୍ତୁ। ଧନ୍ୟବାଦ।"
            }

            ReminderLanguage.MALAYALAM -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "നമസ്കാരം {Recipient}, {Sender} അയക്കുന്ന സൗഹൃദ ഓർമ്മപ്പെടുത്തൽ — {Amount}{PurposeClause} കുടിശ്ശികയുണ്ട്{DueClause}. സൗകര്യപ്രദമായപ്പോൾ അടച്ചുതീർക്കണമെന്ന് അഭ്യർത്ഥിക്കുന്നു. നന്ദി!"
                ReminderTemplateStyle.BUSINESS ->
                    "നമസ്കാരം {Recipient}, {Sender}-ൽ നിന്നുള്ള അറിയിപ്പ് — നിങ്ങളുടെ {Amount}{PurposeClause} ബാക്കി തുക അടയ്ക്കാനുണ്ട്{DueClause}. ദയവായി എത്രയും വേഗം തുക അടയ്ക്കുക. സഹകരണത്തിന് നന്ദി!"
                ReminderTemplateStyle.URGENT ->
                    "അടിയന്തര ഓർമ്മപ്പെടുത്തൽ: പ്രിയ {Recipient}, {Sender}-ന് നൽകാനുള്ള {Amount}{PurposeClause} കാലാവധി കഴിഞ്ഞിരിക്കുന്നു / ഇന്ന് അടയ്ക്കേണ്ടതാണ്{DueClause}. ദയവായി ഇന്ന് തന്നെ തുക അടച്ചുതീർക്കുക. നന്ദി."
            }

            ReminderLanguage.TAMIL -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "வணக்கம் {Recipient}, {Sender} அனுப்பும் அன்பான நினைவூட்டல் — {Amount}{PurposeClause} நிலுவையில் உள்ளது{DueClause}. உங்கள் வசதிக்கேற்ப செலுத்துமாறு கேட்டுக்கொள்கிறேன். நன்றி!"
                ReminderTemplateStyle.BUSINESS ->
                    "வணக்கம் {Recipient}, {Sender} சார்பில் அறிவிப்பு — உங்கள் நிலுவைத் தொகை {Amount}{PurposeClause} செலுத்த வேண்டியுள்ளது{DueClause}. தயவுசெய்து விரைவில் செலுத்தவும். உங்கள் ஒத்துழைப்புக்கு நன்றி!"
                ReminderTemplateStyle.URGENT ->
                    "அவசர நினைவூட்டல்: அன்புள்ள {Recipient}, {Sender}-க்கு செலுத்த வேண்டிய {Amount}{PurposeClause} காலக்கெடு முடிந்துவிட்டது / இன்று இறுதி நாள்{DueClause}. தயவுசெய்து இன்றே தொகையை செலுத்தவும். நன்றி."
            }

            ReminderLanguage.KANNADA -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "ನಮಸ್ಕಾರ {Recipient}, {Sender} ಅವರಿಂದ ವಿನಮ್ರ ನೆನಪಿಸುವಿಕೆ — {Amount}{PurposeClause} ಬಾಕಿ ಇದೆ{DueClause}. ದಯವಿಟ್ಟು ನಿಮ್ಮ ಅನುಕೂಲಕ್ಕೆ ತಕ್ಕಂತೆ ಪಾವತಿಸಿ. ಧನ್ಯವಾದಗಳು!"
                ReminderTemplateStyle.BUSINESS ->
                    "ನಮಸ್ಕಾರ {Recipient}, {Sender} ವತಿಯಿಂದ ಮಾಹಿತಿ — ನಿಮ್ಮ {Amount}{PurposeClause} ಬಾಕಿ ಮೊತ್ತ ಪಾವತಿಸಬೇಕಾಗಿದೆ{DueClause}. ದಯವಿಟ್ಟು ಶೀಘ್ರದಲ್ಲೇ ಪಾವತಿಸಿ. ನಿಮ್ಮ ಸಹಕಾರಕ್ಕೆ ಧನ್ಯವಾದಗಳು!"
                ReminderTemplateStyle.URGENT ->
                    "ತುರ್ತು ನೆನಪಿಸುವಿಕೆ: ಪ್ರಿಯ {Recipient}, {Sender} ಅವರಿಗೆ ಪಾವತಿಸಬೇಕಾದ {Amount}{PurposeClause} ಗಡುವು ಮೀರಿದೆ / ಇಂದು ಕೊನೆಯ ದಿನವಾಗಿದೆ{DueClause}. ದಯವಿಟ್ಟು ಇಂದೇ ಪಾವತಿಸಿ ತಿಳಿಸಿ. ಧನ್ಯವಾದಗಳು."
            }

            ReminderLanguage.TELUGU -> when (style) {
                ReminderTemplateStyle.PERSONAL ->
                    "నమస్కారం {Recipient}, {Sender} నుండి వినయపూర్వకమైన రిమైండర్ — {Amount}{PurposeClause} బాకీ ఉంది{DueClause}. దయచేసి మీ వీలును బట్టి చెల్లించగలరు. ధన్యవాదాలు!"
                ReminderTemplateStyle.BUSINESS ->
                    "నమస్కారం {Recipient}, {Sender} నుండి తెలియజేయునది — మీ {Amount}{PurposeClause} బాకీ మొత్తం చెల్లించాల్సి ఉంది{DueClause}. దయచేసి వీలైనంత త్వరగా చెల్లించండి. మీ సహకారానికి ధన్యవాదాలు!"
                ReminderTemplateStyle.URGENT ->
                    "అత్యవసర రిమైండర్: ప్రియమైన {Recipient}, {Sender} కు చెల్లించాల్సిన {Amount}{PurposeClause} గడువు ముగిసింది / ఈరోజే చివరి తేదీ{DueClause}. దయచేసి ఈరోజే చెల్లించి తెలియజేయండి. ధన్యవాదాలు."
            }
        }
    }

    fun renderBuiltIn(
        language: ReminderLanguage,
        style: ReminderTemplateStyle,
        draft: ReminderDraftContext,
        senderIdentity: ResolvedSenderIdentity
    ): String {
        val raw = builtInRawTemplate(language, style, draft.isPayable, draft.isSettled)
        return fillPlaceholders(
            templateBody = raw,
            language = language,
            draft = draft,
            senderIdentity = senderIdentity
        )
    }

    fun renderCustom(
        template: CustomReminderTemplate,
        draft: ReminderDraftContext,
        senderIdentity: ResolvedSenderIdentity
    ): String {
        val lang = ReminderLanguage.fromCode(template.languageCode)
        return fillPlaceholders(
            templateBody = template.body,
            language = lang,
            draft = draft,
            senderIdentity = senderIdentity
        )
    }

    fun fillPlaceholders(
        templateBody: String,
        language: ReminderLanguage,
        draft: ReminderDraftContext,
        senderIdentity: ResolvedSenderIdentity
    ): String {
        val recipient = draft.recipientName.trim().ifBlank { "Friend" }
        val sender = senderIdentity.senderName.trim().ifBlank { "Pocket Manager" }
        val effectiveSettledAmt = if (draft.settledAmount > 0.0) draft.settledAmount else draft.amount
        val amountStr = FormatUtils.money(if (draft.isSettled) effectiveSettledAmt else draft.amount)
        val settledAmountStr = FormatUtils.money(effectiveSettledAmt)
        val zeroBalanceStr = FormatUtils.money(0.0)
        val formattedDue = draft.dueDate?.trim()?.takeIf { it.isNotBlank() }?.let { FormatUtils.formatDate(it) } ?: ""
        val settledDateKey = draft.settledDate?.trim()?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()
        val formattedSettledDate = FormatUtils.formatDate(settledDateKey)
        val cleanPurpose = draft.purpose?.trim().orEmpty()
        val purposeClause = formatPurposeClause(language, cleanPurpose)
        val dueClause = formatDueClause(language, draft.dueDate)
        val settledDateClause = formatSettledDateClause(language, settledDateKey)

        var rendered = templateBody
            .replace("{Recipient}", recipient, ignoreCase = true)
            .replace("{Sender}", sender, ignoreCase = true)
            .replace("{SettledAmount}", settledAmountStr, ignoreCase = true)
            .replace("{Amount}", amountStr, ignoreCase = true)
            .replace("{ZeroBalance}", zeroBalanceStr, ignoreCase = true)
            .replace("{PurposeClause}", purposeClause, ignoreCase = true)
            .replace("{DueClause}", dueClause, ignoreCase = true)
            .replace("{SettledDateClause}", settledDateClause, ignoreCase = true)
            .replace("{SettledDate}", formattedSettledDate, ignoreCase = true)
            .replace("{DueDate}", formattedDue.ifBlank { "as soon as possible" }, ignoreCase = true)
            .replace("{Purpose}", cleanPurpose.ifBlank { if (draft.isSettled) "settled payment" else "pending balance" }, ignoreCase = true)

        // Collapse accidental double spaces cleanly while preserving intentional line breaks
        rendered = rendered
            .lines()
            .joinToString("\n") { line -> line.replace(Regex("[ ]{2,}"), " ").trim() }
            .trim()
        return rendered
    }

    /**
     * Converts a concrete edited preview message back into a reusable placeholder template
     * by replacing the current draft's concrete values with `{Recipient}`, `{Sender}`,
     * `{Amount}` / `{SettledAmount}`, `{DueDate}` / `{SettledDate}`, and `{Purpose}` when present.
     */
    fun templatizePreviewText(
        editedMessage: String,
        draft: ReminderDraftContext,
        senderIdentity: ResolvedSenderIdentity
    ): String {
        var result = editedMessage.trim()
        val effectiveSettledAmt = if (draft.settledAmount > 0.0) draft.settledAmount else draft.amount
        val amountStr = FormatUtils.money(if (draft.isSettled) effectiveSettledAmt else draft.amount)
        val formattedDue = draft.dueDate?.trim()?.takeIf { it.isNotBlank() }?.let { FormatUtils.formatDate(it) }
        val formattedSettledDate = FormatUtils.formatDate(
            draft.settledDate?.trim()?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()
        )
        val cleanPurpose = draft.purpose?.trim()?.takeIf { it.isNotBlank() }
        val cleanRecipient = draft.recipientName.trim().takeIf { it.isNotBlank() }
        val cleanSender = senderIdentity.senderName.trim().takeIf { it.isNotBlank() }

        if (amountStr.isNotBlank()) {
            result = result.replace(amountStr, if (draft.isSettled) "{SettledAmount}" else "{Amount}")
        }
        if (cleanSender != null) {
            result = result.replace(cleanSender, "{Sender}")
        }
        if (cleanRecipient != null) {
            result = result.replace(cleanRecipient, "{Recipient}")
        }
        if (draft.isSettled && formattedSettledDate.isNotBlank()) {
            result = result.replace(formattedSettledDate, "{SettledDate}")
        } else if (formattedDue != null) {
            result = result.replace(formattedDue, "{DueDate}")
        }
        if (cleanPurpose != null && cleanPurpose.length >= 3) {
            result = result.replace(cleanPurpose, "{Purpose}")
        }
        return result
    }

    fun samplePreviewLine(language: ReminderLanguage): String {
        val sampleDraft = ReminderDraftContext(
            recipientName = "Rahul",
            phone = "",
            amount = 1500.0,
            dueDate = FormatUtils.todayStr(),
            purpose = "Shop items"
        )
        val sampleSender = ResolvedSenderIdentity(
            senderName = "Pocket Manager",
            isBusinessWorkspace = false,
            workspaceLabel = "Personal"
        )
        return renderBuiltIn(language, ReminderTemplateStyle.PERSONAL, sampleDraft, sampleSender)
    }

    fun encodeCustomTemplatesJson(templates: List<CustomReminderTemplate>): String {
        val arr = JSONArray()
        templates.forEach { t ->
            if (t.name.isNotBlank() && t.body.isNotBlank()) {
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("name", t.name.trim())
                        put("languageCode", ReminderLanguage.fromCode(t.languageCode).code)
                        put("body", t.body.trim())
                    }
                )
            }
        }
        return arr.toString()
    }

    fun decodeCustomTemplatesJson(raw: String?): List<CustomReminderTemplate> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<CustomReminderTemplate>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim().ifBlank { UUID.randomUUID().toString() }
                val name = obj.optString("name").trim()
                val lang = ReminderLanguage.fromCode(obj.optString("languageCode", "en")).code
                val body = obj.optString("body").trim()
                if (name.isNotBlank() && body.isNotBlank() && result.none { it.id == id }) {
                    result.add(
                        CustomReminderTemplate(
                            id = id,
                            name = name,
                            languageCode = lang,
                            body = body
                        )
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object ReminderTemplatePrefs {
    private const val PREFS_NAME = "pocket_reminder_templates_prefs"
    private const val KEY_DEFAULT_LANGUAGE = "default_reminder_language"
    private const val KEY_LAST_USED_LANGUAGE = "last_used_reminder_language"
    private const val KEY_CUSTOM_TEMPLATES_JSON = "custom_reminder_templates_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDefaultLanguage(context: Context): ReminderLanguage {
        val code = prefs(context).getString(KEY_DEFAULT_LANGUAGE, ReminderLanguage.ENGLISH.code)
        return ReminderLanguage.fromCode(code)
    }

    fun setDefaultLanguage(context: Context, language: ReminderLanguage) {
        prefs(context).edit()
            .putString(KEY_DEFAULT_LANGUAGE, language.code)
            .putString(KEY_LAST_USED_LANGUAGE, language.code)
            .apply()
    }

    fun getPreferredDialogLanguage(context: Context, workspaceDefaultCode: String?): ReminderLanguage {
        val p = prefs(context)
        val lastUsed = p.getString(KEY_LAST_USED_LANGUAGE, null)
        if (!lastUsed.isNullOrBlank()) {
            return ReminderLanguage.fromCode(lastUsed)
        }
        if (!workspaceDefaultCode.isNullOrBlank()) {
            return ReminderLanguage.fromCode(workspaceDefaultCode)
        }
        return getDefaultLanguage(context)
    }

    fun setLastUsedLanguage(context: Context, language: ReminderLanguage) {
        prefs(context).edit()
            .putString(KEY_LAST_USED_LANGUAGE, language.code)
            .apply()
    }

    fun getCustomTemplates(context: Context): List<CustomReminderTemplate> {
        val raw = prefs(context).getString(KEY_CUSTOM_TEMPLATES_JSON, null)
        return ReminderTemplates.decodeCustomTemplatesJson(raw)
    }

    fun saveCustomTemplates(context: Context, templates: List<CustomReminderTemplate>) {
        prefs(context).edit()
            .putString(KEY_CUSTOM_TEMPLATES_JSON, ReminderTemplates.encodeCustomTemplatesJson(templates))
            .apply()
    }

    fun mergeCustomTemplates(
        primary: List<CustomReminderTemplate>,
        secondary: List<CustomReminderTemplate>
    ): List<CustomReminderTemplate> {
        val merged = linkedMapOf<String, CustomReminderTemplate>()
        primary.forEach { t -> merged[t.id] = t }
        secondary.forEach { t ->
            if (!merged.containsKey(t.id) &&
                merged.values.none { it.name.equals(t.name, ignoreCase = true) && it.languageCode == t.languageCode }
            ) {
                merged[t.id] = t
            }
        }
        return merged.values.toList()
    }
}
