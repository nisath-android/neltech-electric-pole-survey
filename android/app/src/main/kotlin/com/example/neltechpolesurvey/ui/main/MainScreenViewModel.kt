package com.example.neltechpolesurvey.ui.main

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.neltechpolesurvey.MainActivity
import com.example.neltechpolesurvey.data.AdminOverviewData
import com.example.neltechpolesurvey.data.ApkUpdater
import com.example.neltechpolesurvey.data.AppConfigInfo
import com.example.neltechpolesurvey.data.DeliveryAddressBook
import com.neltech.polesurvey.BuildConfig
import com.example.neltechpolesurvey.data.FastLocationFix
import com.example.neltechpolesurvey.data.GiftOrderItem
import com.example.neltechpolesurvey.data.MapPoleMarker
import com.example.neltechpolesurvey.data.NearbyPoleMatch
import com.example.neltechpolesurvey.data.OfflinePendingSurvey
import com.example.neltechpolesurvey.data.PoleType
import com.example.neltechpolesurvey.data.StepSensorSnapshot
import com.example.neltechpolesurvey.data.SurveyRepository
import com.example.neltechpolesurvey.data.SurveyorDashboardData
import com.example.neltechpolesurvey.data.UserSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

  var nextPoleSerial by mutableStateOf("ecpo-1")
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

  var unpublishReason by mutableStateOf("")
    private set

  var updateDownloadProgress by mutableStateOf<Int?>(null)
    private set

  var toastMessage by mutableStateOf<String?>(null)
    private set

  var pendingSharedLink by mutableStateOf<String?>(null)

  init {
    checkAppStatus(showToastIfLive = false)
    refreshAfterSession()
    startNotificationPolling()
  }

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

  fun loginSurveyor(name: String, phone: String, pin: String, email: String = "") {
    val cleanEmail = email.trim().lowercase()
    val cleanName = name.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { "" } }
    if (cleanName.isBlank() && cleanEmail.isBlank()) {
      toastMessage = "Pick your phone email or enter your name"
      return
    }
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val dev = repo.deviceTelemetry()
        val s = runCatching { repo.loginSurveyor(cleanName, phone.trim(), pin.trim(), cleanEmail) }
          .getOrElse { err ->
            if (err is SurveyRepository.AppUnpublishedException) throw err
            if (err.message?.contains("PIN", ignoreCase = true) == true || err.message?.contains("deactivated", ignoreCase = true) == true) {
              throw err
            }
            UserSession(
              role = "SURVEYOR",
              name = cleanName,
              phone = phone.trim(),
              email = cleanEmail,
              deviceModel = dev["deviceModel"].orEmpty(),
              deviceOs = dev["deviceOs"].orEmpty(),
              appVersion = dev["appVersion"].orEmpty()
            )
          }
        isUnpublishedPaused = false
        repo.saveSession(s)
        session = s
        refreshAfterSession()
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: "App paused by Admin"
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Login failed"
      } finally {
        isLoggingIn = false
      }
    }
  }

  fun loginAdmin(adminPin: String) {
    if (adminPin.isBlank()) {
      toastMessage = "Enter Admin PIN"
      return
    }
    viewModelScope.launch {
      isLoggingIn = true
      try {
        val s = repo.loginAdmin(adminPin.trim())
        isUnpublishedPaused = false
        repo.saveSession(s)
        session = s
        refreshAfterSession()
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Invalid Admin PIN"
      } finally {
        isLoggingIn = false
      }
    }
  }

  fun switchToAdminLoginFromPaused() {
    logout()
  }

  fun checkAppStatus(showToastIfLive: Boolean = true) {
    viewModelScope.launch {
      runCatching { repo.fetchAppConfig() }
        .onSuccess { cfg ->
          applyAppConfig(cfg)
          if (showToastIfLive && cfg.published && isUnpublishedPaused) {
            isUnpublishedPaused = false
            toastMessage = "App is LIVE again!"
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
      toastMessage = "No APK update link configured yet"
      return
    }
    if (updateDownloadProgress != null) return
    viewModelScope.launch {
      updateDownloadProgress = 0
      when (val res = ApkUpdater.downloadAndInstall(appContext, url) { pct -> updateDownloadProgress = pct }) {
        is ApkUpdater.UpdateResult.InstallerLaunched -> {
          toastMessage = "Package Installer opened — tap Update to keep existing data"
        }
        is ApkUpdater.UpdateResult.PermissionRequested -> {
          toastMessage = "Allow 'Install unknown apps' once, then tap Update again"
        }
        is ApkUpdater.UpdateResult.Error -> {
          toastMessage = res.message
        }
      }
      updateDownloadProgress = null
    }
  }

  fun logout() {
    repo.saveSession(null)
    session = null
    dashboardData = null
    adminData = null
    currentFix = null
    detectedAddress = ""
    duplicateMatch = null
    selectedPoleType = null
  }

  private fun refreshAfterSession() {
    val s = session ?: return
    if (s.role == "ADMIN") {
      refreshAdminOverview()
    } else {
      syncOfflineQueue(silent = true)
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

  fun onLocationFix(fix: FastLocationFix, isFinal: Boolean) {
    currentFix = fix
    if (isFinal) isLocating = false
    if (detectedAddress.isBlank()) {
      detectedAddress = "GPS ready (${"%.5f".format(fix.lat)}, ${"%.5f".format(fix.lng)})..."
    }
    if (!isFinal) return

    val s = session ?: return
    viewModelScope.launch {
      val addr = repo.reverseGeocode(fix.lat, fix.lng)
      addressParts = addr
      detectedAddress = addr.formatted
      duplicateMatch = repo.checkNearbyDuplicate(fix.lat, fix.lng, s)
      refreshMapMarkers()
      if (duplicateMatch != null) {
        toastMessage = "🚫 Already Surveyed (${duplicateMatch?.poleId} · ${duplicateMatch?.distanceMeters}m)"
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
      toastMessage = "🚫 Already registered nearby — re-survey blocked"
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
        createdAt = nowIso()
      )

      try {
        val out = repo.submitSurvey(item, s.email)
        if (!out.ok) {
          if (out.unpublished) {
            isUnpublishedPaused = true
            unpublishReason = out.error.ifBlank { "App paused by Admin" }
            return@launch
          }
          if (out.duplicate) {
            duplicateMatch = NearbyPoleMatch(out.poleId.ifBlank { "Registered" }, pole.key, 0.0, false)
            toastMessage = "🚫 ${out.error.ifBlank { "Already surveyed nearby" }}"
            return@launch
          }
          throw IllegalStateException(out.error.ifBlank { "Network error" })
        }
        lastSubmittedSteps = stepSnapshot.totalSteps
        if (out.nextPoleId.isNotBlank()) nextPoleSerial = out.nextPoleId
        toastMessage = "✓ ${out.poleId} Saved! + ₹${"%.2f".format(out.giftAwarded)} Gift"
        resetFormAfterSubmit()
        refreshSurveyorDashboard(silent = true)
        refreshMapMarkers()
      } catch (_: Throwable) {
        val updated = offlineQueue + item
        repo.saveOfflineQueue(updated)
        offlineQueue = updated
        lastSubmittedSteps = stepSnapshot.totalSteps
        toastMessage = "Saved Offline — Will auto-sync when online"
        resetFormAfterSubmit()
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
        if (!silent) toastMessage = "Synced $synced offline pole(s)!"
      } else if (!silent && remaining.isNotEmpty()) {
        toastMessage = "Still offline — ${remaining.size} pending"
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
        applyAppConfig(data.appConfig)
        val seen = repo.getSeenNotifIds()
        val unseen = data.notifications.filter { !it.isRead && !seen.contains(it.id) }
        if (unseen.isNotEmpty()) {
          unseen.firstOrNull()?.let {
            postSystemNotification(it.title, it.message, isUpdateNotification = it.eventType == "APP_UPDATE")
          }
          repo.markNotifIdsSeen(unseen.map { it.id })
        }
      } catch (u: SurveyRepository.AppUnpublishedException) {
        appConfig = u.config
        isUnpublishedPaused = true
        unpublishReason = u.message ?: "App paused by Admin"
      } catch (t: Throwable) {
        if (!silent) toastMessage = "Offline — showing cached dashboard"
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
      toastMessage = "Valid product URL (https://...) required"
      return
    }
    if (price <= 0) {
      toastMessage = "Enter valid price (> ₹0)"
      return
    }
    if (addr.receiverMobile.length < 10 || addr.deliveryAddress.isBlank() || addr.deliveryPincode.length < 6) {
      toastMessage = "Enter valid 10-digit mobile, address & 6-digit pincode"
      return
    }
    viewModelScope.launch {
      try {
        repo.requestGiftOrder(s, platform, productUrl.trim(), productName.trim().ifBlank { "Gift Item" }, price, addr)
        deliveryBook = addr
        toastMessage = "✓ Gift Order Request sent to Admin!"
        refreshSurveyorDashboard(silent = true)
        onSuccess()
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Order request failed"
      }
    }
  }

  fun cancelGiftOrder(order: GiftOrderItem) {
    val s = session ?: return
    viewModelScope.launch {
      try {
        repo.cancelGiftOrder(s, order.giftRequestId)
        toastMessage = "Order cancelled & balance released"
        refreshSurveyorDashboard(silent = true)
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Cancel failed"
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
      } catch (t: Throwable) {
        toastMessage = t.message ?: "Admin refresh failed"
      }
    }
  }

  fun adminSaveSalary(surveyorId: String, name: String, monthly: String, paid: String, note: String, onDone: () -> Unit) {
    val pin = session?.adminPin ?: return
    viewModelScope.launch {
      try {
        repo.adminUpdateSalary(pin, surveyorId, name, monthly.toDoubleOrNull() ?: 0.0, paid.toDoubleOrNull() ?: 0.0, note)
        toastMessage = "Salary updated & Surveyor notified!"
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

  private fun postSystemNotification(title: String, message: String, isUpdateNotification: Boolean = false) {
    val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channelId = "neltech_alerts"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch = NotificationChannel(channelId, "NelTech Updates", NotificationManager.IMPORTANCE_HIGH)
      nm.createNotificationChannel(ch)
    }
    val tapIntent = Intent(appContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      if (isUpdateNotification) putExtra(MainActivity.EXTRA_TRIGGER_UPDATE, true)
    }
    val pi = PendingIntent.getActivity(
      appContext,
      if (isUpdateNotification) 901 else 902,
      tapIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notif = NotificationCompat.Builder(appContext, channelId)
      .setSmallIcon(android.R.drawable.ic_dialog_info)
      .setContentTitle(title)
      .setContentText(message)
      .setContentIntent(pi)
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
