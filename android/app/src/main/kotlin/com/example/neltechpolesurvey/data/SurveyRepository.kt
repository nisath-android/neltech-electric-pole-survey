package com.example.neltechpolesurvey.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.neltech.polesurvey.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Network & Offline Storage Repository.
 * Internal API base URL is never exposed to Surveyor UI screens.
 */
class SurveyRepository(private val context: Context) {
  private val prefs = context.getSharedPreferences("neltech_pole_v2", Context.MODE_PRIVATE)
  private val apiBase = "https://neltech-electric-pole-survey.neltech2021.workers.dev/api"

  fun getSession(): UserSession? {
    val raw = prefs.getString("session", null)
      ?: prefs.getString("session_backup", null)
      ?: return null
    return runCatching {
      val j = JSONObject(raw)
      UserSession(
        role = j.optString("role", "SURVEYOR"),
        surveyorId = j.optString("surveyorId"),
        name = j.optString("name"),
        phone = j.optString("phone"),
        email = j.optString("email"),
        deviceModel = j.optString("deviceModel"),
        deviceOs = j.optString("deviceOs"),
        appVersion = j.optString("appVersion"),
        adminPin = j.optString("adminPin"),
        deviceId = j.optString("deviceId")
      )
    }.getOrNull()
  }

  fun saveSession(s: UserSession?) {
    if (s == null) {
      prefs.edit()
        .remove("session")
        .remove("session_backup")
        .commit()
    } else {
      val j = JSONObject().apply {
        put("role", s.role)
        put("surveyorId", s.surveyorId)
        put("name", s.name)
        put("phone", s.phone)
        put("email", s.email)
        put("deviceModel", s.deviceModel)
        put("deviceOs", s.deviceOs)
        put("appVersion", s.appVersion)
        put("adminPin", s.adminPin)
        put("deviceId", s.deviceId)
      }
      val raw = j.toString()
      prefs.edit()
        .putString("session", raw)
        .putString("session_backup", raw)
        .commit()
    }
  }

  fun deviceTelemetry(): Map<String, String> {
    val devId = runCatching {
      Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    }.getOrDefault("")
    val model = listOf(Build.MANUFACTURER, Build.MODEL)
      .filter { it.isNotBlank() }
      .joinToString(" ")
      .trim()
    return mapOf(
      "deviceModel" to model,
      "deviceOs" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
      "appVersion" to BuildConfig.VERSION_NAME,
      "deviceId" to devId
    )
  }

  fun getLanguage(): String = prefs.getString("lang", "ta") ?: "ta"
  fun setLanguage(lang: String) { prefs.edit().putString("lang", lang).commit() }

  fun isDisclaimerAccepted(): Boolean = prefs.getBoolean("disclaimer_accepted", false)
  fun markDisclaimerAccepted() { prefs.edit().putBoolean("disclaimer_accepted", true).commit() }

  fun getDeliveryAddress(): DeliveryAddressBook {
    val raw = prefs.getString("delivery_addr", null) ?: return DeliveryAddressBook()
    return runCatching {
      val j = JSONObject(raw)
      DeliveryAddressBook(
        receiverName = j.optString("receiverName"),
        receiverMobile = j.optString("receiverMobile"),
        deliveryAddress = j.optString("deliveryAddress"),
        deliveryPincode = j.optString("deliveryPincode")
      )
    }.getOrDefault(DeliveryAddressBook())
  }

  fun saveDeliveryAddress(addr: DeliveryAddressBook) {
    val j = JSONObject().apply {
      put("receiverName", addr.receiverName)
      put("receiverMobile", addr.receiverMobile)
      put("deliveryAddress", addr.deliveryAddress)
      put("deliveryPincode", addr.deliveryPincode)
    }
    prefs.edit().putString("delivery_addr", j.toString()).commit()
  }

  fun getSeenNotifIds(): Set<String> = prefs.getStringSet("seen_notifs", emptySet()) ?: emptySet()
  fun markNotifIdsSeen(ids: Collection<String>) {
    val next = getSeenNotifIds().toMutableSet().apply { addAll(ids) }
    prefs.edit().putStringSet("seen_notifs", next).apply()
  }

