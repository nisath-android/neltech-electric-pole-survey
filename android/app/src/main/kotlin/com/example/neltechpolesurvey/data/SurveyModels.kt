package com.example.neltechpolesurvey.data

data class PhotoItem(
  val dataUrl: String = "",
  val driveUrl: String = "",
  val driveFileId: String = "",
  val capturedAt: String = "",
  val lat: String = "",
  val lng: String = "",
  val uploaded: Boolean = false
)

data class PoleSurveyState(
  val surveyor: String = "Surveyor",
  val district: String = "",
  val localBody: String = "",
  val taluk: String = "",
  val ward: String = "",
  val street: String = "",
  val area: String = "",
  val village: String = "",
  val pincode: String = "",
  val landmark: String = "",
  val poleId: String = "",
  val noPoleId: Boolean = false,
  val poleNumberPresent: String = "",
  val lat: String = "",
  val lng: String = "",
  val accuracy: String = "",
  val locationSource: String = "",
  val poleType: String = "",
  val purposes: List<String> = emptyList(),
  val height: String = "",
  val installation: String = "",
  val condition: String = "",
  val checklist: Map<String, String> = emptyMap(),
  val lastInspection: String = "",
  val maintenance: String = "",
  val photos: Map<String, PhotoItem> = emptyMap(),
  val notes: String = ""
)

data class SavedSurveyRecord(
  val id: String,
  val createdAt: String,
  val updatedAt: String,
  val status: String,
  val synced: Boolean,
  val rowNumber: Int? = null,
  val folderUrl: String = "",
  val sheetRowUrl: String = "",
  val qrData: String = "",
  val state: PoleSurveyState
)

data class GiftTransaction(
  val transactionId: String,
  val timestamp: String,
  val entryType: String,
  val surveyId: String,
  val platform: String,
  val amount: Double,
  val orderLink: String
)

data class GiftSummary(
  val surveyor: String = "Surveyor",
  val totalEarned: Double = 0.0,
  val totalRedeemed: Double = 0.0,
  val balance: Double = 0.0,
  val canOrder: Boolean = false,
  val orderThreshold: Double = 100.0,
  val recent: List<GiftTransaction> = emptyList()
)

data class SurveySubmitResponse(
  val ok: Boolean,
  val id: String = "",
  val poleId: String = "",
  val rowNumber: Int? = null,
  val folderUrl: String = "",
  val sheetRowUrl: String = "",
  val qrData: String = "",
  val giftAwarded: Double = 0.0,
  val giftBalance: Double = 0.0,
  val totalEarned: Double = 0.0,
  val totalRedeemed: Double = 0.0,
  val canOrder: Boolean = false,
  val photoUrls: Map<String, String> = emptyMap(),
  val photoFileIds: Map<String, String> = emptyMap(),
  val error: String = ""
)

data class NearbyPoleMatch(
  val surveyId: String,
  val poleId: String = "",
  val surveyor: String = "Surveyor",
  val distanceMeters: Double = 0.0,
  val poleType: String = "",
  val condition: String = "",
  val street: String = "",
  val area: String = "",
  val village: String = "",
  val pincode: String = "",
  val district: String = "",
  val updatedAt: String = "",
  val rowNumber: Int? = null,
  val sheetRowUrl: String = ""
)

data class NearbyCheckResult(
  val radiusMeters: Double = 10.0,
  val totalSurveys: Int = 0,
  val totalWithGps: Int = 0,
  val alreadySurveyedNearby: Boolean = false,
  val matches: List<NearbyPoleMatch> = emptyList(),
  val offlineOnly: Boolean = false
)

object SurveyCatalog {
  const val DEFAULT_ENDPOINT = "https://neltech-electric-pole-survey.neltech2021.workers.dev/api/survey"
  const val SPREADSHEET_URL = "https://docs.google.com/spreadsheets/d/189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU/edit"

