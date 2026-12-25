package com.example.neltechpolesurvey.ui.main

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.neltechpolesurvey.data.GiftSummary
import com.example.neltechpolesurvey.data.NearbyCheckResult
import com.example.neltechpolesurvey.data.PhotoItem
import com.example.neltechpolesurvey.data.PoleSurveyState
import com.example.neltechpolesurvey.data.SavedSurveyRecord
import com.example.neltechpolesurvey.data.SurveyCatalog
import com.example.neltechpolesurvey.data.SurveyRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SuccessBannerState(
  val recordId: String,
  val poleId: String = "",
  val synced: Boolean,
  val rowNumber: Int? = null,
  val folderUrl: String = "",
  val sheetRowUrl: String = "",
  val qrData: String = "",
  val giftAwarded: Double = 0.0,
  val giftBalance: Double = 0.0,
  val canOrder: Boolean = false,
  val errorNote: String = ""
)

class MainScreenViewModel(private val repo: SurveyRepository) : ViewModel() {
  var survey by mutableStateOf(
    PoleSurveyState(
      surveyor = repo.getSavedSurveyor(),
      poleId = repo.getNextLocalPoleCode(),
      poleNumberPresent = "yes"
    )
  )
    private set

  var currentStep by mutableStateOf(0)
    private set

  var editingRecordId by mutableStateOf<String?>(null)
    private set

  var endpointUrl by mutableStateOf(repo.getEndpointUrl())
    private set

  var savedRecords by mutableStateOf(repo.readRecords())
    private set

  var giftSummary by mutableStateOf(repo.getCachedGiftSummary(repo.getSavedSurveyor()))
    private set

  var isSubmitting by mutableStateOf(false)
    private set

  var isQuickLocating by mutableStateOf(false)
    private set

  var isCheckingNearby by mutableStateOf(false)
    private set

  var nearbyCheckResult by mutableStateOf<NearbyCheckResult?>(null)
    private set

  var quickSurveyBannerMsg by mutableStateOf("")
    private set

  var isSyncing by mutableStateOf(false)
    private set

  var isRefreshingGift by mutableStateOf(false)
    private set

  var isPlacingOrder by mutableStateOf(false)
    private set

  var connectionStatus by mutableStateOf("")
    private set

  var toastMessage by mutableStateOf<String?>(null)
    private set

  var successState by mutableStateOf<SuccessBannerState?>(null)
    private set

  var showSavedDialog by mutableStateOf(false)
  var showSettingsDialog by mutableStateOf(false)
  var showGiftDialog by mutableStateOf(false)

  init {
    refreshGift(silent = true)
    refreshNextPoleIdSilently()
  }

  private fun refreshNextPoleIdSilently() {
    viewModelScope.launch {
      val next = repo.fetchNextPoleCode()
      if (editingRecordId == null && (survey.poleId.isBlank() || survey.poleId.startsWith("ecpo-", ignoreCase = true))) {
        survey = survey.copy(poleId = next, poleNumberPresent = "yes")
      }
    }
  }

  fun setStep(step: Int) {
    currentStep = step.coerceIn(0, SurveyCatalog.stepTitles.lastIndex)
  }

  fun nextStep() {
    if (currentStep == 0 && !validateStepZero(requireDistrict = false)) return
    if (currentStep < SurveyCatalog.stepTitles.lastIndex) {
      currentStep += 1
    }
  }

  fun prevStep() {
    if (currentStep > 0) currentStep -= 1
  }

  private fun validateStepZero(requireDistrict: Boolean = false): Boolean {
    if (survey.surveyor.isBlank()) {
      toastMessage = "Please enter Surveyor Name"
      return false
    }
    if (requireDistrict && survey.district.isBlank()) {
      toastMessage = "Please select District"
      return false
    }
    return true
  }

  fun updateSurvey(transform: (PoleSurveyState) -> PoleSurveyState) {
    val updated = transform(survey)
    if (updated.surveyor != survey.surveyor) {
      repo.setSavedSurveyor(updated.surveyor)
    }
    survey = updated
  }