  fun getOfflineQueue(): List<OfflinePendingSurvey> {
    val raw = prefs.getString("offline_queue", "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            OfflinePendingSurvey(
              surveyId = o.optString("surveyId"),
              surveyorId = o.optString("surveyorId"),
              surveyorName = o.optString("surveyorName"),
              localPoleId = o.optString("localPoleId"),
              poleType = o.optString("poleType"),
              lat = o.optDouble("lat"),
              lng = o.optDouble("lng"),
              accuracy = o.optString("accuracy"),
              street = o.optString("street"),
              area = o.optString("area"),
              village = o.optString("village"),
              pincode = o.optString("pincode"),
              district = o.optString("district"),
              formattedAddress = o.optString("formattedAddress"),
              stepCount = o.optInt("stepCount", 0),
              stepDelta = o.optInt("stepDelta", 0),
              isMockLocation = o.optBoolean("isMockLocation", false),
              createdAt = o.optString("createdAt"),
              altitudeMeters = if (o.has("altitudeMeters")) o.optDouble("altitudeMeters") else null,
              provider = o.optString("provider", "fused"),
              sampleCount = o.optInt("sampleCount", 1),
              satellitesUsed = if (o.has("satellitesUsed")) o.optInt("satellitesUsed") else null,
              dualFrequencyDetected = if (o.has("dualFrequencyDetected")) o.optBoolean("dualFrequencyDetected") else null,
              speedMps = o.optDouble("speedMps", 0.0).toFloat(),
              locationAgeMs = o.optLong("locationAgeMs", 0L),
              locationQuality = o.optString("locationQuality", "GOOD"),
              captureDurationMs = o.optLong("captureDurationMs", 0L),
              hybridUsed = o.optBoolean("hybridUsed", false),
              isRapidSurvey = o.optBoolean("isRapidSurvey", false)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun finiteOrZero(v: Double): Double = if (v.isFinite()) v else 0.0

  fun saveOfflineQueue(list: List<OfflinePendingSurvey>) {
    val arr = JSONArray()
    list.forEach { q ->
      arr.put(JSONObject().apply {
        put("surveyId", q.surveyId)
        put("surveyorId", q.surveyorId)
        put("surveyorName", q.surveyorName)
        put("localPoleId", q.localPoleId)
        put("poleType", q.poleType)
        put("lat", finiteOrZero(q.lat))
        put("lng", finiteOrZero(q.lng))
        put("accuracy", q.accuracy)
        put("street", q.street)
        put("area", q.area)
        put("village", q.village)
        put("pincode", q.pincode)
        put("district", q.district)
        put("formattedAddress", q.formattedAddress)
        put("stepCount", q.stepCount)
        put("stepDelta", q.stepDelta)
        put("isMockLocation", q.isMockLocation)
        put("createdAt", q.createdAt)
        q.altitudeMeters?.takeIf { it.isFinite() }?.let { put("altitudeMeters", it) }
        put("provider", q.provider)
        put("sampleCount", q.sampleCount)
        q.satellitesUsed?.let { put("satellitesUsed", it) }
        q.dualFrequencyDetected?.let { put("dualFrequencyDetected", it) }
        put("speedMps", finiteOrZero(q.speedMps.toDouble()))
        put("locationAgeMs", q.locationAgeMs)
        put("locationQuality", q.locationQuality)
        put("captureDurationMs", q.captureDurationMs)
        put("hybridUsed", q.hybridUsed)
        put("isRapidSurvey", q.isRapidSurvey)
      })
    }
    prefs.edit().putString("offline_queue", arr.toString()).commit()
  }

  fun isNetworkAvailable(): Boolean = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching false
    val net = cm.activeNetwork ?: return@runCatching false
    val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
  }.getOrDefault(false)

  fun getAutoSyncEnabled(): Boolean = prefs.getBoolean("auto_sync_enabled", true)

  fun setAutoSyncEnabled(enabled: Boolean) {
    prefs.edit().putBoolean("auto_sync_enabled", enabled).commit()
  }

  fun getCachedNextPole(): String = prefs.getString("cached_next_pole", "ecpo-1") ?: "ecpo-1"

  fun saveCachedNextPole(code: String) {
    if (code.isNotBlank()) prefs.edit().putString("cached_next_pole", code).commit()
  }

  fun incrementPoleCode(code: String): String {
    val m = Regex("^(.*?)(\\d+)$").find(code.trim()) ?: return "ecpo-2"
    val prefix = m.groupValues[1]
    val num = m.groupValues[2].toIntOrNull() ?: 1
    return "$prefix${num + 1}"
  }

  fun getCachedMarkers(): List<MapPoleMarker> {
    val raw = prefs.getString("cached_markers", "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            MapPoleMarker(
              poleId = o.optString("poleId"),
              poleType = o.optString("poleType"),
              lat = o.optDouble("lat"),
              lng = o.optDouble("lng"),
              isOwn = o.optBoolean("isOwn", false)
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun saveCachedMarkers(list: List<MapPoleMarker>) {
    val arr = JSONArray()
    list.forEach { m ->
      arr.put(JSONObject().apply {
        put("poleId", m.poleId)
        put("poleType", m.poleType)
        put("lat", finiteOrZero(m.lat))
        put("lng", finiteOrZero(m.lng))
        put("isOwn", m.isOwn)
      })
    }
    prefs.edit().putString("cached_markers", arr.toString()).apply()
  }

  class AppUnpublishedException(val config: AppConfigInfo, message: String) : IllegalStateException(message)
  class SurveyorBlockedException(val unreadChatCount: Int = 0, message: String) : IllegalStateException(message)
  class DailySpinUsedException(val lastAmount: Double = 0.0, message: String) : IllegalStateException(message)

  private fun parseAppConfig(obj: JSONObject?): AppConfigInfo {
    if (obj == null) return AppConfigInfo()
    return AppConfigInfo(
      published = obj.optBoolean("published", true),
      unpublishMsg = obj.optString("unpublishMsg"),
      latestVersionCode = obj.optInt("latestVersionCode", 2),
      latestVersionName = obj.optString("latestVersionName", "2.1.0"),
      updateApkUrl = obj.optString("updateApkUrl"),
      updateNotes = obj.optString("updateNotes")
    )
  }

  suspend fun fetchAppConfig(): AppConfigInfo = withContext(Dispatchers.IO) {
    val json = JSONObject(httpGet("$apiBase/app-status"))
    parseAppConfig(json)
  }

  data class AccountLookupResult(
    val exists: Boolean = false,
    val name: String = "",
    val active: Boolean = true,
    val isAdmin: Boolean = false
  )

  suspend fun checkSurveyorAccount(phone: String, email: String = ""): AccountLookupResult = withContext(Dispatchers.IO) {
    val clean = phone.filter { it.isDigit() }.takeLast(10)
    val cleanEmail = email.trim().lowercase()
    val text = httpGet("$apiBase/check-account?phone=${enc(clean)}&email=${enc(cleanEmail)}")
    val json = JSONObject(text)
    if (json.optBoolean("unpublished", false)) {
      val cfg = parseAppConfig(json.optJSONObject("appConfig"))
      throw AppUnpublishedException(cfg, json.optString("error", cfg.unpublishMsg.ifBlank { "App paused by Admin" }))
    }
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Account lookup failed"))
    AccountLookupResult(
      exists = json.optBoolean("exists", false),
      name = json.optString("name"),
      active = json.optBoolean("active", true),
      isAdmin = json.optBoolean("isAdmin", false)
    )
  }

  suspend fun loginSurveyor(name: String, phone: String, pin: String, email: String = ""): UserSession = withContext(Dispatchers.IO) {
    val dev = deviceTelemetry()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    val cleanEmail = email.trim().lowercase()
    val ident = cleanEmail.ifBlank { cleanPhone }
    val body = JSONObject().apply {
      put("name", name)
      put("phone", cleanPhone)
      put("pin", pin)
      put("password", pin)
      put("adminPassword", pin)
      put("email", cleanEmail)
      put("identifier", ident)
      dev.forEach { (k, v) -> put(k, v) }
    }
    val json = JSONObject(httpPost("$apiBase/login", body.toString()))
    if (json.optBoolean("unpublished", false)) {
      val cfg = parseAppConfig(json.optJSONObject("appConfig"))
      throw AppUnpublishedException(cfg, json.optString("error", cfg.unpublishMsg.ifBlank { "App paused by Admin" }))
    }
    if (json.optBoolean("blocked", false)) {
      throw SurveyorBlockedException(0, json.optString("error", "Your account has been blocked by Admin."))
    }
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Login failed"))
    val role = json.optString("role", "SURVEYOR").uppercase()
    if (role == "ADMIN") {
      return@withContext UserSession(
        role = "ADMIN",
        name = json.optString("name", "EPO Admin"),
        phone = json.optString("phone", cleanPhone),
        email = json.optString("email", cleanEmail),
        adminPin = pin,
        deviceModel = dev["deviceModel"].orEmpty(),
        deviceOs = dev["deviceOs"].orEmpty(),
        appVersion = dev["appVersion"].orEmpty(),
        deviceId = json.optString("deviceId", dev["deviceId"].orEmpty())
      )
    }
    val book = parseDeliveryBook(json.optJSONObject("deliveryBook"))
    if (book.deliveryAddress.isNotBlank() || book.receiverMobile.isNotBlank() || book.deliveryPincode.isNotBlank()) {
      saveDeliveryAddress(book)
    }
    UserSession(
      role = "SURVEYOR",
      surveyorId = json.optString("surveyorId"),
      name = json.optString("name", name),
      phone = json.optString("phone", cleanPhone),
      email = json.optString("email", cleanEmail),
      deviceModel = json.optString("deviceModel", dev["deviceModel"].orEmpty()),
      deviceOs = json.optString("deviceOs", dev["deviceOs"].orEmpty()),
      appVersion = json.optString("appVersion", dev["appVersion"].orEmpty())
    )
  }

  private fun parseDeliveryBook(obj: JSONObject?): DeliveryAddressBook {
    if (obj == null) return DeliveryAddressBook()
    return DeliveryAddressBook(
      receiverName = obj.optString("receiverName"),
      receiverMobile = obj.optString("receiverMobile"),
      deliveryAddress = obj.optString("deliveryAddress"),
      deliveryPincode = obj.optString("deliveryPincode")
    )
  }

  suspend fun updateSurveyorProfile(
    session: UserSession,
    nextName: String,
    deliveryBook: DeliveryAddressBook
  ): UserSession = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("surveyorId", session.surveyorId)
      put("currentName", session.name)
      put("name", nextName.trim().ifBlank { session.name })
      put("receiverName", deliveryBook.receiverName.trim())
      put("receiverMobile", deliveryBook.receiverMobile.filter { it.isDigit() }.takeLast(10))
      put("deliveryAddress", deliveryBook.deliveryAddress.trim())
      put("deliveryPincode", deliveryBook.deliveryPincode.filter { it.isDigit() }.take(6))
    }
    val json = JSONObject(httpPost("$apiBase/profile", body.toString()))
    if (json.optBoolean("unpublished", false)) {
      val cfg = parseAppConfig(json.optJSONObject("appConfig"))
      throw AppUnpublishedException(cfg, json.optString("error", cfg.unpublishMsg))
    }
    if (json.optBoolean("blocked", false)) {
      throw SurveyorBlockedException(0, json.optString("error", "Your account has been blocked by Admin."))
    }
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Profile save failed"))
    val savedName = json.optString("name", nextName.ifBlank { session.name })
    val savedBook = parseDeliveryBook(json.optJSONObject("deliveryBook"))
    saveDeliveryAddress(savedBook)
    val updatedSession = session.copy(
      surveyorId = json.optString("surveyorId", session.surveyorId),
      name = savedName
    )
    saveSession(updatedSession)
    updatedSession
  }

  suspend fun loginAdmin(adminPin: String, identifier: String = "", email: String = ""): UserSession = withContext(Dispatchers.IO) {
    val dev = deviceTelemetry()
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("adminPassword", adminPin)
      put("identifier", identifier)
      put("email", email)
      dev.forEach { (k, v) -> put(k, v) }
    }
    val json = JSONObject(httpPost("$apiBase/admin/login", body.toString()))
    if (!json.optBoolean("ok", false)) {
      throw IllegalStateException(json.optString("error", "Invalid Admin credentials"))
    }
    UserSession(
      role = "ADMIN",
      name = json.optString("name", "Admin"),
      email = email,
      deviceModel = dev["deviceModel"].orEmpty(),
      deviceOs = dev["deviceOs"].orEmpty(),
      appVersion = dev["appVersion"].orEmpty(),
      adminPin = adminPin,
      deviceId = json.optString("deviceId", dev["deviceId"].orEmpty())
    )
  }

