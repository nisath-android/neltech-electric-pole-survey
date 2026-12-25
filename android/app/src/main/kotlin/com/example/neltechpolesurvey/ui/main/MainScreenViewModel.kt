package com.example.neltechpolesurvey.ui.main

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.neltechpolesurvey.data.GiftSummary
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
  val synced: Boolean,
  val rowNumber: Int? = null,
  val folderUrl: String = "",
  val giftAwarded: Double = 0.0,
  val giftBalance: Double = 0.0,
  val canOrder: Boolean = false,
  val errorNote: String = ""
)

class MainScreenViewModel(private val repo: SurveyRepository) : ViewModel() {
  var survey by mutableStateOf(PoleSurveyState(surveyor = repo.getSavedSurveyor()))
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
  }

  fun setStep(step: Int) {
    currentStep = step.coerceIn(0, SurveyCatalog.stepTitles.lastIndex)
  }

  fun nextStep() {
    if (currentStep == 0 && !validateStepZero()) return
    if (currentStep < SurveyCatalog.stepTitles.lastIndex) {
      currentStep += 1
    }
  }

  fun prevStep() {
    if (currentStep > 0) currentStep -= 1
  }

  private fun validateStepZero(): Boolean {
    if (survey.surveyor.isBlank()) {
      toastMessage = "Please enter Surveyor Name"
      return false
    }
    if (survey.district.isBlank()) {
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

  fun setGpsLocation(lat: String, lng: String, accuracy: String, source: String = "GPS") {
    survey = survey.copy(
      lat = lat,
      lng = lng,
      accuracy = accuracy,
      locationSource = source
    )
    toastMessage = "GPS coordinates captured"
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
      state = survey
    )
    repo.saveLocalRecord(record)
    editingRecordId = id
    savedRecords = repo.readRecords()
    toastMessage = "Saved draft ($id)"
  }

  fun submitSurvey() {
    if (!validateStepZero()) {
      currentStep = 0
      return
    }
    if (isSubmitting) return

    viewModelScope.launch {
      isSubmitting = true
      try {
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
          state = survey
        )
        repo.saveLocalRecord(baseRecord)
        editingRecordId = id

        val res = withContext(Dispatchers.IO) { repo.submitSurveyToBackend(baseRecord) }
        if (res.ok) {
          val updatedPhotos = baseRecord.state.photos.mapValues { (slot, item) ->
            val driveUrl = res.photoUrls[slot].orEmpty()
            val fileId = res.photoFileIds[slot].orEmpty()
            if (driveUrl.isNotBlank()) {
              item.copy(driveUrl = driveUrl, driveFileId = fileId, uploaded = true)
            } else {
              item
            }
          }
          val syncedRecord = baseRecord.copy(
            synced = true,
            rowNumber = res.rowNumber ?: baseRecord.rowNumber,
            folderUrl = res.folderUrl.ifBlank { baseRecord.folderUrl },
            state = baseRecord.state.copy(photos = updatedPhotos)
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
            synced = true,
            rowNumber = res.rowNumber,
            folderUrl = syncedRecord.folderUrl,
            giftAwarded = res.giftAwarded,
            giftBalance = res.giftBalance,
            canOrder = res.canOrder
          )
          refreshGift(silent = true)
        } else {
          savedRecords = repo.readRecords()
          successState = SuccessBannerState(
            recordId = id,
            synced = false,
            errorNote = res.error.ifBlank { "Saved locally. Sync when online." }
          )
        }
      } catch (t: Throwable) {
        savedRecords = repo.readRecords()
        successState = SuccessBannerState(
          recordId = editingRecordId ?: "LOCAL",
          synced = false,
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
            repo.saveLocalRecord(
              rec.copy(
                synced = true,
                rowNumber = res.rowNumber ?: rec.rowNumber,
                folderUrl = res.folderUrl.ifBlank { rec.folderUrl },
                state = rec.state.copy(photos = updatedPhotos)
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
    val keepDistrict = survey.district
    survey = PoleSurveyState(surveyor = keepSurveyor, district = keepDistrict)
    editingRecordId = null
    successState = null
    currentStep = 0
  }

  fun updateEndpoint(url: String) {
    val trimmed = url.trim().ifBlank { SurveyCatalog.DEFAULT_ENDPOINT }
    repo.setEndpointUrl(trimmed)
    endpointUrl = trimmed
    connectionStatus = "Endpoint saved"
    refreshGift(silent = true)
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
