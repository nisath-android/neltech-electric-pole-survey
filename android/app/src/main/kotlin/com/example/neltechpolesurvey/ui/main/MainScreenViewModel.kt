package com.example.neltechpolesurvey.ui.main

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.neltechpolesurvey.MainActivity
import com.neltech.polesurvey.R
import com.example.neltechpolesurvey.data.AdminDeviceInfo
import com.example.neltechpolesurvey.data.AdminOverviewData
import com.example.neltechpolesurvey.data.ApkUpdater
import com.example.neltechpolesurvey.data.AppConfigInfo
import com.example.neltechpolesurvey.data.ChatMessageItem
import com.example.neltechpolesurvey.data.ChatThreadSummary
import com.example.neltechpolesurvey.data.DeliveryAddressBook
import com.neltech.polesurvey.BuildConfig
import com.example.neltechpolesurvey.data.FastLocationFix
import com.example.neltechpolesurvey.data.GiftOrderItem
import com.example.neltechpolesurvey.data.HybridLocationMath
import com.example.neltechpolesurvey.data.MapPoleMarker
import com.example.neltechpolesurvey.data.NearbyPoleMatch
import com.example.neltechpolesurvey.data.OfflinePendingSurvey
import com.example.neltechpolesurvey.data.PoleType
import com.example.neltechpolesurvey.data.QrCodeHelper
import com.example.neltechpolesurvey.data.StepSensorSnapshot
import com.example.neltechpolesurvey.data.SurveyHistoryItem
import com.example.neltechpolesurvey.data.SurveyRepository
import com.example.neltechpolesurvey.data.SurveyorDashboardData
import com.example.neltechpolesurvey.data.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class GeneratedQrUiState(
  val surveyId: String,
  val poleId: String,
  val fiveDigitCode: String,
  val lat: Double,
  val lng: Double,
  val bitmap: Bitmap,
  val isUploading: Boolean = true,
  val driveSaved: Boolean = false,
  val driveUrl: String = "",
  val uploadError: String = ""
)

data class ScannedQrDistanceState(
  val poleId: String,
  val fiveDigitCode: String,
  val qrLat: Double,
  val qrLng: Double,
  val myLat: Double? = null,
  val myLng: Double? = null,
  val distanceMeters: Double? = null,
  val isLocating: Boolean = true,
  val error: String = ""
)

data class RapidSavedItem(
  val surveyId: String,
  val poleId: String,
  val poleType: String,
  val lat: Double,
  val lng: Double,
  val giftInr: Double,
  val fiveDigitCode: String,
  val isPendingOffline: Boolean
)