  fun togglePurpose(purposeKey: String) {
    val current = survey.purposes.toMutableList()
    if (current.contains(purposeKey)) current.remove(purposeKey) else current.add(purposeKey)
    survey = survey.copy(purposes = current)
  }

  fun setChecklistAnswer(key: String, value: String) {
    val next = survey.checklist.toMutableMap()
    next[key] = value
    survey = survey.copy(checklist = next)
  }

  fun startQuickLocate() {
    isQuickLocating = true
    quickSurveyBannerMsg = "Capturing GPS & fetching address (Street, Area, Village, Pincode, District)..."
  }

  fun onQuickLocateFailed(msg: String) {
    isQuickLocating = false
    quickSurveyBannerMsg = msg
    toastMessage = msg
  }

  fun setGpsLocation(lat: String, lng: String, accuracy: String, source: String = "GPS", isQuick: Boolean = false) {
    survey = survey.copy(
      lat = lat,
      lng = lng,
      accuracy = accuracy,
      locationSource = source
    )
    viewModelScope.launch {
      if (isQuick && (!survey.noPoleId && (survey.poleId.isBlank() || survey.poleId.startsWith("ecpo-", ignoreCase = true)))) {
        val nextPole = repo.fetchNextPoleCode()
        survey = survey.copy(poleId = nextPole, poleNumberPresent = "yes")
      }
      val latD = lat.toDoubleOrNull()
      val lngD = lng.toDoubleOrNull()
      if (latD != null && lngD != null) {
        val addr = repo.reverseGeocode(latD, lngD)
        survey = survey.copy(
          street = addr.street.ifBlank { survey.street },
          area = addr.area.ifBlank { survey.area },
          village = addr.village.ifBlank { survey.village },
          pincode = addr.pincode.ifBlank { survey.pincode },
          district = addr.district.ifBlank { survey.district }
        )
        val parts = listOf(addr.street, addr.area, addr.village, addr.pincode, addr.district).filter { it.isNotBlank() }
        quickSurveyBannerMsg = if (parts.isNotEmpty()) {
          "Auto-filled (${survey.poleId}): ${parts.joinToString(", ")} (Editable)"
        } else {
          "GPS saved (${survey.poleId}). Address unavailable; edit fields manually."
        }
        toastMessage = "GPS & Address auto-filled (${survey.poleId})"
      } else {
        quickSurveyBannerMsg = "GPS captured"
        toastMessage = "GPS coordinates captured"
      }
      isQuickLocating = false
      if (latD != null && lngD != null) {
        checkNearbyPoles(silent = true)
      }
    }
  }

  fun checkNearbyPoles(silent: Boolean = false) {
    val latD = survey.lat.toDoubleOrNull()
    val lngD = survey.lng.toDoubleOrNull()
    if (latD == null || lngD == null || kotlin.math.abs(latD) > 90 || kotlin.math.abs(lngD) > 180) {
      if (!silent) toastMessage = "Capture GPS or enter valid Latitude / Longitude first"
      return
    }
    viewModelScope.launch {
      isCheckingNearby = true
      try {
        val res = repo.checkNearbyPoles(
          lat = latD,
          lng = lngD,
          radiusMeters = 10.0,
          excludeId = editingRecordId.orEmpty()
        )
        nearbyCheckResult = res
        if (res.alreadySurveyedNearby) {
          val first = res.matches.first()
          toastMessage = "⚠ Pole already surveyed ${first.distanceMeters}m away (${first.poleId.ifBlank { first.surveyId }})"
        } else if (!silent) {
          toastMessage = "✅ Clear: no survey within 10m (Total: ${res.totalSurveys})"
        }
      } finally {
        isCheckingNearby = false
      }
    }
  }

  fun showMessage(msg: String) {
    toastMessage = msg
  }

  fun dismissToast() {
    toastMessage = null
  }

