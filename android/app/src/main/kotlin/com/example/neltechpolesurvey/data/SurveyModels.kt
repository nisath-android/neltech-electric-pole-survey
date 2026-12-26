package com.example.neltechpolesurvey.data

enum class PoleType(val key: String, val en: String, val ta: String) {
  CONCRETE("concrete", "Concrete Pole", "கான்கிரீட் கம்பம்"),
  TRANSFORMER("transformer", "Transformer", "டிரான்ஸ்பார்மர் கம்பம்"),
  WOODEN("wooden", "Wooden Pole", "மரக்கம்பம்"),
  STREETLIGHT("streetlight", "Street Light", "தெருவிளக்கு கம்பம்")
}

data class AppConfigInfo(
  val published: Boolean = true,
  val unpublishMsg: String = "",
  val latestVersionCode: Int = 2,
  val latestVersionName: String = "2.1.0",
  val updateApkUrl: String = "",
  val updateNotes: String = ""
)

data class UserSession(
  val role: String, // SURVEYOR | ADMIN
  val surveyorId: String = "",
  val name: String = "",
  val phone: String = "",
  val email: String = "",
  val deviceModel: String = "",
  val deviceOs: String = "",
  val appVersion: String = "",
  val adminPin: String = "",
  val deviceId: String = ""
)

data class MapPoleMarker(
  val poleId: String,
  val poleType: String,
  val lat: Double,
  val lng: Double,
  val isOwn: Boolean = false,
  val isPendingOffline: Boolean = false
)

data class NearbyPoleMatch(
  val poleId: String,
  val poleType: String,
  val distanceMeters: Double,
  val isOwn: Boolean = false,
  val address: String = ""
)

data class SalaryInfo(
  val monthlySalary: Double = 0.0,
  val paidSalary: Double = 0.0,
  val pendingSalary: Double = 0.0,
  val salaryNote: String = "",
  val lastPaidAt: String = ""
)

data class GiftWallet(
  val lifetimeEarned: Double = 0.0,
  val reservedAmount: Double = 0.0,
  val spentAmount: Double = 0.0,
  val availableBalance: Double = 0.0
)

data class GiftOrderItem(
  val giftRequestId: String,
  val surveyorName: String = "",
  val platform: String,
  val productUrl: String,
  val productName: String,
  val reservedAmount: Double,
  val actualPaidAmount: Double = 0.0,
  val receiverName: String = "",
  val receiverMobile: String = "",
  val deliveryAddress: String = "",
  val deliveryPincode: String = "",
  val orderStatus: String,
  val externalOrderId: String = "",
  val trackingUrl: String = "",
  val expectedDelivery: String = "",
  val deliveryOtpAvailable: Boolean = false,
  val deliveryOtp: String = "",
  val statusSource: String = "ADMIN",
  val adminRemarks: String = ""
)

data class AppNotificationItem(
  val id: String,
  val title: String,
  val message: String,
  val eventType: String = "",
  val isRead: Boolean = false,
  val createdAt: String = ""
)

data class SurveyHistoryItem(
  val surveyId: String,
  val poleId: String,
  val poleType: String,
  val address: String,
  val lat: Double,
  val lng: Double,
  val accuracy: String = "",
  val stepCount: String = "",
  val giftInr: Double = 0.0,
  val createdAt: String = "",
  val pendingSync: Boolean = false
)

data class OfflinePendingSurvey(
  val surveyId: String,
  val surveyorId: String,
  val surveyorName: String,
  val localPoleId: String,
  val poleType: String,
  val lat: Double,
  val lng: Double,
  val accuracy: String,
  val street: String,
  val area: String,
  val village: String,
  val pincode: String,
  val district: String,
  val formattedAddress: String,
  val stepCount: Int,
  val stepDelta: Int,
  val isMockLocation: Boolean,
  val createdAt: String,
  val altitudeMeters: Double? = null,
  val provider: String = "fused",
  val sampleCount: Int = 1,
  val satellitesUsed: Int? = null,
  val dualFrequencyDetected: Boolean? = null,
  val speedMps: Float = 0f,
  val locationAgeMs: Long = 0L,
  val locationQuality: String = "GOOD",
  val captureDurationMs: Long = 0L,
  val hybridUsed: Boolean = false,
  val isRapidSurvey: Boolean = false
)

data class AdminDeviceInfo(
  val deviceId: String,
  val deviceModel: String = "",
  val deviceOs: String = "",
  val identifier: String = "",
  val loginAt: String = "",
  val lastSeenAt: String = ""
)

data class ChatMessageItem(
  val id: String,
  val threadId: String = "",
  val surveyorId: String = "",
  val surveyorName: String = "",
  val senderRole: String = "SURVEYOR", // SURVEYOR | ADMIN
  val senderName: String = "",
  val message: String = "",
  val isRead: Boolean = false,
  val createdAt: String = ""
)

data class ChatThreadSummary(
  val threadId: String,
  val surveyorId: String,
  val surveyorName: String,
  val lastMessage: String = "",
  val lastSenderRole: String = "SURVEYOR",
  val lastAt: String = "",
  val unreadCount: Int = 0
)

data class SurveyorDashboardData(
  val totalPoles: Int = 0,
  val todayPoles: Int = 0,
  val todayGift: Double = 0.0,
  val salary: SalaryInfo = SalaryInfo(),
  val wallet: GiftWallet = GiftWallet(),
  val orders: List<GiftOrderItem> = emptyList(),
  val notifications: List<AppNotificationItem> = emptyList(),
  val unreadNotifications: Int = 0,
  val unreadChatCount: Int = 0,
  val active: Boolean = true,
  val history: List<SurveyHistoryItem> = emptyList(),
  val appConfig: AppConfigInfo = AppConfigInfo(),
  val spinUsedToday: Boolean = false,
  val lastSpinTodayAmount: Double = 0.0
)

data class AdminSurveyorSummary(
  val surveyorId: String,
  val name: String,
  val phone: String,
  val email: String = "",
  val deviceModel: String = "",
  val deviceOs: String = "",
  val appVersion: String = "",
  val active: Boolean = true,
  val poleCount: Int,
  val monthlySalary: Double,
  val paidSalary: Double,
  val pendingSalary: Double,
  val salaryNote: String,
  val giftBalance: Double
)

data class AdminOverviewData(
  val totalPoles: Int = 0,
  val todayPoles: Int = 0,
  val totalSurveyors: Int = 0,
  val pendingSalaryTotal: Double = 0.0,
  val pendingGiftOrders: Int = 0,
  val maxAdminDevices: Int = 3,
  val adminDevices: List<AdminDeviceInfo> = emptyList(),
  val unreadChatCount: Int = 0,
  val chatThreads: List<ChatThreadSummary> = emptyList(),
  val surveyors: List<AdminSurveyorSummary> = emptyList(),
  val markers: List<MapPoleMarker> = emptyList(),
  val orders: List<GiftOrderItem> = emptyList(),
  val appConfig: AppConfigInfo = AppConfigInfo()
)

data class DeliveryAddressBook(
  val receiverName: String = "",
  val receiverMobile: String = "",
  val deliveryAddress: String = "",
  val deliveryPincode: String = ""
)