class MainScreenViewModel(
  private val appContext: Context,
  val repo: SurveyRepository
) : ViewModel() {

  var session by mutableStateOf(repo.getSession())
    private set

  var lang by mutableStateOf(repo.getLanguage())
    private set

  var surveyorPage by mutableStateOf(0) // 0 = Survey, 1 = Dashboard
    private set

  var adminPage by mutableStateOf(0) // 0 = Overview, 1 = Gift Orders
    private set

  var isLoggingIn by mutableStateOf(false)
    private set

  // 0 = Mobile/Role Input, 1 = PIN Verification (Existing), 2 = New Registration (Name + PIN)
  var loginFlowStep by mutableStateOf(0)
    private set

  var loginPhoneDraft by mutableStateOf("")
    private set

  var loginExistingNameHint by mutableStateOf("")
    private set

  var loginIsAdminMatch by mutableStateOf(false)
    private set

  var showDisclaimerDialog by mutableStateOf(!repo.isDisclaimerAccepted() && session == null)
    private set

  var locationIntervalSec by mutableStateOf(repo.getGpsIntervalSec())
    private set

  var hybridEngineEnabled by mutableStateOf(repo.getHybridEngineEnabled())
    private set

  var lastAutoSaveLabel by mutableStateOf(repo.getLastAutoLocationSummary())
    private set

  var focusedMapPole by mutableStateOf<SurveyHistoryItem?>(null)
    private set

  var showSpinWheelDialog by mutableStateOf(false)
    private set

  var pendingSpinSurveyId by mutableStateOf<String?>(null)
    private set

  var isSpinningReward by mutableStateOf(false)
    private set

  var spinUsedToday by mutableStateOf(session?.let { repo.isSpinUsedTodayLocal(it) } ?: false)
    private set

  var generatedQrState by mutableStateOf<GeneratedQrUiState?>(null)
    private set

  var scannedQrState by mutableStateOf<ScannedQrDistanceState?>(null)
    private set

  var isRapidSurveyMode by mutableStateOf(false)
    private set

  var rapidSavedCount by mutableStateOf(0)
    private set

  var rapidLastSavedLabel by mutableStateOf("")
    private set

  var rapidPoleType by mutableStateOf(PoleType.CONCRETE)
    private set

  var rapidVolumeTriggerEnabled by mutableStateOf(true)
    private set

  var rapidRecentSaved by mutableStateOf<List<RapidSavedItem>>(emptyList())
    private set

  var rapidVoiceTick by mutableStateOf(0)
    private set

  var rapidVoiceText by mutableStateOf("")
    private set

  var isDeletingSurvey by mutableStateOf(false)
    private set

  private var lastRapidGeocodeMs = 0L
  private var lastRapidGeocodeLat = 0.0
  private var lastRapidGeocodeLng = 0.0

  private var spinPendingAfterQr = false

  var voiceGuidanceEnabled by mutableStateOf(true)
    private set

  var voicePromptTick by mutableStateOf(0)
    private set

  var nextPoleSerial by mutableStateOf(repo.getCachedNextPole())
    private set

  var autoSyncEnabled by mutableStateOf(repo.getAutoSyncEnabled())
    private set

  var isOnlineNow by mutableStateOf(repo.isNetworkAvailable())
    private set

  var currentFix by mutableStateOf<FastLocationFix?>(null)
    private set

  var detectedAddress by mutableStateOf("")
    private set

  var addressParts by mutableStateOf(SurveyRepository.ReverseAddr())
    private set

  var isLocating by mutableStateOf(false)
    private set

  var stepSnapshot by mutableStateOf(StepSensorSnapshot())
    private set

  private var lastSubmittedSteps = 0

  var selectedPoleType by mutableStateOf<PoleType?>(null)
    private set

  var duplicateMatch by mutableStateOf<NearbyPoleMatch?>(null)
    private set

  var isSubmitting by mutableStateOf(false)
    private set

  var isSyncing by mutableStateOf(false)
    private set

  var offlineQueue by mutableStateOf(repo.getOfflineQueue())
    private set

  var mapMarkers by mutableStateOf(repo.getCachedMarkers())
    private set

  var dashboardData by mutableStateOf(session?.name?.let { repo.getCachedDashboard(it) })
    private set

  var adminData by mutableStateOf<AdminOverviewData?>(null)
    private set

  var deliveryBook by mutableStateOf(repo.getDeliveryAddress())
    private set

  var appConfig by mutableStateOf(AppConfigInfo())
    private set

  var isUnpublishedPaused by mutableStateOf(false)
    private set

  var isBlockedByAdmin by mutableStateOf(false)
    private set

  var unreadChatCount by mutableStateOf(0)
    private set

  var chatMessages by mutableStateOf<List<ChatMessageItem>>(emptyList())
    private set

  var chatThreads by mutableStateOf<List<ChatThreadSummary>>(emptyList())
    private set

  var isLoadingChat by mutableStateOf(false)
    private set

  var isSendingChat by mutableStateOf(false)
    private set

  var isSavingProfile by mutableStateOf(false)
    private set

  var unpublishReason by mutableStateOf("")
    private set

  var updateDownloadProgress by mutableStateOf<Int?>(null)
    private set

  var toastMessage by mutableStateOf<String?>(null)
    private set

  var pendingSharedLink by mutableStateOf<String?>(null)

  init {
    val cur = session
    if (cur != null && cur.appVersion != BuildConfig.VERSION_NAME) {
      val upgraded = cur.copy(appVersion = BuildConfig.VERSION_NAME)
      repo.saveSession(upgraded)
      session = upgraded
    }
    checkAppStatus(showToastIfLive = false)
    refreshAfterSession()
    startNotificationPolling()
  }

  private fun t(en: String, ta: String): String = if (lang == "ta") ta else en

  fun toggleLang() {
    lang = if (lang == "ta") "en" else "ta"
    repo.setLanguage(lang)
  }

  fun setSurveyorTab(tab: Int) {
    surveyorPage = tab.coerceIn(0, 1)
    if (tab == 1) refreshSurveyorDashboard(silent = true)
  }

  fun setAdminTab(tab: Int) {
    adminPage = tab.coerceIn(0, 1)
  }

  fun selectPoleType(pt: PoleType) {
    selectedPoleType = pt
  }

  fun updateStepSnapshot(snap: StepSensorSnapshot) {
    stepSnapshot = snap
  }

  fun dismissToast() { toastMessage = null }
  fun showToast(msg: String) { toastMessage = msg }

  fun resetLoginStep() {
    loginFlowStep = 0
    loginExistingNameHint = ""
    loginIsAdminMatch = false
  }

  fun dismissDisclaimer() {
    repo.markDisclaimerAccepted()
    showDisclaimerDialog = false
  }

  fun setGpsIntervalSec(sec: Int) {
    repo.setGpsIntervalSec(sec)
    locationIntervalSec = repo.getGpsIntervalSec()
  }

  fun toggleHybridEngine(enabled: Boolean) {
    repo.setHybridEngineEnabled(enabled)
    hybridEngineEnabled = enabled
  }

  fun focusHistoryPoleOnMap(item: SurveyHistoryItem) {
    focusedMapPole = item
    surveyorPage = 0
  }

  fun clearFocusedMapPole() {
    focusedMapPole = null
  }

  fun openManualSpinWheel() {
    val s = session ?: return
    val used = spinUsedToday || repo.isSpinUsedTodayLocal(s) || (dashboardData?.spinUsedToday == true)
    if (used) {
      spinUsedToday = true
      toastMessage = t(
        "Spin & Win can only be used once per day. Come back tomorrow!",
        "ஒரு நாளைக்கு ஒரு முறை மட்டுமே Spin & Win பயன்படுத்த முடியும்!"
      )
      return
    }
    pendingSpinSurveyId = null
    showSpinWheelDialog = true
  }

  fun dismissSpinWheel() {
    showSpinWheelDialog = false
    pendingSpinSurveyId = null
  }

  fun dismissGeneratedQr() {
    generatedQrState = null
    if (spinPendingAfterQr) {
      spinPendingAfterQr = false
      showSpinWheelDialog = true
    }
  }

  fun handleScannedQrText(rawText: String): Boolean {
    val parsed = QrCodeHelper.parseQrPayload(rawText)
    if (parsed == null) {
      toastMessage = t("Invalid Pole QR Code — no location found.", "செல்லாத மின்கம்ப QR குறியீடு — இடம் இதில் இல்லை.")
      return false
    }
    val cur = currentFix
    val dist = if (cur != null) {
      HybridLocationMath.haversineMeters(parsed.lat, parsed.lng, cur.lat, cur.lng)
    } else null
    scannedQrState = ScannedQrDistanceState(
      poleId = parsed.poleId,
      fiveDigitCode = parsed.fiveDigitCode,
      qrLat = parsed.lat,
      qrLng = parsed.lng,
      myLat = cur?.lat,
      myLng = cur?.lng,
      distanceMeters = dist,
      isLocating = true
    )
    return true
  }

  fun updateScannedQrWithLocation(fix: FastLocationFix) {
    val cur = scannedQrState ?: return
    val dist = HybridLocationMath.haversineMeters(cur.qrLat, cur.qrLng, fix.lat, fix.lng)
    scannedQrState = cur.copy(
      myLat = fix.lat,
      myLng = fix.lng,
      distanceMeters = dist,
      isLocating = false,
      error = ""
    )
  }

  fun failScannedQrLocation(err: String) {
    val cur = scannedQrState ?: return
    scannedQrState = cur.copy(isLocating = false, error = err)
  }

  fun dismissScannedQr() {
    scannedQrState = null
  }

  fun enterRapidSurveyMode() {
    rapidPoleType = PoleType.CONCRETE
    selectedPoleType = PoleType.CONCRETE
    rapidSavedCount = 0
    rapidLastSavedLabel = ""
    isRapidSurveyMode = true
  }

  fun exitRapidSurveyMode() {
    isRapidSurveyMode = false
  }

  fun selectRapidPoleType(pt: PoleType) {
    rapidPoleType = pt
    selectedPoleType = pt
  }

  fun toggleRapidVolumeTrigger() {
    rapidVolumeTriggerEnabled = !rapidVolumeTriggerEnabled
  }

  fun toggleAutoSync(enabled: Boolean) {
    repo.setAutoSyncEnabled(enabled)
    autoSyncEnabled = enabled
    if (enabled && offlineQueue.isNotEmpty() && repo.isNetworkAvailable()) {
      syncOfflineQueue(silent = false)
    }
  }

  fun updateConnectivityState(online: Boolean) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      isOnlineNow = online
      if (online && autoSyncEnabled && offlineQueue.isNotEmpty() && session?.role == "SURVEYOR") {
        syncOfflineQueue(silent = true)
      }
    }
  }

  private fun saveSurveyOfflineFirst(item: OfflinePendingSurvey, str: UiStrings, isRapid: Boolean) {
    val updated = offlineQueue + item
    repo.saveOfflineQueue(updated)
    offlineQueue = updated
    lastSubmittedSteps = stepSnapshot.totalSteps
    val nextLocal = repo.incrementPoleCode(item.localPoleId)
    nextPoleSerial = nextLocal
    repo.saveCachedNextPole(nextLocal)
    if (isRapid) {
      rapidSavedCount += 1
      rapidLastSavedLabel = t(
        "💾 ${item.localPoleId} Saved Offline (${updated.size} pending)",
        "💾 ${item.localPoleId} போனில் சேமித்தது (${updated.size} நிலுவை)"
      )
      rapidRecentSaved = (listOf(
        RapidSavedItem(
          surveyId = item.surveyId,
          poleId = item.localPoleId,
          poleType = item.poleType,
          lat = item.lat,
          lng = item.lng,
          giftInr = 0.0,
          fiveDigitCode = "",
          isPendingOffline = true
        )
      ) + rapidRecentSaved).take(15)
      duplicateMatch = NearbyPoleMatch(item.localPoleId, item.poleType, 0.0, true)
      toastMessage = rapidLastSavedLabel
      emitRapidVoice("${item.localPoleId} ${str.voiceSavedSuffix}")
    } else {
      toastMessage = if (!autoSyncEnabled) str.savedOfflineAutoOffMsg
      else t("Saved Offline — Will auto-sync when online", "ஆஃப்லைனில் சேமிக்கப்பட்டது — இணையம் வந்ததும் தானாக இணையும்")
      resetFormAfterSubmit()
    }
  }

  private fun emitRapidVoice(msg: String) {
    rapidVoiceText = msg
    rapidVoiceTick++
  }

  fun onRapidLocationTick(fix: FastLocationFix) {
    currentFix = fix
    isLocating = false
    val s = session ?: return
    val rapidExtraMarkers = rapidRecentSaved.map {
      MapPoleMarker(it.poleId, it.poleType, it.lat, it.lng, isOwn = true, isPendingOffline = it.isPendingOffline)
    }
    // Instant local 10m duplicate check on every live tick (no network wait)
    val instantLocalDup = repo.checkLocalNearbyDuplicate(fix.lat, fix.lng, rapidExtraMarkers)
    if (instantLocalDup != null) {
      duplicateMatch = instantLocalDup
    }
    val now = System.currentTimeMillis()
    val movedM = if (lastRapidGeocodeLat == 0.0) 999.0
      else HybridLocationMath.haversineMeters(lastRapidGeocodeLat, lastRapidGeocodeLng, fix.lat, fix.lng)
    if (now - lastRapidGeocodeMs >= 2500L || movedM >= 6.0) {
      lastRapidGeocodeMs = now
      lastRapidGeocodeLat = fix.lat
      lastRapidGeocodeLng = fix.lng
      viewModelScope.launch {
        val addr = repo.reverseGeocode(fix.lat, fix.lng)
        addressParts = addr
        detectedAddress = addr.formatted
        repo.saveLastAutoLocation(fix.lat, fix.lng, fix.accuracyMeters, addr.formatted)
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        lastAutoSaveLabel = "$ts · ${addr.formatted}"
        val remoteDup = repo.checkNearbyDuplicate(fix.lat, fix.lng, s)
        duplicateMatch = remoteDup ?: repo.checkLocalNearbyDuplicate(fix.lat, fix.lng, rapidExtraMarkers)
      }
    }
  }

  fun submitRapidConcreteSurvey() {
    val s = session ?: return
    val fix = currentFix
    val str = AppStrings.forLang(lang)
    if (fix == null) {
      toastMessage = str.gettingFastGps
      emitRapidVoice(str.voiceNoGpsMsg)
      return
    }
    if (hybridEngineEnabled && fix.accuracyMeters > 25f) {
      toastMessage = str.accWaitSub
      emitRapidVoice(str.voiceNoGpsMsg)
      return
    }
    val rapidExtraMarkers = rapidRecentSaved.map {
      MapPoleMarker(it.poleId, it.poleType, it.lat, it.lng, isOwn = true, isPendingOffline = it.isPendingOffline)
    }
    val immediateDup = duplicateMatch ?: repo.checkLocalNearbyDuplicate(fix.lat, fix.lng, rapidExtraMarkers)
    if (immediateDup != null) {
      duplicateMatch = immediateDup
      toastMessage = t("Already registered nearby — re-survey blocked", "அருகிலேயே ஏற்கனவே உள்ளது — மீண்டும் எடுக்க முடியாது")
      emitRapidVoice(str.voiceDupBlockedMsg)
      return
    }
    if (isSubmitting) return

    val chosenPole = rapidPoleType
    selectedPoleType = chosenPole
    viewModelScope.launch {
      isSubmitting = true
      val stepDelta = (stepSnapshot.totalSteps - lastSubmittedSteps).coerceAtLeast(0)
      val item = OfflinePendingSurvey(
        surveyId = "EP-${System.currentTimeMillis().toString(36).uppercase()}-${(100..999).random()}",
        surveyorId = s.surveyorId,
        surveyorName = s.name,
        localPoleId = nextPoleSerial,
        poleType = chosenPole.key,
        lat = fix.lat,
        lng = fix.lng,
        accuracy = "${"%.1f".format(fix.accuracyMeters)}",
        street = addressParts.street,
        area = addressParts.area,
        village = addressParts.village,
        pincode = addressParts.pincode,
        district = addressParts.district,
        formattedAddress = detectedAddress.ifBlank { "${"%.5f".format(fix.lat)}, ${"%.5f".format(fix.lng)}" },
        stepCount = stepSnapshot.totalSteps,
        stepDelta = stepDelta,
        isMockLocation = fix.isMock,
        createdAt = nowIso(),
        altitudeMeters = fix.altitudeMeters,
        provider = fix.provider,
        sampleCount = fix.sampleCount,
        satellitesUsed = fix.satellitesUsed,
        dualFrequencyDetected = fix.dualFrequencyDetected,
        speedMps = fix.speedMps,
        locationAgeMs = fix.locationAgeMs,
        locationQuality = fix.locationQuality,
        captureDurationMs = fix.captureDurationMs,
        hybridUsed = fix.hybridUsed,
        isRapidSurvey = true
      )
      val shouldSyncNow = autoSyncEnabled && repo.isNetworkAvailable()
      if (!shouldSyncNow) {
        saveSurveyOfflineFirst(item, str, isRapid = true)
        isSubmitting = false
        return@launch
      }
      try {
        val out = repo.submitSurvey(item, s.email)
        if (!out.ok) {
          if (out.unpublished) {
            isUnpublishedPaused = true
            isRapidSurveyMode = false
            unpublishReason = out.error.ifBlank { t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது") }
            return@launch
          }
          if (out.duplicate) {
            duplicateMatch = NearbyPoleMatch(out.poleId.ifBlank { "Registered" }, chosenPole.key, 0.0, false)
            toastMessage = t("Already surveyed nearby", "அருகிலேயே ஏற்கனவே கணக்கெடுக்கப்பட்டது")
            emitRapidVoice(str.voiceDupBlockedMsg)
            return@launch
          }
          throw IllegalStateException(out.error.ifBlank { t("Network error", "இணையப் பிழை") })
        }
        lastSubmittedSteps = stepSnapshot.totalSteps
        if (out.nextPoleId.isNotBlank()) {
          nextPoleSerial = out.nextPoleId
          repo.saveCachedNextPole(out.nextPoleId)
        }
        rapidSavedCount += 1
        val savedPoleId = out.poleId.ifBlank { item.localPoleId }
        val code5 = out.fiveDigitCode.ifBlank { (10000..99999).random().toString() }
        val qrContent = out.qrPayload.ifBlank { QrCodeHelper.buildQrContent(savedPoleId, code5, fix.lat, fix.lng) }
        val giftStr = "+₹${"%.2f".format(out.giftAwarded)}"
        rapidLastSavedLabel = t(
          "✓ $savedPoleId Saved! $giftStr Gift · QR #$code5",
          "✓ $savedPoleId சேமிக்கப்பட்டது! $giftStr பரிசு · QR #$code5"
        )
        rapidRecentSaved = (listOf(
          RapidSavedItem(
            surveyId = item.surveyId,
            poleId = savedPoleId,
            poleType = chosenPole.key,
            lat = fix.lat,
            lng = fix.lng,
            giftInr = out.giftAwarded,
            fiveDigitCode = code5,
            isPendingOffline = false
          )
        ) + rapidRecentSaved).take(15)
        mapMarkers = mapMarkers + MapPoleMarker(savedPoleId, chosenPole.key, fix.lat, fix.lng, isOwn = true)
        duplicateMatch = NearbyPoleMatch(savedPoleId, chosenPole.key, 0.0, true)
        toastMessage = rapidLastSavedLabel
        emitRapidVoice("$savedPoleId ${str.voiceSavedSuffix}")

        // Silently generate QR PNG on phone and upload to Drive & Sheet
        viewModelScope.launch {
          runCatching {
            val qrBmp = QrCodeHelper.generateLabeledQrBitmap(savedPoleId, code5, fix.lat, fix.lng)
            repo.uploadSurveyQrImage(item.surveyId, savedPoleId, code5, qrContent, QrCodeHelper.bitmapToPngBase64(qrBmp))
          }
        }
        refreshSurveyorDashboard(silent = true)
        refreshMapMarkers()
      } catch (_: Throwable) {
        saveSurveyOfflineFirst(item, str, isRapid = true)
      } finally {
        isSubmitting = false
      }
    }
  }

  fun deleteFalseSurvey(surveyId: String, poleId: String, isPendingOffline: Boolean, onDone: () -> Unit = {}) {
    val s = session ?: return
    val str = AppStrings.forLang(lang)
    if (isDeletingSurvey) return

    if (isPendingOffline) {
      val remaining = offlineQueue.filterNot {
        (surveyId.isNotBlank() && it.surveyId == surveyId) ||
          (poleId.isNotBlank() && it.localPoleId == poleId)
      }
      repo.saveOfflineQueue(remaining)
      offlineQueue = remaining
      rapidRecentSaved = rapidRecentSaved.filterNot {
        (surveyId.isNotBlank() && it.surveyId == surveyId) ||
          (poleId.isNotBlank() && it.poleId == poleId)
      }
      if (rapidSavedCount > 0) rapidSavedCount = (rapidSavedCount - 1).coerceAtLeast(0)
      if (rapidRecentSaved.firstOrNull() == null) rapidLastSavedLabel = ""
      duplicateMatch = null
      toastMessage = "${str.poleDeletedMsg} ($poleId)"
      onDone()
      return
    }

    viewModelScope.launch {
      isDeletingSurvey = true
      try {
        val out = repo.deleteSurvey(surveyId, poleId, s)
        if (!out.ok) {
          throw IllegalStateException(out.error.ifBlank { t("Delete failed", "நீக்க முடியவில்லை") })
        }
        val removedPole = out.deletedPoleId.ifBlank { poleId }
        val removedId = out.deletedSurveyId.ifBlank { surveyId }
        rapidRecentSaved = rapidRecentSaved.filterNot {
          (removedId.isNotBlank() && it.surveyId == removedId) ||
            (removedPole.isNotBlank() && it.poleId.equals(removedPole, ignoreCase = true))
        }
        mapMarkers = mapMarkers.filterNot { it.poleId.equals(removedPole, ignoreCase = true) }
        dashboardData = dashboardData?.let { d ->
          d.copy(
            history = d.history.filterNot {
              (removedId.isNotBlank() && it.surveyId == removedId) ||
                (removedPole.isNotBlank() && it.poleId.equals(removedPole, ignoreCase = true))
            }
          )
        }
        if (out.nextPoleId.isNotBlank()) nextPoleSerial = out.nextPoleId
        if (rapidSavedCount > 0) rapidSavedCount = (rapidSavedCount - 1).coerceAtLeast(0)
        if (rapidRecentSaved.isEmpty()) rapidLastSavedLabel = ""
        duplicateMatch = null
        toastMessage = "${str.poleDeletedMsg} ($removedPole)"
        refreshSurveyorDashboard(silent = true)
        refreshMapMarkers()
        onDone()
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Unable to delete survey", "கணக்கெடுப்பை நீக்க முடியவில்லை")
      } finally {
        isDeletingSurvey = false
      }
    }
  }

  fun submitSpinReward(rewardInr: Double, onDone: (Double) -> Unit = {}) {
    val s = session ?: return
    if (isSpinningReward) return
    viewModelScope.launch {
      isSpinningReward = true
      try {
        val credited = repo.spinGiftReward(s, pendingSpinSurveyId, rewardInr)
        spinUsedToday = true
        toastMessage = t(
          "Spin Gift Added: +₹${"%.2f".format(credited)}!",
          "சுழல் பரிசு சேர்க்கப்பட்டது: +₹${"%.2f".format(credited)}!"
        )
        refreshSurveyorDashboard(silent = true)
        onDone(credited)
      } catch (used: SurveyRepository.DailySpinUsedException) {
        spinUsedToday = true
        showSpinWheelDialog = false
        pendingSpinSurveyId = null
        toastMessage = t(
          "Spin & Win can only be used once per day. Come back tomorrow!",
          "ஒரு நாளைக்கு ஒரு முறை மட்டுமே Spin & Win பயன்படுத்த முடியும்!"
        )
        refreshSurveyorDashboard(silent = true)
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Spin failed — check internet", "சுழல் தோல்வி — இணையத்தைச் சரிபார்க்கவும்")
      } finally {
        isSpinningReward = false
      }
    }
  }

  fun handleGoogleAccountChosen(email: String, onNeedsPassword: (String) -> Unit) {
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isBlank()) return
    val autoName = cleanEmail.substringBefore("@")
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val lookup = runCatching { repo.checkSurveyorAccount("", cleanEmail) }
          .getOrElse { err ->
            if (err is SurveyRepository.AppUnpublishedException) throw err
            SurveyRepository.AccountLookupResult(exists = false, name = autoName, active = true, isAdmin = false)
          }
        if (lookup.isAdmin) {
          isLoggingIn = false
          onNeedsPassword(cleanEmail)
        } else {
          isLoggingIn = false
          loginSurveyor(autoName, "", "", cleanEmail)
        }
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது")
        isLoggingIn = false
      } catch (tErr: Throwable) {
        isLoggingIn = false
        toastMessage = tErr.message ?: t("Google Sign-In failed", "Google உள்நுழைவு தோல்வி")
      }
    }
  }

  fun toggleVoiceGuidance() {
    voiceGuidanceEnabled = !voiceGuidanceEnabled
    if (voiceGuidanceEnabled) voicePromptTick++
  }

  fun triggerVoicePrompt() {
    if (voiceGuidanceEnabled) voicePromptTick++
  }

  fun beginSurveyorPhoneStep(input: String) {
    val trimmed = input.trim()
    val isEmailInput = trimmed.contains("@")
    val cleanEmail = if (isEmailInput) trimmed.lowercase() else ""
    val cleanPhone = if (isEmailInput) "" else trimmed.filter { it.isDigit() }.takeLast(10)
    if (!isEmailInput && cleanPhone.length < 10) {
      toastMessage = t("Enter valid 10-digit mobile number or email", "சரியான 10 இலக்க கைபேசி எண் அல்லது மின்னஞ்சலை உள்ளிடவும்")
      return
    }
    loginPhoneDraft = if (isEmailInput) cleanEmail else cleanPhone
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val lookup = runCatching { repo.checkSurveyorAccount(cleanPhone, cleanEmail) }.getOrElse { err ->
          if (err is SurveyRepository.AppUnpublishedException) throw err
          SurveyRepository.AccountLookupResult(exists = true, name = "", active = true, isAdmin = false)
        }
        if (!lookup.active) {
          toastMessage = t("Account deactivated by Admin.", "நிர்வாகியால் கணக்கு முடக்கப்பட்டுள்ளது.")
          return@launch
        }
        loginIsAdminMatch = lookup.isAdmin
        if (lookup.exists || lookup.isAdmin) {
          loginExistingNameHint = lookup.name
          loginFlowStep = 1
        } else {
          loginExistingNameHint = ""
          loginFlowStep = 2
        }
        triggerVoicePrompt()
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது")
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Unable to verify account", "கணக்கைச் சரிபார்க்க முடியவில்லை")
      } finally {
        isLoggingIn = false
      }
    }
  }

  fun loginSurveyor(name: String, phone: String, pin: String, email: String = "") {
    val rawPhone = phone.trim()
    val cleanEmail = email.trim().lowercase().ifBlank { if (rawPhone.contains("@")) rawPhone.lowercase() else "" }
    val cleanPhone = if (rawPhone.contains("@")) "" else rawPhone.filter { it.isDigit() }.takeLast(10)
    val cleanPin = pin.trim()
    val cleanName = name.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { loginExistingNameHint } }
    if (cleanEmail.isBlank() && cleanPhone.length < 10 && cleanName.isBlank()) {
      toastMessage = t("Enter your mobile number or sign in with Google", "கைபேசி எண் அல்லது Google மூலம் நுழையவும்")
      return
    }
    if ((cleanEmail.isBlank() || loginIsAdminMatch) && cleanPin.length < 4) {
      toastMessage = t("Enter PIN or Password", "PIN அல்லது கடவுச்சொல்லை உள்ளிடவும்")
      return
    }
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val dev = repo.deviceTelemetry()
        val s = runCatching { repo.loginSurveyor(cleanName, cleanPhone, cleanPin, cleanEmail) }
          .getOrElse { err ->
            if (err is SurveyRepository.AppUnpublishedException) throw err
            if (err is SurveyRepository.SurveyorBlockedException) throw err
            val msg = err.message.orEmpty()
            if (msg.contains("PIN", ignoreCase = true) ||
              msg.contains("password", ignoreCase = true) ||
              msg.contains("deactivated", ignoreCase = true) ||
              msg.contains("blocked", ignoreCase = true) ||
              msg.contains("register", ignoreCase = true) ||
              msg.contains("device", ignoreCase = true) ||
              msg.contains("Admin", ignoreCase = true)
            ) {
              throw err
            }
            UserSession(
              role = "SURVEYOR",
              name = cleanName.ifBlank { t("Surveyor", "கணக்கெடுப்பாளர்") },
              phone = cleanPhone,
              email = cleanEmail,
              deviceModel = dev["deviceModel"].orEmpty(),
              deviceOs = dev["deviceOs"].orEmpty(),
              appVersion = dev["appVersion"].orEmpty()
            )
          }
        isUnpublishedPaused = false
        isBlockedByAdmin = false
        loginFlowStep = 0
        loginIsAdminMatch = false
        repo.saveSession(s)
        session = s
        if (s.role != "ADMIN") {
          deliveryBook = repo.getDeliveryAddress()
        }
        refreshAfterSession()
      } catch (b: SurveyRepository.SurveyorBlockedException) {
        toastMessage = t("Your account is blocked by Admin.", "உங்கள் கணக்கு நிர்வாகியால் முடக்கப்பட்டுள்ளது.")
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது")
      } catch (tErr: Throwable) {
        toastMessage = if (tErr.message?.contains("Incorrect PIN", ignoreCase = true) == true) {
          t("Incorrect PIN. Please try again.", "தவறான PIN எண். மீண்டும் முயற்சிக்கவும்.")
        } else {
          tErr.message ?: t("Login failed", "உள்நுழைவு தோல்வியடைந்தது")
        }
      } finally {
        isLoggingIn = false
      }
    }
  }

  fun loginAdmin(adminPin: String, identifier: String = "", email: String = "") {
    if (adminPin.isBlank()) {
      toastMessage = t("Enter Admin Password", "நிர்வாகி கடவுச்சொல்லை உள்ளிடவும்")
      return
    }
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val s = repo.loginAdmin(adminPin.trim(), identifier.trim(), email.trim().lowercase())
        isUnpublishedPaused = false
        isBlockedByAdmin = false
        repo.saveSession(s)
        session = s
        refreshAfterSession()
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Invalid Admin credentials", "தவறான நிர்வாகி விவரங்கள்")
      } finally {
        isLoggingIn = false
      }
    }
  }

  fun switchToAdminLoginFromPaused() {
    logout()
    isUnpublishedPaused = false
  }

  fun checkAppStatus(showToastIfLive: Boolean = true) {
    viewModelScope.launch {
      runCatching { repo.fetchAppConfig() }
        .onSuccess { cfg ->
          applyAppConfig(cfg)
          if (showToastIfLive && cfg.published && isUnpublishedPaused) {
            isUnpublishedPaused = false
            toastMessage = t("App is LIVE again!", "செயலி மீண்டும் பயன்பாட்டில் உள்ளது!")
            refreshAfterSession()
          }
        }
    }
  }

  private fun applyAppConfig(cfg: AppConfigInfo) {
    appConfig = cfg
    if (!cfg.published && session?.role != "ADMIN") {
      isUnpublishedPaused = true
      unpublishReason = cfg.unpublishMsg.ifBlank { "App is paused by Admin. Please check back later." }
    } else {
      isUnpublishedPaused = false
    }
    if (cfg.updateApkUrl.isNotBlank() && cfg.latestVersionCode > BuildConfig.VERSION_CODE) {
      val updKey = "upd_v${cfg.latestVersionCode}"
      if (!repo.getSeenNotifIds().contains(updKey)) {
        postSystemNotification(
          title = "NelTech Update v${cfg.latestVersionName} Ready",
          message = (cfg.updateNotes.ifBlank { "Tap to install update directly (preserves existing data)." }),
          isUpdateNotification = true
        )
        repo.markNotifIdsSeen(listOf(updKey))
      }
    }
  }

  fun triggerDirectApkUpdate(explicitUrl: String? = null) {
    val url = explicitUrl ?: appConfig.updateApkUrl
    if (url.isBlank()) {
      toastMessage = t("No APK update link configured yet", "புதுப்பிப்பு இணைப்பு இன்னும் அமைக்கப்படவில்லை")
      return
    }
    if (updateDownloadProgress != null) return
    viewModelScope.launch {
      updateDownloadProgress = 0
      when (val res = ApkUpdater.downloadAndInstall(appContext, url) { pct -> updateDownloadProgress = pct }) {
        is ApkUpdater.UpdateResult.InstallerLaunched -> {
          toastMessage = t("Installer opened — tap Update to keep your data", "நிறுவி திறக்கப்பட்டது — தரவைப் பாதுகாக்க புதுப்பி என்பதைத் தட்டவும்")
        }
        is ApkUpdater.UpdateResult.PermissionRequested -> {
          toastMessage = t("Allow install permission once, then tap Install again", "நிறுவல் அனுமதியை வழங்கிவிட்டு மீண்டும் தட்டவும்")
        }
        is ApkUpdater.UpdateResult.Error -> {
          toastMessage = res.message
        }
      }
      updateDownloadProgress = null
    }
  }

  fun logout() {
    val prev = session
    repo.saveSession(null)
    session = null
    dashboardData = null
    adminData = null
    isBlockedByAdmin = false
    unreadChatCount = 0
    chatMessages = emptyList()
    chatThreads = emptyList()
    currentFix = null
    detectedAddress = ""
    duplicateMatch = null
    selectedPoleType = null
    if (prev?.role == "ADMIN" && prev.deviceId.isNotBlank()) {
      viewModelScope.launch { repo.logoutAdmin(prev.deviceId) }
    }
  }

  private fun refreshAfterSession() {
    val s = session ?: return
    if (s.role == "ADMIN") {
      refreshAdminOverview()
    } else {
      if (autoSyncEnabled && repo.isNetworkAvailable()) {
        syncOfflineQueue(silent = true)
      }
      refreshNextPole()
      refreshMapMarkers()
      refreshSurveyorDashboard(silent = true)
    }
  }

  private fun startNotificationPolling() {
    viewModelScope.launch {
      while (true) {
        delay(45_000L)
        val s = session
        if (s != null && s.role == "SURVEYOR") {
          refreshSurveyorDashboard(silent = true)
        }
      }
    }
  }

  fun onLocationFix(fix: FastLocationFix, isFinal: Boolean, silentToast: Boolean = false) {
    currentFix = fix
    if (isFinal) isLocating = false
    if (detectedAddress.isBlank()) {
      detectedAddress = "${"%.5f".format(fix.lat)}, ${"%.5f".format(fix.lng)}..."
    }
    if (!isFinal) return

    val s = session ?: return
    viewModelScope.launch {
      val addr = repo.reverseGeocode(fix.lat, fix.lng)
      addressParts = addr
      detectedAddress = addr.formatted
      repo.saveLastAutoLocation(fix.lat, fix.lng, fix.accuracyMeters, addr.formatted)
      val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
      lastAutoSaveLabel = "$ts · ${addr.formatted}"
      duplicateMatch = repo.checkNearbyDuplicate(fix.lat, fix.lng, s)
      refreshMapMarkers()
      if (!silentToast && duplicateMatch != null) {
        toastMessage = t(
          "Already Surveyed (${duplicateMatch?.poleId} · ${duplicateMatch?.distanceMeters}m)",
          "ஏற்கனவே கணக்கெடுக்கப்பட்டது (${duplicateMatch?.poleId} · ${duplicateMatch?.distanceMeters} மீ)"
        )
      }
    }
  }

  fun startLocating() {
    isLocating = true
    duplicateMatch = null
  }

  fun onLocationError(err: String) {
    isLocating = false
    toastMessage = err
  }

  fun submitCurrentSurvey() {
    val s = session ?: return
    val fix = currentFix ?: return
    val pole = selectedPoleType ?: return
    if (duplicateMatch != null) {
      toastMessage = t("Already registered nearby — re-survey blocked", "அருகிலேயே ஏற்கனவே உள்ளது — மீண்டும் எடுக்க முடியாது")
      return
    }
    if (isSubmitting) return

    viewModelScope.launch {
      isSubmitting = true
      val stepDelta = (stepSnapshot.totalSteps - lastSubmittedSteps).coerceAtLeast(0)
      val item = OfflinePendingSurvey(
        surveyId = "EP-${System.currentTimeMillis().toString(36).uppercase()}-${(100..999).random()}",
        surveyorId = s.surveyorId,
        surveyorName = s.name,
        localPoleId = nextPoleSerial,
        poleType = pole.key,
        lat = fix.lat,
        lng = fix.lng,
        accuracy = "${"%.1f".format(fix.accuracyMeters)}",
        street = addressParts.street,
        area = addressParts.area,
        village = addressParts.village,
        pincode = addressParts.pincode,
        district = addressParts.district,
        formattedAddress = detectedAddress,
        stepCount = stepSnapshot.totalSteps,
        stepDelta = stepDelta,
        isMockLocation = fix.isMock,
        createdAt = nowIso(),
        altitudeMeters = fix.altitudeMeters,
        provider = fix.provider,
        sampleCount = fix.sampleCount,
        satellitesUsed = fix.satellitesUsed,
        dualFrequencyDetected = fix.dualFrequencyDetected,
        speedMps = fix.speedMps,
        locationAgeMs = fix.locationAgeMs,
        locationQuality = fix.locationQuality,
        captureDurationMs = fix.captureDurationMs,
        hybridUsed = fix.hybridUsed
      )

      val str = AppStrings.forLang(lang)
      val shouldSyncNow = autoSyncEnabled && repo.isNetworkAvailable()
      if (!shouldSyncNow) {
        saveSurveyOfflineFirst(item, str, isRapid = false)
        isSubmitting = false
        return@launch
      }

      try {
        val out = repo.submitSurvey(item, s.email)
        if (!out.ok) {
          if (out.unpublished) {
            isUnpublishedPaused = true
            unpublishReason = out.error.ifBlank { t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது") }
            return@launch
          }
          if (out.duplicate) {
            duplicateMatch = NearbyPoleMatch(out.poleId.ifBlank { "Registered" }, pole.key, 0.0, false)
            toastMessage = t("Already surveyed nearby", "அருகிலேயே ஏற்கனவே கணக்கெடுக்கப்பட்டது")
            return@launch
          }
          throw IllegalStateException(out.error.ifBlank { t("Network error", "இணையப் பிழை") })
        }
        lastSubmittedSteps = stepSnapshot.totalSteps
        if (out.nextPoleId.isNotBlank()) {
          nextPoleSerial = out.nextPoleId
          repo.saveCachedNextPole(out.nextPoleId)
        }
        val code5 = out.fiveDigitCode.ifBlank { (10000..99999).random().toString() }
        val qrContent = out.qrPayload.ifBlank { QrCodeHelper.buildQrContent(out.poleId, code5, fix.lat, fix.lng) }
        val qrBmp = QrCodeHelper.generateLabeledQrBitmap(out.poleId, code5, fix.lat, fix.lng)
        val canSpin = out.spinAvailable && !spinUsedToday && !repo.isSpinUsedTodayLocal(s)
        spinPendingAfterQr = canSpin
        if (canSpin) pendingSpinSurveyId = item.surveyId
        generatedQrState = GeneratedQrUiState(
          surveyId = item.surveyId,
          poleId = out.poleId,
          fiveDigitCode = code5,
          lat = fix.lat,
          lng = fix.lng,
          bitmap = qrBmp,
          isUploading = true
        )
        toastMessage = t(
          "${out.poleId} Saved! QR #${code5} uploading to Drive...",
          "${out.poleId} சேமிக்கப்பட்டது! QR #${code5} Drive-இல் சேமிக்கப்படுகிறது..."
        )
        val b64 = QrCodeHelper.bitmapToPngBase64(qrBmp)
        viewModelScope.launch {
          runCatching {
            repo.uploadSurveyQrImage(item.surveyId, out.poleId, code5, qrContent, b64)
          }.onSuccess { url ->
            generatedQrState = generatedQrState?.let { st ->
              if (st.surveyId == item.surveyId) st.copy(isUploading = false, driveSaved = true, driveUrl = url) else st
            }
          }.onFailure { err ->
            generatedQrState = generatedQrState?.let { st ->
              if (st.surveyId == item.surveyId) st.copy(isUploading = false, driveSaved = false, uploadError = err.message ?: "Upload failed") else st
            }
          }
        }
        resetFormAfterSubmit()
        refreshSurveyorDashboard(silent = true)
        refreshMapMarkers()
      } catch (_: Throwable) {
        saveSurveyOfflineFirst(item, str, isRapid = false)
      } finally {
        isSubmitting = false
      }
    }
  }

  private fun resetFormAfterSubmit() {
    currentFix = null
    selectedPoleType = null
    duplicateMatch = null
    detectedAddress = ""
    addressParts = SurveyRepository.ReverseAddr()
  }

  fun syncOfflineQueue(silent: Boolean = false) {
    val queue = repo.getOfflineQueue()
    if (queue.isEmpty() || isSyncing) return
    viewModelScope.launch {
      isSyncing = true
      val remaining = mutableListOf<OfflinePendingSurvey>()
      var synced = 0
      for (item in queue) {
        try {
          val out = repo.submitSurvey(item, session?.email.orEmpty())
          if (out.ok) {
            synced++
            val code5 = out.fiveDigitCode.ifBlank { (10000..99999).random().toString() }
            val qrContent = out.qrPayload.ifBlank { QrCodeHelper.buildQrContent(out.poleId, code5, item.lat, item.lng) }
            runCatching {
              val bmp = QrCodeHelper.generateLabeledQrBitmap(out.poleId, code5, item.lat, item.lng)
              repo.uploadSurveyQrImage(item.surveyId, out.poleId, code5, qrContent, QrCodeHelper.bitmapToPngBase64(bmp))
            }
          } else if (out.unpublished) {
            remaining.add(item)
          } else if (!out.duplicate) {
            remaining.add(item)
          }
        } catch (_: Throwable) {
          remaining.add(item)
        }
      }
      repo.saveOfflineQueue(remaining)
      offlineQueue = remaining
      isSyncing = false
      if (synced > 0) {
        refreshNextPole()
        refreshMapMarkers()
        refreshSurveyorDashboard(silent = true)
        if (!silent) toastMessage = t("Synced $synced offline pole(s)!", "$synced நிலுவைக் கம்பங்கள் இணைக்கப்பட்டன!")
      } else if (!silent && remaining.isNotEmpty()) {
        toastMessage = t("Still offline — ${remaining.size} pending", "இணையம் இல்லை — ${remaining.size} நிலுவையில்")
      }
    }
  }

  fun refreshNextPole() {
    viewModelScope.launch {
      runCatching { repo.fetchNextPoleCode() }.onSuccess { nextPoleSerial = it }
    }
  }

  fun refreshMapMarkers() {
    val s = session ?: return
    viewModelScope.launch {
      runCatching {
        repo.fetchMapMarkers(s, currentFix?.lat, currentFix?.lng)
      }.onSuccess { mapMarkers = it }
    }
  }

  fun refreshSurveyorDashboard(silent: Boolean = false) {
    val s = session ?: return
    if (s.role != "SURVEYOR") return
    viewModelScope.launch {
      try {
        val data = repo.fetchSurveyorDashboard(s)
        dashboardData = data
        if (data.spinUsedToday) repo.markSpinUsedTodayLocal(s)
        spinUsedToday = data.spinUsedToday || repo.isSpinUsedTodayLocal(s)
        deliveryBook = repo.getDeliveryAddress()
        isBlockedByAdmin = !data.active
        unreadChatCount = data.unreadChatCount
        applyAppConfig(data.appConfig)
        val seen = repo.getSeenNotifIds()
        val unseen = data.notifications.filter { !it.isRead && !seen.contains(it.id) }
        if (unseen.isNotEmpty()) {
          unseen.firstOrNull()?.let {
            postSystemNotification(it.title, it.message, isUpdateNotification = it.eventType == "APP_UPDATE")
          }
          repo.markNotifIdsSeen(unseen.map { it.id })
        }
      } catch (b: SurveyRepository.SurveyorBlockedException) {
        isBlockedByAdmin = true
        unreadChatCount = b.unreadChatCount
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: t("App paused by Admin", "நிர்வாகியால் செயலி நிறுத்தப்பட்டுள்ளது")
      } catch (tErr: Throwable) {
        if (!silent) toastMessage = t("Offline — showing cached dashboard", "ஆஃப்லைன் — சேமித்த விவரம் காட்டப்படுகிறது")
      }
    }
  }

  fun markNotificationsRead() {
    val s = session ?: return
    viewModelScope.launch {
      repo.markNotificationsRead(s.role, s.name)
      dashboardData = dashboardData?.copy(unreadNotifications = 0)
    }
  }

  fun submitGiftOrder(
    platform: String,
    productUrl: String,
    productName: String,
    priceText: String,
    addr: DeliveryAddressBook,
    onSuccess: () -> Unit
  ) {
    val s = session ?: return
    val price = priceText.toDoubleOrNull() ?: 0.0
    if (!productUrl.startsWith("http://") && !productUrl.startsWith("https://")) {
      toastMessage = t("Valid product URL (https://...) required", "சரியான இணைய இணைப்பு தேவை")
      return
    }
    if (price <= 0) {
      toastMessage = t("Enter valid price (> ₹0)", "சரியான விலையை உள்ளிடவும் (> ₹0)")
      return
    }
    if (addr.receiverMobile.length < 10 || addr.deliveryAddress.isBlank() || addr.deliveryPincode.length < 6) {
      toastMessage = t("Enter valid 10-digit mobile, address & 6-digit pincode", "10-இலக்க எண், முகவரி & 6-இலக்க அஞ்சல் குறியீடு தேவை")
      return
    }
    viewModelScope.launch {
      try {
        repo.requestGiftOrder(s, platform, productUrl.trim(), productName.trim().ifBlank { t("Gift Item", "பரிசு பொருள்") }, price, addr)
        deliveryBook = addr
        toastMessage = t("Gift Order Request sent to Admin!", "பரிசு ஆர்டர் கோரிக்கை நிர்வாகிக்கு அனுப்பப்பட்டது!")
        refreshSurveyorDashboard(silent = true)
        onSuccess()
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Order request failed", "ஆர்டர் கோரிக்கை தோல்வி")
      }
    }
  }

  fun cancelGiftOrder(order: GiftOrderItem) {
    val s = session ?: return
    viewModelScope.launch {
      try {
        repo.cancelGiftOrder(s, order.giftRequestId)
        toastMessage = t("Order cancelled & balance released", "ஆர்டர் ரத்து செய்யப்பட்டுத் தொகை திரும்பப் பெறப்பட்டது")
        refreshSurveyorDashboard(silent = true)
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Cancel failed", "ரத்து செய்ய முடியவில்லை")
      }
    }
  }

  fun refreshAdminOverview() {
    val s = session ?: return
    if (s.role != "ADMIN") return
    viewModelScope.launch {
      try {
        val data = repo.fetchAdminOverview(s.adminPin)
        adminData = data
        appConfig = data.appConfig
        unreadChatCount = data.unreadChatCount
        chatThreads = data.chatThreads
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Admin refresh failed"
      }
    }
  }

  fun adminToggleSurveyor(surveyorId: String, surveyorName: String, active: Boolean) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        repo.adminToggleSurveyor(pin, surveyorId, surveyorName, active)
        toastMessage = if (active) {
          t("Surveyor unblocked", "கணக்கெடுப்பாளர் இயக்கப்பட்டார்")
        } else {
          t("Surveyor blocked", "கணக்கெடுப்பாளர் முடக்கப்பட்டார்")
        }
        refreshAdminOverview()
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: "Action failed"
      }
    }
  }

  fun adminRemoveDevice(targetDeviceId: String) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        val nextDevices = repo.adminRemoveDevice(pin, targetDeviceId)
        adminData = adminData?.copy(adminDevices = nextDevices)
        toastMessage = t("Device slot cleared", "சாதனம் நீக்கப்பட்டது")
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: "Remove device failed"
      }
    }
  }

  fun loadChatMessages(targetSurveyorId: String = "", targetSurveyorName: String = "") {
    val s = session ?: return
    viewModelScope.launch {
      isLoadingChat = true
      try {
        val isAdm = s.role == "ADMIN"
        val sId = if (isAdm) targetSurveyorId else s.surveyorId
        val sName = if (isAdm) targetSurveyorName else s.name
        val res = repo.fetchChatMessages(s.role, if (isAdm) s.adminPin else "", sId, sName)
        chatMessages = res.messages
        if (isAdm) chatThreads = res.threads
        if (!isAdm || sName.isNotBlank()) {
          repo.markChatRead(s.role, if (isAdm) s.adminPin else "", sId, sName)
          if (!isAdm) unreadChatCount = 0
        }
      } catch (_: Throwable) {
      } finally {
        isLoadingChat = false
      }
    }
  }

  fun sendChatMessage(
    message: String,
    targetSurveyorId: String = "",
    targetSurveyorName: String = "",
    onSent: () -> Unit = {}
  ) {
    val s = session ?: return
    val clean = message.trim()
    if (clean.isBlank()) return
    viewModelScope.launch {
      isSendingChat = true
      try {
        val isAdm = s.role == "ADMIN"
        val sId = if (isAdm) targetSurveyorId else s.surveyorId
        val sName = if (isAdm) targetSurveyorName else s.name
        val updated = repo.sendChatMessage(
          senderRole = s.role,
          adminPin = if (isAdm) s.adminPin else "",
          surveyorId = sId,
          surveyorName = sName,
          senderName = if (isAdm) s.name.ifBlank { "NelTech Admin" } else s.name,
          message = clean
        )
        chatMessages = updated
        onSent()
      } catch (tErr: Throwable) {
        toastMessage = tErr.message ?: t("Message failed", "செய்தி அனுப்ப முடியவில்லை")
      } finally {
        isSendingChat = false
      }
    }
  }

  fun adminSaveSalary(surveyorId: String, name: String, monthly: String, paid: String, note: String, onDone: () -> Unit) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        repo.adminUpdateSalary(pin, surveyorId, name, monthly.toDoubleOrNull() ?: 0.0, paid.toDoubleOrNull() ?: 0.0, note)
        toastMessage = "Gift bonus updated & Surveyor notified!"
        refreshAdminOverview()
        onDone()
      } catch (t: Throwable) { toastMessage = t.message ?: "Error" }
    }
  }

  fun adminSaveOrder(
    reqId: String, status: String, extId: String, paid: String, eta: String, trackUrl: String, otp: String, remarks: String, onDone: () -> Unit
  ) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        repo.adminUpdateGiftOrder(pin, reqId, status, extId, paid, eta, trackUrl, otp, remarks)
        toastMessage = "Order updated & Surveyor notified!"
        refreshAdminOverview()
        onDone()
      } catch (t: Throwable) { toastMessage = t.message ?: "Error" }
    }
  }

  fun adminSendNotice(target: String, title: String, msg: String, onDone: () -> Unit) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        repo.adminSendNotification(pin, target.ifBlank { "ALL" }, title.ifBlank { "NelTech Update" }, msg)
        toastMessage = "Notification sent!"
        onDone()
      } catch (t: Throwable) { toastMessage = t.message ?: "Error" }
    }
  }

  fun adminSaveAppConfig(
    published: Boolean,
    unpublishMsg: String,
    versionCodeText: String,
    versionName: String,
    apkUrl: String,
    notes: String,
    sendPush: Boolean,
    onDone: () -> Unit
  ) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        val cfg = repo.adminUpdateAppConfig(
          adminPin = pin,
          published = published,
          unpublishMsg = unpublishMsg.ifBlank { "App is paused by Admin." },
          latestVersionCode = versionCodeText.toIntOrNull()?.coerceAtLeast(1) ?: 2,
          latestVersionName = versionName.ifBlank { "2.1.0" },
          updateApkUrl = apkUrl.trim(),
          updateNotes = notes.trim(),
          sendUpdateNotification = sendPush
        )
        appConfig = cfg
        isUnpublishedPaused = false
        toastMessage = if (sendPush && apkUrl.isNotBlank()) "Saved & Update Notification Sent!" else "App Publish & Update Config Saved!"
        refreshAdminOverview()
        onDone()
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Failed to save config"
      }
    }
  }

  fun adminPollGmail() {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        val count = repo.pollGmailTracking(pin)
        toastMessage = "Gmail tracking scanned: $count order(s) updated"
        refreshAdminOverview()
      } catch (t: Throwable) { toastMessage = t.message ?: "Gmail scan failed" }
    }
  }

  fun saveProfileAndDeliveryAddress(
    nextName: String,
    addr: DeliveryAddressBook,
    onDone: () -> Unit = {}
  ) {
    val s = session ?: return
    if (addr.receiverMobile.filter { it.isDigit() }.takeLast(10).length < 10 ||
      addr.deliveryAddress.isBlank() ||
      addr.deliveryPincode.filter { it.isDigit() }.length < 6
    ) {
      toastMessage = t("Enter 10-digit mobile, address & 6-digit pincode", "10-இலக்க எண், முகவரி & 6-இலக்க அஞ்சல் குறியீடு தேவை")
      return
    }
    val cleanAddr = addr.copy(
      receiverName = addr.receiverName.trim().ifBlank { nextName.trim().ifBlank { s.name } },
      receiverMobile = addr.receiverMobile.filter { it.isDigit() }.takeLast(10),
      deliveryAddress = addr.deliveryAddress.trim(),
      deliveryPincode = addr.deliveryPincode.filter { it.isDigit() }.take(6)
    )
    repo.saveDeliveryAddress(cleanAddr)
    deliveryBook = cleanAddr
    viewModelScope.launch {
      isSavingProfile = true
      try {
        val updated = repo.updateSurveyorProfile(s, nextName, cleanAddr)
        session = updated
        toastMessage = t("Profile & delivery address saved!", "சுயவிவரம் & டெலிவரி முகவரி சேமிக்கப்பட்டது!")
        refreshSurveyorDashboard(silent = true)
        onDone()
      } catch (_: Throwable) {
        val localUpdated = s.copy(name = nextName.trim().ifBlank { s.name })
        repo.saveSession(localUpdated)
        session = localUpdated
        toastMessage = t("Saved offline on device!", "சாதனத்தில் சேமிக்கப்பட்டது!")
        onDone()
      } finally {
        isSavingProfile = false
      }
    }
  }

  fun previewCustomNotificationWidget() {
    val s = session
    val bal = dashboardData?.wallet?.availableBalance ?: 0.0
    val poles = dashboardData?.todayPoles ?: 0
    val title = t(
      "EPO SURVEY · Today: $poles poles",
      "EPO SURVEY · இன்று: $poles கம்பங்கள்"
    )
    val body = t(
      "Hi ${s?.name ?: "Surveyor"}! Gift Balance: ₹${"%.2f".format(bal)}. Tap Quick Survey or Gift Orders.",
      "வணக்கம் ${s?.name ?: "பயனர்"}! பரிசுத் தொகை: ₹${"%.2f".format(bal)}. கம்பம் பதிய அல்லது பரிசு ஆர்டர் செய்ய தட்டவும்."
    )
    postSystemNotification(title, body, isUpdateNotification = false)
    toastMessage = t("Custom notification sent to tray!", "தனிப்பயன் அறிவிப்பு அறிவிப்புப் பட்டியில் அனுப்பப்பட்டது!")
  }

  private fun postSystemNotification(title: String, message: String, isUpdateNotification: Boolean = false) {
    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channelId = "epo_survey_alerts"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch = NotificationChannel(channelId, "EPO SURVEY Updates", NotificationManager.IMPORTANCE_HIGH)
      nm.createNotificationChannel(ch)
    }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    val mainIntent = Intent(appContext, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      if (isUpdateNotification) putExtra(MainActivity.EXTRA_TRIGGER_UPDATE, true)
    }
    val mainPi = PendingIntent.getActivity(appContext, if (isUpdateNotification) 901 else 902, mainIntent, flags)

    val surveyIntent = Intent(appContext, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      putExtra(MainActivity.EXTRA_OPEN_TAB, "survey")
    }
    val surveyPi = PendingIntent.getActivity(appContext, 903, surveyIntent, flags)

    val giftIntent = Intent(appContext, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      putExtra(MainActivity.EXTRA_OPEN_TAB, if (isUpdateNotification) "update" else "gifts")
      if (isUpdateNotification) putExtra(MainActivity.EXTRA_TRIGGER_UPDATE, true)
    }
    val giftPi = PendingIntent.getActivity(appContext, 904, giftIntent, flags)

    val str = AppStrings.forLang(lang)
    val badgeText = if (isUpdateNotification) "UPDATE" else "EPO SURVEY"
    val primaryLabel = "⚡ ${str.notifQuickSurveyBtn}"
    val secondaryLabel = if (isUpdateNotification) "⬇ ${str.installNow}" else "🎁 ${str.notifGiftsBtn}"

    val collapsed = RemoteViews(appContext.packageName, R.layout.notif_epo_collapsed).apply {
      setTextViewText(R.id.notif_badge, badgeText)
      setTextViewText(R.id.notif_title, title)
      setTextViewText(R.id.notif_body, message)
    }

    val expanded = RemoteViews(appContext.packageName, R.layout.notif_epo_expanded).apply {
      setTextViewText(R.id.notif_exp_badge, "⚡ $badgeText")
      setTextViewText(R.id.notif_exp_title, title)
      setTextViewText(R.id.notif_exp_body, message)
      setTextViewText(R.id.notif_action_primary, primaryLabel)
      setTextViewText(R.id.notif_action_secondary, secondaryLabel)
      setOnClickPendingIntent(R.id.notif_action_primary, surveyPi)
      setOnClickPendingIntent(R.id.notif_action_secondary, giftPi)
    }

    val notif = NotificationCompat.Builder(appContext, channelId)
      .setSmallIcon(R.drawable.ic_notif_bolt)
      .setColor(0xFF206B49.toInt())
      .setContentTitle(title)
      .setContentText(message)
      .setStyle(NotificationCompat.DecoratedCustomViewStyle())
      .setCustomContentView(collapsed)
      .setCustomBigContentView(expanded)
      .setContentIntent(mainPi)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .build()
    runCatching { nm.notify(if (isUpdateNotification) 9901 else (System.currentTimeMillis() % 100000).toInt(), notif) }
  }

  private fun nowIso(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date())
  }
}