  val districts = listOf(
    "Ariyalur", "Chengalpattu", "Chennai", "Coimbatore", "Cuddalore", "Dharmapuri",
    "Dindigul", "Erode", "Kallakurichi", "Kancheepuram", "Kanniyakumari", "Karur",
    "Krishnagiri", "Madurai", "Mayiladuthurai", "Nagapattinam", "Namakkal", "Nilgiris",
    "Perambalur", "Pudukkottai", "Ramanathapuram", "Ranipet", "Salem", "Sivaganga",
    "Tenkasi", "Thanjavur", "Theni", "Thoothukudi", "Tiruchirappalli", "Tirunelveli",
    "Tirupathur", "Tiruppur", "Tiruvallur", "Tiruvannamalai", "Tiruvarur", "Vellore",
    "Viluppuram", "Virudhunagar"
  )

  val stepTitles = listOf(
    "அடிப்படை விவரங்கள்" to "Basic details",
    "GPS இடம்" to "GPS location",
    "கம்பத்தின் வகை" to "Pole type & purpose",
    "கம்பத்தின் நிலை" to "Condition & checklist",
    "புகைப்படங்கள் & குறிப்புகள்" to "Photos & notes",
    "Review & Submit" to "Survey சரிபார்ப்பு"
  )

  val poleTypes = listOf(
    Triple("concrete", "Concrete Pole", "கான்கிரீட் கம்பம்"),
    Triple("steel", "Steel Pole", "எஃகு கம்பம்"),
    Triple("lattice", "Lattice Pole", "குறுக்கு கட்டமைப்பு"),
    Triple("wood", "Wooden Pole", "மரக்கம்பம்"),
    Triple("other", "Other", "வேறு வகை"),
    Triple("unknown", "Unknown", "தெரியவில்லை")
  )

  val purposes = listOf(
    "distribution" to "⚡ மின்விநியோகம்",
    "street" to "💡 தெருவிளக்கு",
    "transformer" to "Transformer support",
    "telecom" to "Telecom / Internet",
    "unused" to "பயன்பாட்டில் இல்லை",
    "unknown" to "தெரியவில்லை"
  )

  val conditions = listOf(
    Triple("good", "Good Condition", "நல்ல நிலை"),
    Triple("crack", "Cracked / Damaged", "விரிசல் / சேதம்"),
    Triple("tilted", "Tilted Pole", "சாய்ந்த கம்பம்"),
    Triple("critical", "Critical Condition", "அவசர ஆய்வு தேவை"),
    Triple("unknown", "Unknown", "தெரியவில்லை"),
    Triple("na", "N/A", "பொருந்தாது")
  )

  val checklistQuestions = listOf(
    Triple("streetLight", "தெருவிளக்கு உள்ளதா?", "Street light present"),
    Triple("lightWorking", "தெருவிளக்கு வேலை செய்கிறதா?", "Street light working"),
    Triple("cracks", "கம்பத்தில் விரிசல் உள்ளதா?", "Visible cracks"),
    Triple("rust", "துருப்பிடித்துள்ளதா?", "Visible rust"),
    Triple("tilt", "கம்பம் சாய்ந்துள்ளதா?", "Pole leaning"),
    Triple("branches", "மரக்கிளைகள் இடையூறு செய்கிறதா?", "Tree branch obstruction"),
    Triple("baseDamage", "அடிப்பகுதி சேதமடைந்துள்ளதா?", "Base damage"),
    Triple("replace", "கம்பத்தை மாற்ற வேண்டுமா?", "Replacement assessment")
  )

  val standardOptions = listOf(
    "yes" to "ஆம்",
    "no" to "இல்லை",
    "unknown" to "தெரியவில்லை",
    "na" to "பொருந்தாது"
  )

  val replaceOptions = listOf(
    "yes" to "ஆம்",
    "no" to "இல்லை",
    "expert" to "Expert review",
    "unknown" to "தெரியவில்லை",
    "na" to "பொருந்தாது"
  )

  val maintenanceOptions = listOf(
    "Not required", "Needs inspection", "Maintenance pending", "Completed", "Unknown"
  )

  val locationSources = listOf("GPS", "Manual", "Unknown")

  val photoSlots = listOf(
    Triple("full", "முழு கம்பம்", "Full pole"),
    Triple("number", "கம்ப எண்", "Pole number"),
    Triple("base", "அடிப்பகுதி", "Base condition"),
    Triple("damage", "சேதப் பகுதி", "Damage")
  )
}
