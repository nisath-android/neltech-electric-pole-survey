package com.example.neltechpolesurvey.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SurveyRepository(private val context: Context) {
  private val prefs = context.getSharedPreferences("neltech_pole_survey", Context.MODE_PRIVATE)

  fun getEndpointUrl(): String =
    prefs.getString("endpoint_url", SurveyCatalog.DEFAULT_ENDPOINT)?.trim().orEmpty()
      .ifEmpty { SurveyCatalog.DEFAULT_ENDPOINT }

  fun setEndpointUrl(url: String) {
    val clean = url.trim()
    if (clean.isEmpty()) prefs.edit().remove("endpoint_url").apply()
    else prefs.edit().putString("endpoint_url", clean).apply()
  }

  fun getSavedSurveyor(): String =
    prefs.getString("surveyor_name", "Surveyor")?.trim().orEmpty().ifEmpty { "Surveyor" }

  fun setSavedSurveyor(name: String) {
    prefs.edit().putString("surveyor_name", name.trim().ifEmpty { "Surveyor" }).apply()
  }

  private fun parseEcpoNumber(poleId: String?): Int {
    val m = Regex("^ecpo-(\\d+)$", RegexOption.IGNORE_CASE).find(poleId?.trim().orEmpty()) ?: return 0
    return m.groupValues[1].toIntOrNull() ?: 0
  }

  fun getNextLocalPoleCode(): String {
    var maxNum = prefs.getInt("last_ecpo_num", 0)
    readRecords().forEach { rec ->
      val n = parseEcpoNumber(rec.state.poleId)
      if (n > maxNum) maxNum = n
    }
    return "ecpo-${maxNum + 1}"
  }

  fun bumpEcpoCounter(poleId: String?) {
    val n = parseEcpoNumber(poleId)
    if (n > prefs.getInt("last_ecpo_num", 0)) {
      prefs.edit().putInt("last_ecpo_num", n).apply()
    }
  }

  suspend fun fetchNextPoleCode(): String = withContext(Dispatchers.IO) {
    var maxNum = parseEcpoNumber(getNextLocalPoleCode()) - 1
    runCatching {
      val base = getEndpointUrl()
      val url = if (base.contains("/api/survey")) {
        base.replace("/api/survey", "/api/next-pole")
      } else {
        base + (if (base.contains("?")) "&" else "?") + "action=nextPoleNumber"
      }
      val text = httpGet(url)
      val json = JSONObject(text)
      if (json.optBoolean("ok", false)) {
        val remoteNext = json.optInt("nextNumber", 0)
        if (remoteNext - 1 > maxNum) maxNum = remoteNext - 1
      }
    }
    "ecpo-${maxNum + 1}"
  }

  private fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val sinLat = kotlin.math.sin(dLat / 2)
    val sinLng = kotlin.math.sin(dLng / 2)
    val a = sinLat * sinLat +
      kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
      sinLng * sinLng
    return 2 * r * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
  }

  suspend fun checkNearbyPoles(
    lat: Double,
    lng: Double,
    radiusMeters: Double = 10.0,
    excludeId: String = ""
  ): NearbyCheckResult = withContext(Dispatchers.IO) {
    val localRecs = readRecords()
    val localMatches = localRecs.mapNotNull { rec ->
      if (excludeId.isNotBlank() && rec.id == excludeId) return@mapNotNull null
      val rLat = rec.state.lat.toDoubleOrNull() ?: return@mapNotNull null
      val rLng = rec.state.lng.toDoubleOrNull() ?: return@mapNotNull null
      val d = haversineMeters(lat, lng, rLat, rLng)
      if (d <= radiusMeters) {
        NearbyPoleMatch(
          surveyId = rec.id,
          poleId = rec.state.poleId,
          surveyor = rec.state.surveyor.ifBlank { "Surveyor" },
          distanceMeters = (d * 10.0).roundToInt() / 10.0,
          poleType = rec.state.poleType,
          condition = rec.state.condition,
          street = rec.state.street,
          area = rec.state.area,
          village = rec.state.village,
          pincode = rec.state.pincode,
          district = rec.state.district,
          updatedAt = rec.updatedAt,
          rowNumber = rec.rowNumber,
          sheetRowUrl = rec.sheetRowUrl
        )
      } else null
    }

    var remoteTotal = localRecs.size
    var remoteWithGps = localMatches.size
    var remoteOk = false
    val remoteMatches = mutableListOf<NearbyPoleMatch>()

    runCatching {
      val base = getEndpointUrl()
      val query = "lat=${URLEncoder.encode(lat.toString(), "UTF-8")}" +
        "&lng=${URLEncoder.encode(lng.toString(), "UTF-8")}" +
        "&radius=${URLEncoder.encode(radiusMeters.toString(), "UTF-8")}" +
        "&excludeId=${URLEncoder.encode(excludeId, "UTF-8")}"
      val url = if (base.contains("/api/survey")) {
        base.replace("/api/survey", "/api/nearby-poles?$query")
      } else {
        base + (if (base.contains("?")) "&" else "?") + "action=nearbyPoles&$query"
      }
      val text = httpGet(url)
      val json = JSONObject(text)
      if (json.optBoolean("ok", false)) {
        remoteOk = true
        remoteTotal = json.optInt("totalSurveys", localRecs.size)
        remoteWithGps = json.optInt("totalWithGps", 0)
        val arr = json.optJSONArray("matches") ?: JSONArray()
        for (i in 0 until arr.length()) {
          val m = arr.getJSONObject(i)
          remoteMatches.add(
            NearbyPoleMatch(
              surveyId = m.optString("surveyId"),
              poleId = m.optString("poleId"),
              surveyor = m.optString("surveyor", "Surveyor"),
              distanceMeters = m.optDouble("distanceMeters", 0.0),
              poleType = m.optString("poleType"),
              condition = m.optString("condition"),
              street = m.optString("street"),
              area = m.optString("area"),
              village = m.optString("village"),
              pincode = m.optString("pincode"),
              district = m.optString("district"),
              updatedAt = m.optString("updatedAt"),
              rowNumber = if (m.has("rowNumber") && !m.isNull("rowNumber")) m.optInt("rowNumber") else null,
              sheetRowUrl = m.optString("sheetRowUrl")
            )
          )
        }
      }
    }

    val byId = LinkedHashMap<String, NearbyPoleMatch>()
    remoteMatches.forEach { byId[it.surveyId.ifBlank { "${it.poleId}:${it.rowNumber}" }] = it }
    localMatches.forEach { if (!byId.containsKey(it.surveyId)) byId[it.surveyId] = it }
    val merged = byId.values.sortedBy { it.distanceMeters }

    NearbyCheckResult(
      radiusMeters = radiusMeters,
      totalSurveys = remoteTotal,
      totalWithGps = remoteWithGps,
      alreadySurveyedNearby = merged.isNotEmpty(),
      matches = merged,
      offlineOnly = !remoteOk
    )
  }

  data class ReverseAddress(
    val street: String = "",
    val area: String = "",
    val village: String = "",
    val pincode: String = "",
    val district: String = ""
  )

  suspend fun reverseGeocode(lat: Double, lng: Double): ReverseAddress = withContext(Dispatchers.IO) {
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

    if (street.isBlank() || village.isBlank() || pincode.isBlank() || district.isBlank()) {
      runCatching {
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lng&addressdetails=1"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 8000
          readTimeout = 8000
          setRequestProperty("User-Agent", "NelTechPoleSurvey/1.0")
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

    val matchedDist = SurveyCatalog.districts.firstOrNull {
      it.equals(district, ignoreCase = true) || district.contains(it, ignoreCase = true)
    } ?: district

    ReverseAddress(street = street, area = area, village = village, pincode = pincode, district = matchedDist)
  }

  fun getCachedGiftSummary(surveyor: String): GiftSummary {
    val raw = prefs.getString("gift_cache_$surveyor", null) ?: return GiftSummary(surveyor = surveyor)
    return runCatching { parseGiftSummary(JSONObject(raw), surveyor) }.getOrDefault(GiftSummary(surveyor = surveyor))
  }

  private fun cacheGiftSummary(summary: GiftSummary) {
    val arr = JSONArray()
    summary.recent.forEach { tx ->
      arr.put(JSONObject().apply {
        put("transactionId", tx.transactionId)
        put("timestamp", tx.timestamp)
        put("entryType", tx.entryType)
        put("surveyId", tx.surveyId)
        put("platform", tx.platform)
        put("amount", tx.amount)
        put("orderLink", tx.orderLink)
      })
    }
    val json = JSONObject().apply {
      put("surveyor", summary.surveyor)
      put("totalEarned", summary.totalEarned)
      put("totalRedeemed", summary.totalRedeemed)
      put("balance", summary.balance)
      put("canOrder", summary.canOrder)
      put("orderThreshold", summary.orderThreshold)
      put("recent", arr)
    }
    prefs.edit().putString("gift_cache_${summary.surveyor}", json.toString()).apply()
  }

  fun readRecords(): List<SavedSurveyRecord> {
    val raw = prefs.getString("saved_records", "[]") ?: "[]"
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          add(parseRecord(arr.getJSONObject(i)))
        }
      }
    }.getOrDefault(emptyList())
  }

  fun saveLocalRecord(record: SavedSurveyRecord) {
    val current = readRecords().filterNot { it.id == record.id }.toMutableList()
    current.add(0, record)
    val arr = JSONArray()
    current.take(60).forEach { arr.put(serializeRecord(it)) }
    prefs.edit().putString("saved_records", arr.toString()).apply()
  }

  suspend fun encodeImageToDataUrl(uri: Uri): String = withContext(Dispatchers.IO) {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      ?: throw IllegalStateException("Unable to read image")
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    val maxDim = max(opts.outWidth, opts.outHeight).coerceAtLeast(1)
    var sample = 1
    while (maxDim / sample > 1800) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
      ?: throw IllegalStateException("Unsupported image format")
    val scale = min(1f, 900f / max(bmp.width, bmp.height).toFloat())
    val scaled = if (scale < 1f) {
      Bitmap.createScaledBitmap(bmp, (bmp.width * scale).roundToInt().coerceAtLeast(1), (bmp.height * scale).roundToInt().coerceAtLeast(1), true)
    } else bmp
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
    if (scaled !== bmp) scaled.recycle()
    bmp.recycle()
    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
  }

  suspend fun submitSurveyToBackend(record: SavedSurveyRecord): SurveySubmitResponse = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
      put("surveyType", "electric_pole")
      put("surveyor", record.state.surveyor.ifBlank { "Surveyor" })
      put("id", record.id)
      put("createdAt", record.createdAt)
      put("updatedAt", record.updatedAt)
      put("status", "submitted")
      put("answers", serializeAnswers(record.state))
    }
    val responseText = httpPostJson(getEndpointUrl(), payload.toString())
    val json = JSONObject(responseText)
    if (!json.optBoolean("ok", false)) {
      throw IllegalStateException(json.optString("error", "Backend returned error"))
    }
    val photoUrlsMap = mutableMapOf<String, String>()
    json.optJSONObject("photoUrls")?.let { obj ->
      obj.keys().forEach { k -> photoUrlsMap[k] = obj.optString(k) }
    }
    val photoIdsMap = mutableMapOf<String, String>()
    json.optJSONObject("photoFileIds")?.let { obj ->
      obj.keys().forEach { k -> photoIdsMap[k] = obj.optString(k) }
    }

    val resp = SurveySubmitResponse(
      ok = true,
      id = json.optString("id", record.id),
      poleId = json.optString("poleId", record.state.poleId),
      rowNumber = if (json.has("rowNumber") && !json.isNull("rowNumber")) json.optInt("rowNumber") else null,
      folderUrl = json.optString("folderUrl", ""),
      sheetRowUrl = json.optString("sheetRowUrl", ""),
      qrData = json.optString("qrData", ""),
      giftAwarded = json.optDouble("giftAwarded", 0.0),
      giftBalance = json.optDouble("giftBalance", 0.0),
      totalEarned = json.optDouble("totalEarned", 0.0),
      totalRedeemed = json.optDouble("totalRedeemed", 0.0),
      canOrder = json.optBoolean("canOrder", false),
      photoUrls = photoUrlsMap,
      photoFileIds = photoIdsMap
    )
    bumpEcpoCounter(resp.poleId)

    val surveyor = record.state.surveyor.ifBlank { "Surveyor" }
    val prev = getCachedGiftSummary(surveyor)
    val recent = prev.recent.toMutableList()
    if (resp.giftAwarded > 0) {
      recent.add(0, GiftTransaction("", record.updatedAt, "Survey Reward", resp.id, "", resp.giftAwarded, ""))
    }
    cacheGiftSummary(
      GiftSummary(
        surveyor = surveyor,
        totalEarned = resp.totalEarned,
        totalRedeemed = resp.totalRedeemed,
        balance = resp.giftBalance,
        canOrder = resp.canOrder,
        recent = recent.take(15)
      )
    )
    resp
  }

  suspend fun fetchGiftSummary(surveyor: String): GiftSummary = withContext(Dispatchers.IO) {
    val base = getEndpointUrl()
    val url = if (base.contains("/api/survey")) {
      base.replace("/api/survey", "/api/gift?surveyor=" + URLEncoder.encode(surveyor, "UTF-8"))
    } else {
      base + (if (base.contains("?")) "&" else "?") + "action=giftSummary&surveyor=" + URLEncoder.encode(surveyor, "UTF-8")
    }
    val text = httpGet(url)
    val json = JSONObject(text)
    if (!json.optBoolean("ok", false)) {
      throw IllegalStateException(json.optString("error", "Failed to load Gift balance"))
    }
    val summary = parseGiftSummary(json, surveyor)
    cacheGiftSummary(summary)
    summary
  }

  suspend fun placeGiftOrder(surveyor: String, platform: String, amount: Double, orderLink: String, notes: String): GiftSummary = withContext(Dispatchers.IO) {
    val base = getEndpointUrl()
    val url = if (base.contains("/api/survey")) base.replace("/api/survey", "/api/gift/order") else base
    val payload = JSONObject().apply {
      put("action", "placeGiftOrder")
      put("surveyor", surveyor)
      put("platform", platform)
      put("amount", amount)
      put("orderLink", orderLink)
      put("notes", notes)
    }
    val text = httpPostJson(url, payload.toString())
    val json = JSONObject(text)
    if (!json.optBoolean("ok", false)) {
      throw IllegalStateException(json.optString("error", "Failed to save order"))
    }
    val summary = parseGiftSummary(json, surveyor)
    cacheGiftSummary(summary)
    summary
  }

  suspend fun pingBackend(): String = withContext(Dispatchers.IO) {
    val base = getEndpointUrl()
    val url = if (base.contains("/api/survey")) base.replace("/api/survey", "/api/health")
    else base + (if (base.contains("?")) "&" else "?") + "action=ping"
    httpGet(url)
  }

  private fun httpGet(urlStr: String): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 15000
      readTimeout = 25000
      instanceFollowRedirects = true
    }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
    val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    if (code !in 200..299) throw IllegalStateException("HTTP $code: $text")
    return text
  }

  private fun httpPostJson(urlStr: String, body: String): String {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 20000
      readTimeout = 45000
      instanceFollowRedirects = true
      setRequestProperty("Content-Type", "text/plain; charset=utf-8")
    }
    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
    val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    if (code !in 200..299) throw IllegalStateException("HTTP $code: $text")
    return text
  }

  private fun parseGiftSummary(json: JSONObject, fallbackSurveyor: String): GiftSummary {
    val recentArr = json.optJSONArray("recent") ?: JSONArray()
    val recent = buildList {
      for (i in 0 until recentArr.length()) {
        val o = recentArr.getJSONObject(i)
        add(
          GiftTransaction(
            transactionId = o.optString("transactionId"),
            timestamp = o.optString("timestamp"),
            entryType = o.optString("entryType"),
            surveyId = o.optString("surveyId"),
            platform = o.optString("platform"),
            amount = o.optDouble("amount", 0.0),
            orderLink = o.optString("orderLink")
          )
        )
      }
    }
    val bal = json.optDouble("balance", 0.0)
    return GiftSummary(
      surveyor = json.optString("surveyor", fallbackSurveyor),
      totalEarned = json.optDouble("totalEarned", 0.0),
      totalRedeemed = json.optDouble("totalRedeemed", 0.0),
      balance = bal,
      canOrder = json.optBoolean("canOrder", bal >= 100.0),
      orderThreshold = json.optDouble("orderThreshold", 100.0),
      recent = recent
    )
  }

  private fun serializeAnswers(s: PoleSurveyState): JSONObject = JSONObject().apply {
    put("surveyor", s.surveyor)
    if (s.district.isNotBlank()) put("district", s.district)
    if (s.localBody.isNotBlank()) put("localBody", s.localBody)
    if (s.taluk.isNotBlank()) put("taluk", s.taluk)
    if (s.ward.isNotBlank()) put("ward", s.ward)
    if (s.street.isNotBlank()) put("street", s.street)
    if (s.area.isNotBlank()) put("area", s.area)
    if (s.village.isNotBlank()) put("village", s.village)
    if (s.pincode.isNotBlank()) put("pincode", s.pincode)
    if (s.landmark.isNotBlank()) put("landmark", s.landmark)
    if (s.poleId.isNotBlank()) put("poleId", s.poleId)
    if (s.noPoleId) put("noPoleId", true)
    if (s.poleNumberPresent.isNotBlank()) put("poleNumberPresent", s.poleNumberPresent)
    if (s.lat.isNotBlank()) put("lat", s.lat)
    if (s.lng.isNotBlank()) put("lng", s.lng)
    if (s.accuracy.isNotBlank()) put("accuracy", s.accuracy)
    if (s.locationSource.isNotBlank()) put("locationSource", s.locationSource)
    if (s.poleType.isNotBlank()) put("poleType", s.poleType)
    if (s.purposes.isNotEmpty()) put("purpose", JSONArray(s.purposes))
    if (s.height.isNotBlank()) put("height", s.height)
    if (s.installation.isNotBlank()) put("installation", s.installation)
    if (s.condition.isNotBlank()) put("condition", s.condition)
    s.checklist.forEach { (k, v) -> if (v.isNotBlank()) put(k, v) }
    if (s.lastInspection.isNotBlank()) put("lastInspection", s.lastInspection)
    if (s.maintenance.isNotBlank()) put("maintenance", s.maintenance)
    s.photos.forEach { (k, p) ->
      put("photo_$k", JSONObject().apply {
        if (p.dataUrl.isNotBlank()) put("data", p.dataUrl)
        if (p.driveUrl.isNotBlank()) put("driveUrl", p.driveUrl)
        if (p.driveFileId.isNotBlank()) put("driveFileId", p.driveFileId)
        if (p.capturedAt.isNotBlank()) put("capturedAt", p.capturedAt)
        if (p.lat.isNotBlank()) put("lat", p.lat)
        if (p.lng.isNotBlank()) put("lng", p.lng)
        put("uploaded", p.uploaded)
      })
    }
    if (s.notes.isNotBlank()) put("notes", s.notes)
  }

  private fun serializeRecord(r: SavedSurveyRecord): JSONObject = JSONObject().apply {
    put("id", r.id)
    put("createdAt", r.createdAt)
    put("updatedAt", r.updatedAt)
    put("status", r.status)
    put("synced", r.synced)
    if (r.rowNumber != null) put("rowNumber", r.rowNumber)
    put("folderUrl", r.folderUrl)
    if (r.sheetRowUrl.isNotBlank()) put("sheetRowUrl", r.sheetRowUrl)
    if (r.qrData.isNotBlank()) put("qrData", r.qrData)
    put("answers", serializeAnswers(r.state))
  }

  private fun parseRecord(o: JSONObject): SavedSurveyRecord {
    val a = o.optJSONObject("answers") ?: JSONObject()
    val purposesArr = a.optJSONArray("purpose") ?: JSONArray()
    val purposes = buildList { for (i in 0 until purposesArr.length()) add(purposesArr.optString(i)) }
    val checklist = mutableMapOf<String, String>()
    SurveyCatalog.checklistQuestions.forEach { (k, _, _) ->
      val v = a.optString(k, "")
      if (v.isNotBlank()) checklist[k] = v
    }
    val photos = mutableMapOf<String, PhotoItem>()
    SurveyCatalog.photoSlots.forEach { (k, _, _) ->
      a.optJSONObject("photo_$k")?.let { p ->
        photos[k] = PhotoItem(
          dataUrl = p.optString("data"),
          driveUrl = p.optString("driveUrl"),
          driveFileId = p.optString("driveFileId"),
          capturedAt = p.optString("capturedAt"),
          lat = p.optString("lat"),
          lng = p.optString("lng"),
          uploaded = p.optBoolean("uploaded", false)
        )
      }
    }
    return SavedSurveyRecord(
      id = o.optString("id"),
      createdAt = o.optString("createdAt"),
      updatedAt = o.optString("updatedAt"),
      status = o.optString("status", "draft"),
      synced = o.optBoolean("synced", false),
      rowNumber = if (o.has("rowNumber") && !o.isNull("rowNumber")) o.optInt("rowNumber") else null,
      folderUrl = o.optString("folderUrl", ""),
      sheetRowUrl = o.optString("sheetRowUrl", ""),
      qrData = o.optString("qrData", ""),
      state = PoleSurveyState(
        surveyor = a.optString("surveyor", "Surveyor"),
        district = a.optString("district"),
        localBody = a.optString("localBody"),
        taluk = a.optString("taluk"),
        ward = a.optString("ward"),
        street = a.optString("street"),
        area = a.optString("area"),
        village = a.optString("village"),
        pincode = a.optString("pincode"),
        landmark = a.optString("landmark"),
        poleId = a.optString("poleId"),
        noPoleId = a.optBoolean("noPoleId", false),
        poleNumberPresent = a.optString("poleNumberPresent"),
        lat = a.optString("lat"),
        lng = a.optString("lng"),
        accuracy = a.optString("accuracy"),
        locationSource = a.optString("locationSource"),
        poleType = a.optString("poleType"),
        purposes = purposes,
        height = a.optString("height"),
        installation = a.optString("installation"),
        condition = a.optString("condition"),
        checklist = checklist,
        lastInspection = a.optString("lastInspection"),
        maintenance = a.optString("maintenance"),
        photos = photos,
        notes = a.optString("notes")
      )
    )
  }
}