  fun attachPhoto(slot: String, uri: Uri) {
    viewModelScope.launch {
      try {
        val dataUrl = withContext(Dispatchers.IO) { repo.encodeImageToDataUrl(uri) }
        if (dataUrl.isBlank()) {
          toastMessage = "Could not read selected photo"
          return@launch
        }
        val nextPhotos = survey.photos.toMutableMap()
        nextPhotos[slot] = PhotoItem(
          dataUrl = dataUrl,
          capturedAt = nowIso(),
          lat = survey.lat,
          lng = survey.lng,
          uploaded = false
        )
        survey = survey.copy(photos = nextPhotos)
        toastMessage = "Photo attached to $slot"
      } catch (t: Throwable) {
        toastMessage = "Photo error: ${t.message}"
      }
    }
  }

  fun removePhoto(slot: String) {
    val nextPhotos = survey.photos.toMutableMap()
    nextPhotos.remove(slot)
    survey = survey.copy(photos = nextPhotos)
  }

  fun saveDraft() {
    val now = nowIso()
    val id = editingRecordId ?: generateSurveyId()
    val existing = savedRecords.firstOrNull { it.id == id }
    val record = SavedSurveyRecord(
      id = id,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now,
      status = "draft",
      synced = false,
      rowNumber = existing?.rowNumber,
      folderUrl = existing?.folderUrl.orEmpty(),
      sheetRowUrl = existing?.sheetRowUrl.orEmpty(),
      qrData = existing?.qrData.orEmpty(),
      state = survey
    )
    repo.saveLocalRecord(record)
    editingRecordId = id
    savedRecords = repo.readRecords()
    toastMessage = "Saved draft ($id)"
  }

  fun submitSurvey() {
    if (!validateStepZero(requireDistrict = false)) {
      currentStep = 0
      return
    }
    if (isSubmitting) return

    viewModelScope.launch {
      isSubmitting = true
      try {
        if (!survey.noPoleId && survey.poleId.isBlank()) {
          val nextPole = repo.fetchNextPoleCode()
          survey = survey.copy(poleId = nextPole, poleNumberPresent = "yes")
        }
        if (survey.poleId.isNotBlank()) {
          repo.bumpEcpoCounter(survey.poleId)
        }

        val now = nowIso()
        val id = editingRecordId ?: generateSurveyId()
        val existing = savedRecords.firstOrNull { it.id == id }
        val baseRecord = SavedSurveyRecord(
          id = id,
          createdAt = existing?.createdAt ?: now,
          updatedAt = now,
          status = "submitted",
          synced = false,
          rowNumber = existing?.rowNumber,
          folderUrl = existing?.folderUrl.orEmpty(),
          sheetRowUrl = existing?.sheetRowUrl.orEmpty(),
          qrData = existing?.qrData.orEmpty(),
          state = survey
        )
        repo.saveLocalRecord(baseRecord)
        editingRecordId = id

        val res = withContext(Dispatchers.IO) { repo.submitSurveyToBackend(baseRecord) }
        if (res.ok) {
          val finalState = if (res.poleId.isNotBlank() && !baseRecord.state.noPoleId) {
            baseRecord.state.copy(poleId = res.poleId)
          } else baseRecord.state
          val updatedPhotos = finalState.photos.mapValues { (slot, item) ->
            val driveUrl = res.photoUrls[slot].orEmpty()
            val fileId = res.photoFileIds[slot].orEmpty()
            if (driveUrl.isNotBlank()) item.copy(driveUrl = driveUrl, driveFileId = fileId, uploaded = true) else item
          }
          val qrText = res.qrData.ifBlank {
            buildFallbackQrData(id, finalState, res.rowNumber, res.sheetRowUrl)
          }
          val syncedRecord = baseRecord.copy(
            synced = true,
            rowNumber = res.rowNumber ?: baseRecord.rowNumber,
            folderUrl = res.folderUrl.ifBlank { baseRecord.folderUrl },
            sheetRowUrl = res.sheetRowUrl.ifBlank { baseRecord.sheetRowUrl },
            qrData = qrText,
            state = finalState.copy(photos = updatedPhotos)
          )
          repo.saveLocalRecord(syncedRecord)
          savedRecords = repo.readRecords()
          giftSummary = giftSummary.copy(
            surveyor = survey.surveyor.ifBlank { "Surveyor" },
            balance = res.giftBalance,
            totalEarned = res.totalEarned,
            totalRedeemed = res.totalRedeemed,
            canOrder = res.canOrder
          )
          successState = SuccessBannerState(
            recordId = id,
            poleId = finalState.poleId,
            synced = true,
            rowNumber = res.rowNumber,
            folderUrl = syncedRecord.folderUrl,
            sheetRowUrl = syncedRecord.sheetRowUrl,
            qrData = qrText,
            giftAwarded = res.giftAwarded,
            giftBalance = res.giftBalance,
            canOrder = res.canOrder
          )
          refreshGift(silent = true)
        } else {
          savedRecords = repo.readRecords()
          successState = SuccessBannerState(
            recordId = id,
            poleId = survey.poleId,
            synced = false,
            qrData = buildFallbackQrData(id, survey, null, ""),
            errorNote = res.error.ifBlank { "Saved locally. Sync when online for Sheet Row QR." }
          )
        }
      } catch (t: Throwable) {
        savedRecords = repo.readRecords()
        val id = editingRecordId ?: "LOCAL"
        successState = SuccessBannerState(
          recordId = id,
          poleId = survey.poleId,
          synced = false,
          qrData = buildFallbackQrData(id, survey, null, ""),
          errorNote = t.message ?: "Saved offline"
        )
      } finally {
        isSubmitting = false
      }
    }
  }