  suspend fun logoutAdmin(deviceId: String) = withContext(Dispatchers.IO) {
    if (deviceId.isBlank()) return@withContext
    runCatching {
      val body = JSONObject().apply { put("deviceId", deviceId) }
      httpPost("$apiBase/admin/logout", body.toString())
    }
  }

  suspend fun fetchNextPoleCode(): String = withContext(Dispatchers.IO) {
    if (!isNetworkAvailable()) return@withContext getCachedNextPole()
    val json = JSONObject(httpGet("$apiBase/next-pole"))
    if (json.optBoolean("ok", false)) {
      val code = json.optString("nextPoleId", getCachedNextPole())
      saveCachedNextPole(code)
      code
    } else getCachedNextPole()
  }

  suspend fun fetchMapMarkers(session: UserSession, lat: Double?, lng: Double?): List<MapPoleMarker> = withContext(Dispatchers.IO) {
    val params = buildString {
      append("surveyorId=").append(enc(session.surveyorId))
      append("&surveyor=").append(enc(session.name))
      if (lat != null && lng != null) append("&lat=").append(lat).append("&lng=").append(lng)
    }
    val json = JSONObject(httpGet("$apiBase/map-poles?$params"))
    if (!json.optBoolean("ok", false)) return@withContext getCachedMarkers()
    val arr = json.optJSONArray("markers") ?: JSONArray()
    val list = buildList {
      for (i in 0 until arr.length()) {
        val m = arr.getJSONObject(i)
        add(
          MapPoleMarker(
            poleId = m.optString("poleId"),
            poleType = m.optString("poleType"),
            lat = m.optDouble("lat"),
            lng = m.optDouble("lng"),
            isOwn = m.optBoolean("isOwn", false)
          )
        )
      }
    }
    saveCachedMarkers(list)
    list
  }

  fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
      kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
      kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
    return 2 * r * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
  }

  fun checkLocalNearbyDuplicate(
    lat: Double,
    lng: Double,
    extraMarkers: List<MapPoleMarker> = emptyList()
  ): NearbyPoleMatch? {
    var nearest: NearbyPoleMatch? = null
    val localSources = getOfflineQueue().map {
      MapPoleMarker(it.localPoleId, it.poleType, it.lat, it.lng, isOwn = true, isPendingOffline = true)
    } + getCachedMarkers() + extraMarkers

    localSources.forEach { m ->
      val d = haversineMeters(lat, lng, m.lat, m.lng)
      if (d <= 10.0 && (nearest == null || d < nearest!!.distanceMeters)) {
        nearest = NearbyPoleMatch(m.poleId, m.poleType, (d * 10.0).roundToInt() / 10.0, m.isOwn)
      }
    }
    return nearest
  }

  suspend fun checkNearbyDuplicate(lat: Double, lng: Double, session: UserSession): NearbyPoleMatch? = withContext(Dispatchers.IO) {
    var nearest: NearbyPoleMatch? = checkLocalNearbyDuplicate(lat, lng)

    if (isNetworkAvailable()) {
      runCatching {
        val q = "lat=$lat&lng=$lng&radius=10&surveyorId=${enc(session.surveyorId)}&surveyor=${enc(session.name)}"
        val json = JSONObject(httpGet("$apiBase/nearby-poles?$q"))
        if (json.optBoolean("ok", false) && json.optBoolean("alreadySurveyedNearby", false)) {
          val first = json.optJSONArray("matches")?.optJSONObject(0)
          if (first != null) {
            nearest = NearbyPoleMatch(
              poleId = first.optString("poleId"),
              poleType = first.optString("poleType"),
              distanceMeters = first.optDouble("distanceMeters", 0.0),
              isOwn = first.optBoolean("isOwn", false),
              address = first.optString("address")
            )
          }
        }
      }
    }
    nearest
  }

  data class ReverseAddr(
    val street: String = "",
    val area: String = "",
    val village: String = "",
    val pincode: String = "",
    val district: String = "",
    val formatted: String = ""
  )

  suspend fun reverseGeocode(lat: Double, lng: Double): ReverseAddr = withContext(Dispatchers.IO) {
    var street = ""
    var area = ""
    var village = ""
    var pincode = ""
    var district = ""

    runCatching {
      @Suppress("DEPRECATION")
      val list = android.location.Geocoder(context, java.util.Locale.getDefault()).getFromLocation(lat, lng, 1)
      val addr = list?.firstOrNull()
      if (addr != null) {
        street = listOfNotNull(addr.thoroughfare, addr.featureName?.takeIf { it != addr.postalCode })
          .distinct().joinToString(" ").trim()
        area = addr.subLocality?.trim().orEmpty()
        village = addr.locality?.trim().orEmpty()
        pincode = addr.postalCode?.trim().orEmpty()
        district = (addr.subAdminArea ?: addr.adminArea ?: "").replace(Regex("\\s+district$", RegexOption.IGNORE_CASE), "").trim()
      }
    }

    if (isNetworkAvailable() && (street.isBlank() || village.isBlank() || pincode.isBlank())) {
      runCatching {
        val conn = (URL("https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lng&addressdetails=1").openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 5000
          readTimeout = 5000
          setRequestProperty("User-Agent", "NelTechPoleSurvey/2.0")
        }
        val text = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        val a = JSONObject(text).optJSONObject("address")
        if (a != null) {
          if (street.isBlank()) street = a.optString("road").ifBlank { a.optString("pedestrian") }.ifBlank { a.optString("residential") }
          if (area.isBlank()) area = a.optString("neighbourhood").ifBlank { a.optString("suburb") }.ifBlank { a.optString("quarter") }
          if (village.isBlank()) village = a.optString("village").ifBlank { a.optString("town") }.ifBlank { a.optString("city") }
          if (pincode.isBlank()) pincode = a.optString("postcode")
          if (district.isBlank()) district = a.optString("state_district").ifBlank { a.optString("county") }.replace(Regex("\\s+district$", RegexOption.IGNORE_CASE), "").trim()
        }
      }
    }

    val formatted = listOf(street, area, village, pincode, district).filter { it.isNotBlank() }.joinToString(", ")
    ReverseAddr(street, area, village, pincode, district, formatted.ifBlank { "${"%.6f".format(lat)}, ${"%.6f".format(lng)}" })
  }

  data class SubmitOutcome(
    val ok: Boolean,
    val duplicate: Boolean = false,
    val unpublished: Boolean = false,
    val poleId: String = "",
    val fiveDigitCode: String = "",
    val qrPayload: String = "",
    val nextPoleId: String = "",
    val giftAwarded: Double = 0.0,
    val spinAvailable: Boolean = false,
    val error: String = ""
  )

  suspend fun submitSurvey(item: OfflinePendingSurvey, email: String = ""): SubmitOutcome = withContext(Dispatchers.IO) {
    val dev = deviceTelemetry()
    val body = JSONObject().apply {
      put("surveyType", "electric_pole")
      put("id", item.surveyId)
      put("surveyorId", item.surveyorId)
      put("surveyor", item.surveyorName)
      put("email", email)
      dev.forEach { (k, v) -> put(k, v) }
      put("createdAt", item.createdAt)
      put("rapidSurvey", item.isRapidSurvey)
      put("answers", JSONObject().apply {
        put("surveyorId", item.surveyorId)
        put("surveyor", item.surveyorName)
        put("email", email)
        put("lat", finiteOrZero(item.lat))
        put("lng", finiteOrZero(item.lng))
        put("accuracy", item.accuracy)
        put("poleType", item.poleType)
        put("street", item.street)
        put("area", item.area)
        put("village", item.village)
        put("pincode", item.pincode)
        put("district", item.district)
        put("stepCount", item.stepCount.toString())
        put("stepDelta", item.stepDelta.toString())
        put("isMockLocation", item.isMockLocation)
        item.altitudeMeters?.takeIf { it.isFinite() }?.let { put("altitude_meters", it) }
        put("provider", item.provider)
        put("sample_count", item.sampleCount)
        item.satellitesUsed?.let { put("satellites_used", it) }
        item.dualFrequencyDetected?.let { put("dual_frequency_detected", it) }
        put("speed_mps", finiteOrZero(item.speedMps.toDouble()))
        put("location_age_ms", item.locationAgeMs)
        put("location_quality", item.locationQuality)
        put("capture_duration_ms", item.captureDurationMs)
        put("hybrid_used", item.hybridUsed)
        put("rapidSurvey", item.isRapidSurvey)
      })
    }
    val json = JSONObject(httpPost("$apiBase/survey", body.toString()))
    SubmitOutcome(
      ok = json.optBoolean("ok", false),
      duplicate = json.optBoolean("duplicate", false),
      unpublished = json.optBoolean("unpublished", false),
      poleId = json.optString("poleId"),
      fiveDigitCode = json.optString("fiveDigitCode"),
      qrPayload = json.optString("qrPayload"),
      nextPoleId = json.optString("nextPoleId"),
      giftAwarded = json.optDouble("giftAwarded", 0.0),
      spinAvailable = json.optBoolean("spinAvailable", true),
      error = json.optString("error")
    )
  }

  data class DeleteOutcome(
    val ok: Boolean,
    val deletedSurveyId: String = "",
    val deletedPoleId: String = "",
    val giftReverted: Double = 0.0,
    val nextPoleId: String = "",
    val error: String = ""
  )

  suspend fun deleteSurvey(
    surveyId: String,
    poleId: String,
    session: UserSession
  ): DeleteOutcome = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("surveyType", "electric_pole")
      put("action", "deleteSurvey")
      put("surveyId", surveyId)
      put("poleId", poleId)
      put("surveyorId", session.surveyorId)
      put("surveyor", session.name)
      if (session.adminPin.isNotBlank()) put("adminPin", session.adminPin)
    }
    val json = JSONObject(httpPost("$apiBase/survey", body.toString()))
    DeleteOutcome(
      ok = json.optBoolean("ok", false),
      deletedSurveyId = json.optString("deletedSurveyId", surveyId),
      deletedPoleId = json.optString("deletedPoleId", poleId),
      giftReverted = json.optDouble("giftReverted", 0.0),
      nextPoleId = json.optString("nextPoleId"),
      error = json.optString("error")
    )
  }

  suspend fun uploadSurveyQrImage(
    surveyId: String,
    poleId: String,
    fiveDigitCode: String,
    qrData: String,
    imageBase64: String
  ): String = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("surveyId", surveyId)
      put("poleId", poleId)
      put("fiveDigitCode", fiveDigitCode)
      put("qrData", qrData)
      put("imageBase64", imageBase64)
    }
    val json = JSONObject(httpPost("$apiBase/survey/qr-upload", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "QR upload failed"))
    json.optString("driveUrl")
  }

  private fun todayIstDate(): String {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    sdf.timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    return sdf.format(java.util.Date())
  }

  fun isSpinUsedTodayLocal(session: UserSession): Boolean {
    val key = "spin_date_${session.surveyorId.ifBlank { session.name.lowercase() }}"
    return prefs.getString(key, "") == todayIstDate()
  }

  fun markSpinUsedTodayLocal(session: UserSession) {
    val key = "spin_date_${session.surveyorId.ifBlank { session.name.lowercase() }}"
    prefs.edit().putString(key, todayIstDate()).commit()
  }

  suspend fun spinGiftReward(session: UserSession, surveyId: String?, rewardInr: Double): Double = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("surveyorId", session.surveyorId)
      put("surveyor", session.name)
      put("email", session.email)
      put("surveyId", surveyId.orEmpty())
      put("rewardInr", rewardInr)
    }
    val json = JSONObject(httpPost("$apiBase/gift/spin", body.toString()))
    if (json.optBoolean("alreadySpunToday", false)) {
      markSpinUsedTodayLocal(session)
      throw DailySpinUsedException(
        json.optDouble("lastSpinTodayAmount", 0.0),
        json.optString("error", "Spin & Win can only be used once per day. Come back tomorrow!")
      )
    }
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Spin failed"))
    markSpinUsedTodayLocal(session)
    json.optDouble("spinAwarded", rewardInr)
  }

  fun getHybridEngineEnabled(): Boolean = prefs.getBoolean("hybrid_engine_enabled", true)

  fun setHybridEngineEnabled(enabled: Boolean) {
    prefs.edit().putBoolean("hybrid_engine_enabled", enabled).commit()
  }

  fun getGpsIntervalSec(): Int {
    val saved = prefs.getInt("gps_interval_sec", 5)
    return if (saved in listOf(5, 10, 15, 30, 60, 120)) saved else 5
  }

  fun setGpsIntervalSec(sec: Int) {
    val clean = if (sec in listOf(5, 10, 15, 30, 60, 120)) sec else 5
    prefs.edit().putInt("gps_interval_sec", clean).commit()
  }

  fun saveLastAutoLocation(lat: Double, lng: Double, accuracy: Float, address: String) {
    val j = JSONObject().apply {
      put("lat", finiteOrZero(lat))
      put("lng", finiteOrZero(lng))
      put("accuracy", finiteOrZero(accuracy.toDouble()))
      put("address", address)
      put("savedAt", System.currentTimeMillis())
    }
    prefs.edit().putString("last_auto_location", j.toString()).apply()
  }

  fun getLastAutoLocationSummary(): String {
    val raw = prefs.getString("last_auto_location", null) ?: return ""
    return runCatching {
      val j = JSONObject(raw)
      val addr = j.optString("address")
      if (addr.isNotBlank()) addr else "${"%.5f".format(j.optDouble("lat"))}, ${"%.5f".format(j.optDouble("lng"))}"
    }.getOrDefault("")
  }

  suspend fun fetchSurveyorDashboard(session: UserSession): SurveyorDashboardData = withContext(Dispatchers.IO) {
    val text = httpGet("$apiBase/dashboard?surveyorId=${enc(session.surveyorId)}&surveyor=${enc(session.name)}")
    val json = JSONObject(text)
    if (json.optBoolean("unpublished", false)) {
      val cfg = parseAppConfig(json.optJSONObject("appConfig"))
      throw AppUnpublishedException(cfg, json.optString("error", cfg.unpublishMsg.ifBlank { "App paused by Admin" }))
    }
    if (json.optBoolean("blocked", false)) {
      throw SurveyorBlockedException(json.optInt("unreadChatCount", 0), json.optString("error", "Account blocked by Admin"))
    }
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Dashboard error"))
    prefs.edit().putString("dash_cache_${session.name}", text).apply()
    parseDashboard(json)
  }

  fun getCachedDashboard(name: String): SurveyorDashboardData? {
    val raw = prefs.getString("dash_cache_$name", null) ?: return null
    return runCatching { parseDashboard(JSONObject(raw)) }.getOrNull()
  }

  private fun parseDashboard(json: JSONObject): SurveyorDashboardData {
    val st = json.optJSONObject("stats") ?: JSONObject()
    val sal = json.optJSONObject("salary") ?: JSONObject()
    val wal = json.optJSONObject("giftSummary") ?: JSONObject()
    val orders = parseOrders(json.optJSONArray("orders") ?: JSONArray())

    val nArr = json.optJSONArray("notifications") ?: JSONArray()
    val notifs = buildList {
      for (i in 0 until nArr.length()) {
        val n = nArr.getJSONObject(i)
        add(
          AppNotificationItem(
            id = n.optString("id"),
            title = n.optString("title"),
            message = n.optString("message"),
            eventType = n.optString("eventType"),
            isRead = n.optBoolean("isRead", false),
            createdAt = n.optString("createdAt")
          )
        )
      }
    }

    val hArr = json.optJSONArray("history") ?: JSONArray()
    val history = buildList {
      for (i in 0 until hArr.length()) {
        val h = hArr.getJSONObject(i)
        add(
          SurveyHistoryItem(
            surveyId = h.optString("surveyId"),
            poleId = h.optString("poleId"),
            poleType = h.optString("poleType"),
            address = h.optString("address"),
            lat = h.optDouble("lat", 0.0),
            lng = h.optDouble("lng", 0.0),
            accuracy = h.optString("accuracy"),
            stepCount = h.optString("stepCount"),
            giftInr = h.optDouble("giftInr", 0.0),
            createdAt = h.optString("createdAt"),
            pendingSync = false
          )
        )
      }
    }

    val remoteBook = parseDeliveryBook(json.optJSONObject("deliveryBook"))
    if (remoteBook.deliveryAddress.isNotBlank() || remoteBook.receiverMobile.isNotBlank() || remoteBook.deliveryPincode.isNotBlank()) {
      saveDeliveryAddress(remoteBook)
    }

    val spinObj = json.optJSONObject("spinStatus") ?: JSONObject()
    return SurveyorDashboardData(
      totalPoles = st.optInt("totalPoles", 0),
      todayPoles = st.optInt("todayPoles", 0),
      todayGift = st.optDouble("todayGift", 0.0),
      salary = SalaryInfo(
        monthlySalary = sal.optDouble("monthlySalary", 0.0),
        paidSalary = sal.optDouble("paidSalary", 0.0),
        pendingSalary = sal.optDouble("pendingSalary", 0.0),
        salaryNote = sal.optString("salaryNote"),
        lastPaidAt = sal.optString("lastPaidAt")
      ),
      wallet = GiftWallet(
        lifetimeEarned = wal.optDouble("lifetimeEarned", 0.0),
        reservedAmount = wal.optDouble("reservedAmount", 0.0),
        spentAmount = wal.optDouble("spentAmount", 0.0),
        availableBalance = wal.optDouble("availableBalance", 0.0)
      ),
      orders = orders,
      notifications = notifs,
      unreadNotifications = json.optInt("unreadNotifications", 0),
      unreadChatCount = json.optInt("unreadChatCount", 0),
      active = json.optJSONObject("surveyor")?.optBoolean("active", true) ?: true,
      history = history,
      appConfig = parseAppConfig(json.optJSONObject("appConfig")),
      spinUsedToday = spinObj.optBoolean("spinUsedToday", false),
      lastSpinTodayAmount = spinObj.optDouble("lastSpinTodayAmount", 0.0)
    )
  }

  private fun parseOrders(arr: JSONArray): List<GiftOrderItem> = buildList {
    for (i in 0 until arr.length()) {
      val o = arr.getJSONObject(i)
      add(
        GiftOrderItem(
          giftRequestId = o.optString("giftRequestId"),
          surveyorName = o.optString("surveyorName"),
          platform = o.optString("platform"),
          productUrl = o.optString("productUrl"),
          productName = o.optString("productName"),
          reservedAmount = o.optDouble("reservedAmount", 0.0),
          actualPaidAmount = o.optDouble("actualPaidAmount", 0.0),
          receiverName = o.optString("receiverName"),
          receiverMobile = o.optString("receiverMobile"),
          deliveryAddress = o.optString("deliveryAddress"),
          deliveryPincode = o.optString("deliveryPincode"),
          orderStatus = o.optString("orderStatus"),
          externalOrderId = o.optString("externalOrderId"),
          trackingUrl = o.optString("trackingUrl"),
          expectedDelivery = o.optString("expectedDelivery"),
          deliveryOtpAvailable = o.optBoolean("deliveryOtpAvailable", false),
          deliveryOtp = o.optString("deliveryOtp"),
          statusSource = o.optString("statusSource"),
          adminRemarks = o.optString("adminRemarks")
        )
      )
    }
  }

  data class ExtractedProductInfo(
    val platform: String = "Amazon",
    val productName: String = "",
    val price: Double = 0.0,
    val resolvedUrl: String = ""
  )

  fun extractProductQuickHints(rawInput: String): ExtractedProductInfo {
    val raw = rawInput.trim()
    val urlMatch = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE).find(raw)?.value ?: raw
    val platform = when {
      urlMatch.contains("flipkart", ignoreCase = true) || urlMatch.contains("fkrt", ignoreCase = true) -> "Flipkart"
      urlMatch.contains("meesho", ignoreCase = true) -> "Meesho"
      else -> "Amazon"
    }
    val priceMatch = Regex("(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE).find(raw)
    val hintPrice = priceMatch?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    val slugName = runCatching {
      val clean = urlMatch.substringBefore("?").substringBefore("#")
      val segs = clean.replace(Regex("^https?://[^/]+", RegexOption.IGNORE_CASE), "").split("/").filter { it.isNotBlank() }
      segs.firstOrNull { seg ->
        seg !in listOf("dp", "gp", "p", "product", "s") &&
          !Regex("^[A-Z0-9]{8,}$").matches(seg) &&
          !Regex("^itm[a-z0-9]+$", RegexOption.IGNORE_CASE).matches(seg) &&
          seg.contains("-") && seg.length > 5
      }?.let { java.net.URLDecoder.decode(it, "UTF-8").replace(Regex("[-_+]+"), " ").trim() }
    }.getOrNull().orEmpty()
    return ExtractedProductInfo(platform = platform, productName = slugName, price = hintPrice, resolvedUrl = urlMatch)
  }

  suspend fun extractProductFromUrl(rawInput: String): ExtractedProductInfo = withContext(Dispatchers.IO) {
    val quick = extractProductQuickHints(rawInput)
    if (!quick.resolvedUrl.startsWith("http://") && !quick.resolvedUrl.startsWith("https://")) return@withContext quick

    // 1. Try direct fetch from user's own Android carrier IP (avoids datacenter bot blocks)
    var best = fetchProductHtmlDirectly(quick)

    // 2. Supplement any missing field from backend edge/Apps Script extractor
    if (best.productName.isBlank() || best.price <= 0.0) {
      runCatching {
        val json = JSONObject(httpGet("$apiBase/extract-product?url=${enc(rawInput.trim())}"))
        if (json.optBoolean("ok", false)) {
          val srvName = json.optString("productName")
          val srvPrice = json.optDouble("price", 0.0)
          val srvUrl = json.optString("resolvedUrl")
          best = best.copy(
            platform = json.optString("platform", best.platform).ifBlank { best.platform },
            productName = best.productName.ifBlank { srvName },
            price = if (best.price > 0.0) best.price else if (srvPrice > 0.0) srvPrice else best.price,
            resolvedUrl = best.resolvedUrl.ifBlank { srvUrl }
          )
        }
      }
    }
    if (best.productName.isBlank() && best.resolvedUrl.isNotBlank()) {
      val slugFallback = extractProductQuickHints(best.resolvedUrl).productName
      if (slugFallback.isNotBlank()) best = best.copy(productName = slugFallback)
    }
    best
  }

  private fun fetchProductHtmlDirectly(seed: ExtractedProductInfo): ExtractedProductInfo {
    return runCatching {
      var currentUrl = seed.resolvedUrl
      var hops = 0
      var conn: HttpURLConnection
      while (true) {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          instanceFollowRedirects = false
          connectTimeout = 7000
          readTimeout = 9000
          setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; SM-M066B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Mobile Safari/537.36")
          setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
        }
        val code = conn.responseCode
        if (code in listOf(301, 302, 303, 307, 308) && hops < 6) {
          val loc = conn.getHeaderField("Location") ?: break
          currentUrl = if (loc.startsWith("http")) loc else URL(URL(currentUrl), loc).toString()
          hops++
          continue
        }
        break
      }
      val html = if (conn.responseCode in 200..299) {
        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
      } else {
        ""
      }
      val plat = detectPlatformQuick(currentUrl)
      var name = seed.productName
      var price = seed.price

      if (html.isNotBlank()) {
        if (name.isBlank()) {
          val rawTitle = Regex("id=[\"']productTitle[\"'][^>]*>([\\s\\S]*?)</span>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
            ?: Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
            ?: Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:title[\"']", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
            ?: Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
          if (!rawTitle.isNullOrBlank()) {
            name = rawTitle.replace(Regex("<[^>]+>"), " ")
              .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
              .replace(Regex("\\s+"), " ").trim()
              .replace(Regex("^Buy\\s+", RegexOption.IGNORE_CASE), "")
              .replace(Regex("\\s+Online at Best Price.*$", RegexOption.IGNORE_CASE), "")
              .replace(Regex("\\s*[-:|]\\s*(?:Amazon\\.in|Flipkart\\.com|Meesho).*$", RegexOption.IGNORE_CASE), "")
              .take(120).trim()
          }
        }
        if (price <= 0.0) {
          val priceRegexes = listOf(
            Regex("<meta[^>]+(?:property|name)=[\"']product:price:amount[\"'][^>]+content=[\"']([0-9.,]+)[\"']", RegexOption.IGNORE_CASE),
            Regex("class=[\"'][^\"']*a-price-whole[^\"']*[\"'][^>]*>\\s*([0-9,]+)", RegexOption.IGNORE_CASE),
            Regex("\"priceAmount\"\\s*:\\s*\"?([0-9]+(?:\\.[0-9]{1,2})?)\"?"),
            Regex("\"selling_price\"\\s*:\\s*([0-9]+(?:\\.[0-9]{1,2})?)"),
            Regex("\"finalPrice\"\\s*:\\s*(?:\\{\"value\"\\s*:)?\\s*([0-9]+(?:\\.[0-9]{1,2})?)"),
            Regex("(?:₹|&#8377;|Rs\\.?)\\s*([1-9][0-9,]*(?:\\.[0-9]{1,2})?)")
          )
          for (re in priceRegexes) {
            val m = re.find(html)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            if (m != null && m > 0.0 && m < 1_000_000.0) {
              price = m
              break
            }
          }
        }
      }
      ExtractedProductInfo(platform = plat, productName = name, price = price, resolvedUrl = currentUrl)
    }.getOrDefault(seed)
  }

  private fun detectPlatformQuick(url: String): String = when {
    url.contains("flipkart", ignoreCase = true) || url.contains("fkrt", ignoreCase = true) -> "Flipkart"
    url.contains("meesho", ignoreCase = true) -> "Meesho"
    else -> "Amazon"
  }

  suspend fun requestGiftOrder(
    session: UserSession,
    platform: String,
    productUrl: String,
    productName: String,
    price: Double,
    addr: DeliveryAddressBook
  ) = withContext(Dispatchers.IO) {
    saveDeliveryAddress(addr)
    val body = JSONObject().apply {
      put("surveyorId", session.surveyorId)
      put("surveyor", session.name)
      put("platform", platform)
      put("productUrl", productUrl)
      put("productName", productName)
      put("requestedPrice", price)
      put("deliveryFee", 0.0)
      put("receiverName", addr.receiverName)
      put("receiverMobile", addr.receiverMobile)
      put("deliveryAddress", addr.deliveryAddress)
      put("deliveryPincode", addr.deliveryPincode)
    }
    val json = JSONObject(httpPost("$apiBase/gift/order", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Order request failed"))
  }

  suspend fun cancelGiftOrder(session: UserSession, giftRequestId: String) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("giftRequestId", giftRequestId)
      put("surveyorId", session.surveyorId)
      put("surveyor", session.name)
    }
    val json = JSONObject(httpPost("$apiBase/gift/cancel", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Cancel failed"))
  }

  suspend fun markNotificationsRead(role: String, user: String) = withContext(Dispatchers.IO) {
    runCatching {
      httpPost("$apiBase/notifications/read", JSONObject().apply {
        put("role", role)
        put("user", user)
      }.toString())
    }
  }

  suspend fun fetchAdminOverview(adminPin: String): AdminOverviewData = withContext(Dispatchers.IO) {
    val json = JSONObject(httpGet("$apiBase/admin/overview?adminPin=${enc(adminPin)}"))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Admin fetch error"))
    val totals = json.optJSONObject("totals") ?: JSONObject()
    val sArr = json.optJSONArray("surveyors") ?: JSONArray()
    val surveyors = buildList {
      for (i in 0 until sArr.length()) {
        val s = sArr.getJSONObject(i)
        add(
          AdminSurveyorSummary(
            surveyorId = s.optString("surveyorId"),
            name = s.optString("name"),
            phone = s.optString("phone"),
            email = s.optString("email"),
            deviceModel = s.optString("deviceModel"),
            deviceOs = s.optString("deviceOs"),
            appVersion = s.optString("appVersion"),
            active = s.optBoolean("active", true),
            poleCount = s.optInt("poleCount", 0),
            monthlySalary = s.optDouble("monthlySalary", 0.0),
            paidSalary = s.optDouble("paidSalary", 0.0),
            pendingSalary = s.optDouble("pendingSalary", 0.0),
            salaryNote = s.optString("salaryNote"),
            giftBalance = s.optDouble("giftBalance", 0.0)
          )
        )
      }
    }
    val devArr = json.optJSONArray("adminDevices") ?: JSONArray()
    val devices = buildList {
      for (i in 0 until devArr.length()) {
        val d = devArr.getJSONObject(i)
        add(
          AdminDeviceInfo(
            deviceId = d.optString("deviceId"),
            deviceModel = d.optString("deviceModel"),
            deviceOs = d.optString("deviceOs"),
            identifier = d.optString("identifier"),
            loginAt = d.optString("loginAt"),
            lastSeenAt = d.optString("lastSeenAt")
          )
        )
      }
    }
    val thArr = json.optJSONArray("chatThreads") ?: JSONArray()
    val threads = buildList {
      for (i in 0 until thArr.length()) {
        val t = thArr.getJSONObject(i)
        add(
          ChatThreadSummary(
            threadId = t.optString("threadId"),
            surveyorId = t.optString("surveyorId"),
            surveyorName = t.optString("surveyorName"),
            lastMessage = t.optString("lastMessage"),
            lastSenderRole = t.optString("lastSenderRole"),
            lastAt = t.optString("lastAt"),
            unreadCount = t.optInt("unreadCount", 0)
          )
        )
      }
    }
    val pArr = json.optJSONArray("recentPoles") ?: JSONArray()
    val markers = buildList {
      for (i in 0 until pArr.length()) {
        val p = pArr.getJSONObject(i)
        val lat = p.optString("lat").toDoubleOrNull() ?: continue
        val lng = p.optString("lng").toDoubleOrNull() ?: continue
        add(MapPoleMarker(p.optString("poleId"), p.optString("poleType"), lat, lng))
      }
    }
    AdminOverviewData(
      totalPoles = totals.optInt("totalPoles", 0),
      todayPoles = totals.optInt("todayPoles", 0),
      totalSurveyors = totals.optInt("totalSurveyors", 0),
      pendingSalaryTotal = totals.optDouble("pendingSalaryTotal", 0.0),
      pendingGiftOrders = totals.optInt("pendingGiftOrders", 0),
      maxAdminDevices = json.optInt("maxAdminDevices", 3),
      adminDevices = devices,
      unreadChatCount = json.optInt("unreadChatCount", 0),
      chatThreads = threads,
      surveyors = surveyors,
      markers = markers,
      orders = parseOrders(json.optJSONArray("orders") ?: JSONArray()),
      appConfig = parseAppConfig(json.optJSONObject("appConfig"))
    )
  }

  suspend fun adminUpdateAppConfig(
    adminPin: String,
    published: Boolean,
    unpublishMsg: String,
    latestVersionCode: Int,
    latestVersionName: String,
    updateApkUrl: String,
    updateNotes: String,
    sendUpdateNotification: Boolean
  ): AppConfigInfo = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("published", published)
      put("unpublishMsg", unpublishMsg)
      put("latestVersionCode", latestVersionCode)
      put("latestVersionName", latestVersionName)
      put("updateApkUrl", updateApkUrl)
      put("updateNotes", updateNotes)
      put("sendUpdateNotification", sendUpdateNotification)
    }
    val json = JSONObject(httpPost("$apiBase/admin/app-config", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "App config update failed"))
    parseAppConfig(json.optJSONObject("appConfig"))
  }

  suspend fun adminUpdateSalary(
    adminPin: String,
    surveyorId: String,
    surveyorName: String,
    monthly: Double,
    paid: Double,
    note: String
  ) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("surveyorId", surveyorId)
      put("surveyorName", surveyorName)
      put("monthlySalary", monthly)
      put("paidSalary", paid)
      put("salaryNote", note)
    }
    val json = JSONObject(httpPost("$apiBase/admin/salary", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Gift bonus update failed"))
  }

  suspend fun adminUpdateGiftOrder(
    adminPin: String,
    giftRequestId: String,
    status: String,
    externalOrderId: String,
    actualPaidAmount: String,
    expectedDelivery: String,
    trackingUrl: String,
    deliveryOtp: String,
    remarks: String
  ) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("giftRequestId", giftRequestId)
      put("orderStatus", status)
      put("externalOrderId", externalOrderId)
      put("actualPaidAmount", actualPaidAmount)
      put("expectedDelivery", expectedDelivery)
      put("trackingUrl", trackingUrl)
      put("deliveryOtp", deliveryOtp)
      put("adminRemarks", remarks)
    }
    val json = JSONObject(httpPost("$apiBase/admin/order", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Order update failed"))
  }

  suspend fun adminSendNotification(adminPin: String, targetUser: String, title: String, message: String) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("targetUser", targetUser)
      put("title", title)
      put("message", message)
    }
    val json = JSONObject(httpPost("$apiBase/admin/notify", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Notify failed"))
  }

  suspend fun sendNotificationEvent(adminPin: String, packageName: String, title: String, text: String) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("packageName", packageName)
      put("title", title)
      put("text", text)
    }
    httpPost("$apiBase/admin/notification-event", body.toString())
  }

  suspend fun pollGmailTracking(adminPin: String): Int = withContext(Dispatchers.IO) {
    val body = JSONObject().apply { put("adminPin", adminPin) }
    val json = JSONObject(httpPost("$apiBase/admin/poll-emails", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Gmail scan failed"))
    json.optInt("ordersUpdated", 0)
  }

  suspend fun adminRemoveDevice(adminPin: String, targetDeviceId: String): List<AdminDeviceInfo> = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("targetDeviceId", targetDeviceId)
    }
    val json = JSONObject(httpPost("$apiBase/admin/remove-device", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Remove device failed"))
    val arr = json.optJSONArray("adminDevices") ?: JSONArray()
    buildList {
      for (i in 0 until arr.length()) {
        val d = arr.getJSONObject(i)
        add(AdminDeviceInfo(d.optString("deviceId"), d.optString("deviceModel"), d.optString("deviceOs"), d.optString("identifier"), d.optString("loginAt"), d.optString("lastSeenAt")))
      }
    }
  }

  suspend fun adminToggleSurveyor(adminPin: String, surveyorId: String, surveyorName: String, active: Boolean) = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("adminPin", adminPin)
      put("surveyorId", surveyorId)
      put("surveyorName", surveyorName)
      put("active", active)
    }
    val json = JSONObject(httpPost("$apiBase/admin/toggle-surveyor", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Update surveyor status failed"))
  }

  data class ChatFetchResult(
    val messages: List<ChatMessageItem>,
    val threads: List<ChatThreadSummary>,
    val unreadCount: Int
  )

  private fun parseChatMessages(arr: JSONArray): List<ChatMessageItem> = buildList {
    for (i in 0 until arr.length()) {
      val m = arr.getJSONObject(i)
      add(
        ChatMessageItem(
          id = m.optString("id"),
          threadId = m.optString("threadId"),
          surveyorId = m.optString("surveyorId"),
          surveyorName = m.optString("surveyorName"),
          senderRole = m.optString("senderRole"),
          senderName = m.optString("senderName"),
          message = m.optString("message"),
          isRead = m.optBoolean("isRead", false),
          createdAt = m.optString("createdAt")
        )
      )
    }
  }

  suspend fun fetchChatMessages(
    role: String,
    adminPin: String = "",
    surveyorId: String = "",
    surveyorName: String = ""
  ): ChatFetchResult = withContext(Dispatchers.IO) {
    val params = buildString {
      append("role=").append(enc(role))
      if (adminPin.isNotBlank()) append("&adminPin=").append(enc(adminPin))
      if (surveyorId.isNotBlank()) append("&surveyorId=").append(enc(surveyorId))
      if (surveyorName.isNotBlank()) append("&surveyor=").append(enc(surveyorName))
    }
    val json = JSONObject(httpGet("$apiBase/chat?$params"))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Chat load failed"))
    val thArr = json.optJSONArray("threads") ?: JSONArray()
    val threads = buildList {
      for (i in 0 until thArr.length()) {
        val t = thArr.getJSONObject(i)
        add(
          ChatThreadSummary(
            threadId = t.optString("threadId"),
            surveyorId = t.optString("surveyorId"),
            surveyorName = t.optString("surveyorName"),
            lastMessage = t.optString("lastMessage"),
            lastSenderRole = t.optString("lastSenderRole"),
            lastAt = t.optString("lastAt"),
            unreadCount = t.optInt("unreadCount", 0)
          )
        )
      }
    }
    ChatFetchResult(
      messages = parseChatMessages(json.optJSONArray("messages") ?: JSONArray()),
      threads = threads,
      unreadCount = json.optInt("unreadCount", 0)
    )
  }

  suspend fun sendChatMessage(
    senderRole: String,
    adminPin: String = "",
    surveyorId: String,
    surveyorName: String,
    senderName: String,
    message: String
  ): List<ChatMessageItem> = withContext(Dispatchers.IO) {
    val body = JSONObject().apply {
      put("senderRole", senderRole)
      if (adminPin.isNotBlank()) put("adminPin", adminPin)
      put("surveyorId", surveyorId)
      put("surveyorName", surveyorName)
      put("senderName", senderName)
      put("message", message)
    }
    val json = JSONObject(httpPost("$apiBase/chat/send", body.toString()))
    if (!json.optBoolean("ok", false)) throw IllegalStateException(json.optString("error", "Send failed"))
    parseChatMessages(json.optJSONArray("messages") ?: JSONArray())
  }

  suspend fun markChatRead(
    role: String,
    adminPin: String = "",
    surveyorId: String = "",
    surveyorName: String = ""
  ) = withContext(Dispatchers.IO) {
    runCatching {
      val body = JSONObject().apply {
        put("role", role)
        if (adminPin.isNotBlank()) put("adminPin", adminPin)
        put("surveyorId", surveyorId)
        put("surveyorName", surveyorName)
      }
      httpPost("$apiBase/chat/read", body.toString())
    }
  }

  private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

  private fun httpGet(urlStr: String): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      instanceFollowRedirects = true
      connectTimeout = 12000
      readTimeout = 20000
    }
    val stream = if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
    return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
  }

  private fun httpPost(urlStr: String, body: String): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      instanceFollowRedirects = true
      doOutput = true
      connectTimeout = 15000
      readTimeout = 25000
      setRequestProperty("Content-Type", "text/plain; charset=utf-8")
    }
    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
    val stream = if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
    return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
  }
}