  fun syncPending() {
    if (isSyncing) return
    val pending = savedRecords.filter { it.status == "submitted" && !it.synced }
    if (pending.isEmpty()) {
      toastMessage = "All submitted surveys are already synced"
      return
    }
    viewModelScope.launch {
      isSyncing = true
      var syncedCount = 0
      var lastError = ""
      try {
        for (rec in pending) {
          val res = withContext(Dispatchers.IO) { repo.submitSurveyToBackend(rec) }
          if (res.ok) {
            val updatedPhotos = rec.state.photos.mapValues { (slot, item) ->
              val driveUrl = res.photoUrls[slot].orEmpty()
              val fileId = res.photoFileIds[slot].orEmpty()
              if (driveUrl.isNotBlank()) item.copy(driveUrl = driveUrl, driveFileId = fileId, uploaded = true) else item
            }
            val finalState = if (res.poleId.isNotBlank() && !rec.state.noPoleId) rec.state.copy(poleId = res.poleId) else rec.state
            val qrText = res.qrData.ifBlank { buildFallbackQrData(rec.id, finalState, res.rowNumber, res.sheetRowUrl) }
            repo.saveLocalRecord(
              rec.copy(
                synced = true,
                rowNumber = res.rowNumber ?: rec.rowNumber,
                folderUrl = res.folderUrl.ifBlank { rec.folderUrl },
                sheetRowUrl = res.sheetRowUrl.ifBlank { rec.sheetRowUrl },
                qrData = qrText,
                state = finalState.copy(photos = updatedPhotos)
              )
            )
            syncedCount += 1
          } else {
            lastError = res.error
          }
        }
        savedRecords = repo.readRecords()
        refreshGift(silent = true)
        toastMessage = if (syncedCount > 0) {
          "Synced $syncedCount of ${pending.size} surveys"
        } else {
          lastError.ifBlank { "Sync failed" }
        }
      } finally {
        isSyncing = false
      }
    }
  }

  fun viewRecordQr(record: SavedSurveyRecord) {
    val qr = record.qrData.ifBlank {
      buildFallbackQrData(record.id, record.state, record.rowNumber, record.sheetRowUrl)
    }
    successState = SuccessBannerState(
      recordId = record.id,
      poleId = record.state.poleId,
      synced = record.synced,
      rowNumber = record.rowNumber,
      folderUrl = record.folderUrl,
      sheetRowUrl = record.sheetRowUrl,
      qrData = qr
    )
    showSavedDialog = false
  }

  fun loadRecord(record: SavedSurveyRecord) {
    survey = record.state
    editingRecordId = record.id
    successState = null
    currentStep = 0
    showSavedDialog = false
    toastMessage = "Loaded ${record.id}"
  }

  fun newSurvey() {
    val keepSurveyor = survey.surveyor
    val nextLocal = repo.getNextLocalPoleCode()
    survey = PoleSurveyState(
      surveyor = keepSurveyor,
      poleId = nextLocal,
      poleNumberPresent = "yes"
    )
    editingRecordId = null
    successState = null
    nearbyCheckResult = null
    quickSurveyBannerMsg = ""
    currentStep = 0
    refreshNextPoleIdSilently()
  }

  fun updateEndpoint(url: String) {
    val trimmed = url.trim().ifBlank { SurveyCatalog.DEFAULT_ENDPOINT }
    repo.setEndpointUrl(trimmed)
    endpointUrl = trimmed
    connectionStatus = "Endpoint saved"
    refreshGift(silent = true)
    refreshNextPoleIdSilently()
  }

  fun resetEndpoint() {
    updateEndpoint(SurveyCatalog.DEFAULT_ENDPOINT)
  }

  fun testConnection() {
    viewModelScope.launch {
      connectionStatus = "Testing..."
      connectionStatus = withContext(Dispatchers.IO) { repo.pingBackend() }
    }
  }

  fun refreshGift(silent: Boolean = false) {
    viewModelScope.launch {
      if (!silent) isRefreshingGift = true
      try {
        val summary = withContext(Dispatchers.IO) {
          repo.fetchGiftSummary(survey.surveyor.ifBlank { "Surveyor" })
        }
        giftSummary = summary
        if (!silent) toastMessage = "Gift wallet updated"
      } catch (t: Throwable) {
        if (!silent) toastMessage = t.message ?: "Could not refresh Gift wallet"
      } finally {
        isRefreshingGift = false
      }
    }
  }

  fun placeGiftOrder(platform: String, amountText: String, orderLink: String, notes: String) {
    val amount = amountText.toDoubleOrNull() ?: giftSummary.balance
    if (orderLink.isBlank() || (!orderLink.startsWith("http://") && !orderLink.startsWith("https://"))) {
      toastMessage = "Paste a valid Amazon / Flipkart order URL (https://...)"
      return
    }
    if (amount < 100.0 || amount > giftSummary.balance) {
      toastMessage = "Amount must be between ₹100.00 and ₹${"%.2f".format(giftSummary.balance)}"
      return
    }
    viewModelScope.launch {
      isPlacingOrder = true
      try {
        val updated = withContext(Dispatchers.IO) {
          repo.placeGiftOrder(
            surveyor = survey.surveyor.ifBlank { "Surveyor" },
            platform = platform,
            amount = amount,
            orderLink = orderLink.trim(),
            notes = notes.trim()
          )
        }
        giftSummary = updated
        toastMessage = "Order link saved to Google Sheet!"
      } catch (t: Throwable) {
        toastMessage = "Order save failed: ${t.message}"
      } finally {
        isPlacingOrder = false
      }
    }
  }

  private fun buildFallbackQrData(id: String, s: PoleSurveyState, rowNum: Int?, rowUrl: String): String {
    return listOf(
      "NELTECH ELECTRIC POLE",
      "Pole: ${s.poleId.ifBlank { id }}",
      "Survey ID: $id",
      "Sheet Row: #${rowNum ?: "Pending"}",
      "Type: ${s.poleType.ifBlank { "-" }}",
      "Condition: ${s.condition.ifBlank { "-" }}",
      "Street: ${s.street.ifBlank { "-" }}",
      "Area: ${s.area.ifBlank { "-" }}",
      "Village: ${s.village.ifBlank { "-" }}",
      "Pincode: ${s.pincode.ifBlank { "-" }}",
      "District: ${s.district.ifBlank { "-" }}",
      "GPS: ${if (s.lat.isNotBlank() && s.lng.isNotBlank()) "${s.lat},${s.lng}" else "-"}",
      "Surveyor: ${s.surveyor.ifBlank { "Surveyor" }}",
      "Sheet: ${rowUrl.ifBlank { SurveyCatalog.SPREADSHEET_URL }}"
    ).joinToString("\n")
  }

  private fun nowIso(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date())
  }

  private fun generateSurveyId(): String {
    val fmt = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    val rand = (1000..9999).random()
    return "POLE-${fmt.format(Date())}-$rand"
  }
}
