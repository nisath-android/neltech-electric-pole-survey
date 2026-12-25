package com.example.neltechpolesurvey.ui.main

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.example.neltechpolesurvey.data.GiftSummary
import com.example.neltechpolesurvey.data.PhotoItem
import com.example.neltechpolesurvey.data.PoleSurveyState
import com.example.neltechpolesurvey.data.SavedSurveyRecord
import com.example.neltechpolesurvey.data.SurveyCatalog
import com.example.neltechpolesurvey.data.SurveyRepository
import com.example.neltechpolesurvey.ui.theme.NelBg
import com.example.neltechpolesurvey.ui.theme.NelGoldBg
import com.example.neltechpolesurvey.ui.theme.NelGoldInk
import com.example.neltechpolesurvey.ui.theme.NelGreen
import com.example.neltechpolesurvey.ui.theme.NelGreenLight
import com.example.neltechpolesurvey.ui.theme.NelInk
import com.example.neltechpolesurvey.ui.theme.NelLine
import com.example.neltechpolesurvey.ui.theme.NelMint
import com.example.neltechpolesurvey.ui.theme.NelMuted
import com.example.neltechpolesurvey.ui.theme.NelRed
import java.io.File
import java.util.Locale

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val vm: MainScreenViewModel = viewModel {
    MainScreenViewModel(SurveyRepository(context.applicationContext))
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(vm.toastMessage) {
    val msg = vm.toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      vm.dismissToast()
    }
  }

  var pendingCameraSlot by remember { mutableStateOf<String?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var pendingGallerySlot by remember { mutableStateOf<String?>(null) }

  val takePictureLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.TakePicture()
  ) { ok ->
    val slot = pendingCameraSlot
    val uri = pendingCameraUri
    if (ok && slot != null && uri != null) {
      vm.attachPhoto(slot, uri)
    }
    pendingCameraSlot = null
    pendingCameraUri = null
  }

  val cameraPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    val slot = pendingCameraSlot
    if (granted && slot != null) {
      val uri = createTempPhotoUri(context, slot)
      pendingCameraUri = uri
      takePictureLauncher.launch(uri)
    } else if (slot != null) {
      pendingCameraSlot = null
      vm.showMessage("Camera permission denied")
    }
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    val slot = pendingGallerySlot
    if (uri != null && slot != null) {
      vm.attachPhoto(slot, uri)
    }
    pendingGallerySlot = null
  }

  val locationPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { perms ->
    val ok = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (ok) {
      fetchSingleGps(context, onResult = { lat, lng, acc ->
        vm.setGpsLocation(lat, lng, acc, "GPS")
      }, onError = { vm.showMessage(it) })
    } else {
      vm.showMessage("Location permission denied")
    }
  }

  val pendingCount = vm.savedRecords.count { it.status == "submitted" && !it.synced }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = NelBg,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      SurveyTopBar(
        giftBalance = vm.giftSummary.balance,
        pendingCount = pendingCount,
        savedCount = vm.savedRecords.size,
        onGiftClick = {
          vm.refreshGift(silent = true)
          vm.showGiftDialog = true
        },
        onSyncClick = { vm.showSettingsDialog = true },
        onSavedClick = { vm.showSavedDialog = true }
      )
    },
    bottomBar = {
      if (vm.successState == null) {
        SurveyBottomBar(
          currentStep = vm.currentStep,
          isSubmitting = vm.isSubmitting,
          onBack = { vm.prevStep() },
          onNext = { vm.nextStep() },
          onSaveDraft = { vm.saveDraft() },
          onSubmit = { vm.submitSurvey() }
        )
      }
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      val success = vm.successState
      if (success != null) {
        SuccessScreen(
          state = success,
          onOpenGift = { vm.showGiftDialog = true },
          onOpenSheet = { openExternalUrl(context, SurveyCatalog.SPREADSHEET_URL) },
          onOpenFolder = {
            if (success.folderUrl.isNotBlank()) openExternalUrl(context, success.folderUrl)
          },
          onNewSurvey = { vm.newSurvey() }
        )
      } else {
        StepProgressHeader(
          currentStep = vm.currentStep,
          onStepSelect = { vm.setStep(it) }
        )

        when (vm.currentStep) {
          0 -> StepBasicDetails(vm.survey, vm::updateSurvey)
          1 -> StepGpsLocation(
            survey = vm.survey,
            onUpdate = vm::updateSurvey,
            onCaptureGps = {
              val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
              val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
              if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
                fetchSingleGps(context, onResult = { lat, lng, acc ->
                  vm.setGpsLocation(lat, lng, acc, "GPS")
                }, onError = { vm.showMessage(it) })
              } else {
                locationPermLauncher.launch(
                  arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
              }
            }
          )
          2 -> StepPoleTypeAndPurpose(vm.survey, vm::updateSurvey, vm::togglePurpose)
          3 -> StepConditionAndChecklist(vm.survey, vm::updateSurvey, vm::setChecklistAnswer)
          4 -> StepPhotosAndNotes(
            survey = vm.survey,
            onUpdate = vm::updateSurvey,
            onCapturePhoto = { slot ->
              pendingCameraSlot = slot
              val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
              if (cam == PackageManager.PERMISSION_GRANTED) {
                val uri = createTempPhotoUri(context, slot)
                pendingCameraUri = uri
                takePictureLauncher.launch(uri)
              } else {
                cameraPermLauncher.launch(Manifest.permission.CAMERA)
              }
            },
            onPickGallery = { slot ->
              pendingGallerySlot = slot
              galleryLauncher.launch("image/*")
            },
            onRemovePhoto = vm::removePhoto
          )
          5 -> StepReviewAndSubmit(vm.survey, vm.giftSummary)
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  if (vm.showGiftDialog) {
    GiftWalletDialog(
      summary = vm.giftSummary,
      isRefreshing = vm.isRefreshingGift,
      isPlacingOrder = vm.isPlacingOrder,
      onRefresh = { vm.refreshGift(silent = false) },
      onOpenStore = { url -> openExternalUrl(context, url) },
      onSaveOrder = vm::placeGiftOrder,
      onOpenSheet = { openExternalUrl(context, SurveyCatalog.SPREADSHEET_URL) },
      onDismiss = { vm.showGiftDialog = false }
    )
  }

  if (vm.showSettingsDialog) {
    SettingsDialog(
      endpointUrl = vm.endpointUrl,
      connectionStatus = vm.connectionStatus,
      pendingCount = pendingCount,
      isSyncing = vm.isSyncing,
      onSaveEndpoint = vm::updateEndpoint,
      onResetEndpoint = vm::resetEndpoint,
      onTestConnection = vm::testConnection,
      onSyncPending = vm::syncPending,
      onOpenSheet = { openExternalUrl(context, SurveyCatalog.SPREADSHEET_URL) },
      onDismiss = { vm.showSettingsDialog = false }
    )
  }

  if (vm.showSavedDialog) {
    SavedSurveysDialog(
      records = vm.savedRecords,
      isSyncing = vm.isSyncing,
      onSyncAll = vm::syncPending,
      onLoadRecord = vm::loadRecord,
      onDismiss = { vm.showSavedDialog = false }
    )
  }
}

@Composable
private fun SurveyTopBar(
  giftBalance: Double,
  pendingCount: Int,
  savedCount: Int,
  onGiftClick: () -> Unit,
  onSyncClick: () -> Unit,
  onSavedClick: () -> Unit
) {
  Surface(
    color = Color.White,
    shadowElevation = 2.dp
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "⚡ NelTech Pole Survey",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = NelInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "Electric Pole -> Google Sheet & Drive",
            fontSize = 11.sp,
            color = NelMuted
          )
        }
        Surface(
          onClick = onGiftClick,
          color = NelGoldBg,
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, Color(0xFFFDE68A))
        ) {
          Text(
            text = "🎁 ₹${String.format(Locale.US, "%.2f", giftBalance)}",
            color = NelGoldInk,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Surface(
          onClick = onSyncClick,
          color = if (pendingCount > 0) NelGoldBg else NelMint,
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, NelLine),
          modifier = Modifier.weight(1f)
        ) {
          Text(
            text = if (pendingCount > 0) "⏳ Pending ($pendingCount)" else "☁ Sync Settings",
            color = NelInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
        Surface(
          onClick = onSavedClick,
          color = Color(0xFFF9FAFB),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(1.dp, NelLine),
          modifier = Modifier.weight(1f)
        ) {
          Text(
            text = "📋 Saved ($savedCount)",
            color = NelInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun StepProgressHeader(
  currentStep: Int,
  onStepSelect: (Int) -> Unit
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = Color.White),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, NelLine)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        SurveyCatalog.stepTitles.indices.forEach { idx ->
          Box(
            modifier = Modifier
              .weight(1f)
              .height(6.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(if (idx <= currentStep) NelGreen else Color(0xFFE5E7EB))
          )
        }
      }

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        SurveyCatalog.stepTitles.forEachIndexed { idx, pair ->
          val active = idx == currentStep
          Surface(
            onClick = { onStepSelect(idx) },
            color = if (active) NelGreen else Color(0xFFF3F4F6),
            shape = RoundedCornerShape(999.dp)
          ) {
            Text(
              text = "${idx + 1}. ${pair.second}",
              color = if (active) Color.White else NelInk,
              fontSize = 11.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
          }
        }
      }

      val (tamil, english) = SurveyCatalog.stepTitles[currentStep]
      Text(text = tamil, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = NelInk)
      Text(text = english, fontSize = 12.sp, color = NelMuted)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StepBasicDetails(
  survey: PoleSurveyState,
  onUpdate: ((PoleSurveyState) -> PoleSurveyState) -> Unit
) {
  var districtExpanded by remember { mutableStateOf(false) }

  SectionCard {
    OutlinedTextField(
      value = survey.surveyor,
      onValueChange = { value -> onUpdate { it.copy(surveyor = value) } },
      label = { Text("Surveyor Name * (Gift account)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    ExposedDropdownMenuBox(
      expanded = districtExpanded,
      onExpandedChange = { districtExpanded = !districtExpanded }
    ) {
      OutlinedTextField(
        value = survey.district,
        onValueChange = {},
        readOnly = true,
        label = { Text("District / மாவட்டம் *") },
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = districtExpanded) },
        modifier = Modifier
          .fillMaxWidth()
          .menuAnchor()
      )
      ExposedDropdownMenu(
        expanded = districtExpanded,
        onDismissRequest = { districtExpanded = false }
      ) {
        SurveyCatalog.districts.forEach { d ->
          DropdownMenuItem(
            text = { Text(d) },
            onClick = {
              onUpdate { it.copy(district = d) }
              districtExpanded = false
            }
          )
        }
      }
    }

    OutlinedTextField(
      value = survey.localBody,
      onValueChange = { value -> onUpdate { it.copy(localBody = value) } },
      label = { Text("Local Body / உள்ளாட்சி") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = survey.taluk,
        onValueChange = { value -> onUpdate { it.copy(taluk = value) } },
        label = { Text("Taluk / தாலுகா") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
      OutlinedTextField(
        value = survey.ward,
        onValueChange = { value -> onUpdate { it.copy(ward = value) } },
        label = { Text("Ward / வார்டு") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
    }

    OutlinedTextField(
      value = survey.street,
      onValueChange = { value -> onUpdate { it.copy(street = value) } },
      label = { Text("Street / Road Name") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
      value = survey.landmark,
      onValueChange = { value -> onUpdate { it.copy(landmark = value) } },
      label = { Text("Nearest Landmark") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = survey.poleId,
        onValueChange = { value -> onUpdate { it.copy(poleId = value) } },
        enabled = !survey.noPoleId,
        label = { Text("Pole ID / கம்ப எண்") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
      Spacer(Modifier.width(8.dp))
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Checkbox(
          checked = survey.noPoleId,
          onCheckedChange = { checked ->
            onUpdate { it.copy(noPoleId = checked, poleId = if (checked) "" else it.poleId) }
          }
        )
        Text("No ID", fontSize = 11.sp, color = NelMuted)
      }
    }

    Text("கம்ப எண் உள்ளதா? (Pole number present)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("yes" to "ஆம் / Yes", "no" to "இல்லை / No", "unknown" to "தெரியவில்லை").forEach { (k, label) ->
        ChoiceChip(
          selected = survey.poleNumberPresent == k,
          label = label,
          onClick = { onUpdate { it.copy(poleNumberPresent = k) } }
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepGpsLocation(
  survey: PoleSurveyState,
  onUpdate: ((PoleSurveyState) -> PoleSurveyState) -> Unit,
  onCaptureGps: () -> Unit
) {
  SectionCard {
    Button(
      onClick = onCaptureGps,
      colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(12.dp)
    ) {
      Text("📍 Capture Current GPS Location", fontWeight = FontWeight.Bold)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = survey.lat,
        onValueChange = { v -> onUpdate { it.copy(lat = v) } },
        label = { Text("Latitude") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
      OutlinedTextField(
        value = survey.lng,
        onValueChange = { v -> onUpdate { it.copy(lng = v) } },
        label = { Text("Longitude") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
    }

    OutlinedTextField(
      value = survey.accuracy,
      onValueChange = { v -> onUpdate { it.copy(accuracy = v) } },
      label = { Text("Accuracy (meters)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    Text("Location Source", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SurveyCatalog.locationSources.forEach { src ->
        ChoiceChip(
          selected = survey.locationSource == src,
          label = src,
          onClick = { onUpdate { it.copy(locationSource = src) } }
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepPoleTypeAndPurpose(
  survey: PoleSurveyState,
  onUpdate: ((PoleSurveyState) -> PoleSurveyState) -> Unit,
  onTogglePurpose: (String) -> Unit
) {
  SectionCard {
    Text("Pole Material / Type *", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
    SurveyCatalog.poleTypes.forEach { (key, eng, tam) ->
      val selected = survey.poleType == key
      Surface(
        onClick = { onUpdate { it.copy(poleType = key) } },
        color = if (selected) NelMint else Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NelGreen else NelLine),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(tam, fontWeight = FontWeight.Bold, color = NelInk, fontSize = 14.sp)
            Text(eng, color = NelMuted, fontSize = 12.sp)
          }
          if (selected) Text("✓ Selected", color = NelGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
      }
    }

    HorizontalDivider(color = NelLine)
    Text("Purpose (Multi-select)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SurveyCatalog.purposes.forEach { (k, label) ->
        ChoiceChip(
          selected = survey.purposes.contains(k),
          label = label,
          onClick = { onTogglePurpose(k) }
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = survey.height,
        onValueChange = { v -> onUpdate { it.copy(height = v) } },
        label = { Text("Height (meters)") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
      OutlinedTextField(
        value = survey.installation,
        onValueChange = { v -> onUpdate { it.copy(installation = v) } },
        label = { Text("Install Year") },
        singleLine = true,
        modifier = Modifier.weight(1f)
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepConditionAndChecklist(
  survey: PoleSurveyState,
  onUpdate: ((PoleSurveyState) -> PoleSurveyState) -> Unit,
  onAnswer: (String, String) -> Unit
) {
  SectionCard {
    Text("Overall Pole Condition *", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
    SurveyCatalog.conditions.forEach { (key, eng, tam) ->
      val selected = survey.condition == key
      Surface(
        onClick = { onUpdate { it.copy(condition = key) } },
        color = if (selected) NelMint else Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NelGreen else NelLine),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(tam, fontWeight = FontWeight.Bold, color = NelInk, fontSize = 14.sp)
            Text(eng, color = NelMuted, fontSize = 12.sp)
          }
          if (selected) Text("✓", color = NelGreen, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      }
    }

    HorizontalDivider(color = NelLine)
    Text("Inspection Checklist", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
    SurveyCatalog.checklistQuestions.forEach { (key, tam, eng) ->
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$tam ($eng)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NelInk)
        val opts = if (key == "replace") SurveyCatalog.replaceOptions else SurveyCatalog.standardOptions
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          opts.forEach { (optKey, optLabel) ->
            ChoiceChip(
              selected = survey.checklist[key] == optKey,
              label = optLabel,
              onClick = { onAnswer(key, optKey) }
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = survey.lastInspection,
      onValueChange = { v -> onUpdate { it.copy(lastInspection = v) } },
      label = { Text("Last Inspection Date (YYYY-MM-DD)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth()
    )

    Text("Maintenance Status", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SurveyCatalog.maintenanceOptions.forEach { m ->
        ChoiceChip(
          selected = survey.maintenance == m,
          label = m,
          onClick = { onUpdate { it.copy(maintenance = m) } }
        )
      }
    }
  }
}

@Composable
private fun StepPhotosAndNotes(
  survey: PoleSurveyState,
  onUpdate: ((PoleSurveyState) -> PoleSurveyState) -> Unit,
  onCapturePhoto: (String) -> Unit,
  onPickGallery: (String) -> Unit,
  onRemovePhoto: (String) -> Unit
) {
  SectionCard {
    Text("Pole Photos (Saved in Google Drive)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
    SurveyCatalog.photoSlots.forEach { (slot, tam, eng) ->
      PhotoSlotCard(
        slotKey = slot,
        title = "$tam ($eng)",
        photo = survey.photos[slot],
        onCamera = { onCapturePhoto(slot) },
        onGallery = { onPickGallery(slot) },
        onRemove = { onRemovePhoto(slot) }
      )
    }

    OutlinedTextField(
      value = survey.notes,
      onValueChange = { v -> onUpdate { it.copy(notes = v) } },
      label = { Text("Additional Field Notes") },
      minLines = 3,
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun PhotoSlotCard(
  slotKey: String,
  title: String,
  photo: PhotoItem?,
  onCamera: () -> Unit,
  onGallery: () -> Unit,
  onRemove: () -> Unit
) {
  val previewBitmap = remember(photo?.dataUrl) { decodeDataUrlBitmap(photo?.dataUrl.orEmpty()) }
  Surface(
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, NelLine),
    color = Color(0xFFFAFAFA),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = NelInk)
        if (photo != null) {
          Text(
            text = if (photo.uploaded) "✓ Drive" else "Attached",
            color = NelGreen,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }

      if (previewBitmap != null) {
        Image(
          bitmap = previewBitmap,
          contentDescription = slotKey,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(10.dp))
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = onCamera, modifier = Modifier.weight(1f)) {
          Text("📷 Camera", fontSize = 12.sp)
        }
        OutlinedButton(onClick = onGallery, modifier = Modifier.weight(1f)) {
          Text("🖼 Gallery", fontSize = 12.sp)
        }
        if (photo != null) {
          TextButton(onClick = onRemove) {
            Text("Remove", color = NelRed, fontSize = 12.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun StepReviewAndSubmit(
  survey: PoleSurveyState,
  giftSummary: GiftSummary
) {
  SectionCard {
    Text("Survey Summary", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NelInk)
    SummaryLine("Surveyor", survey.surveyor)
    SummaryLine("District", survey.district.ifBlank { "-" })
    SummaryLine("Local Body / Ward", "${survey.localBody} ${survey.ward}".trim().ifBlank { "-" })
    SummaryLine("Pole ID", if (survey.noPoleId) "No ID" else survey.poleId.ifBlank { "-" })
    SummaryLine("GPS", if (survey.lat.isNotBlank()) "${survey.lat}, ${survey.lng}" else "Not captured")
    SummaryLine("Pole Type", survey.poleType.ifBlank { "-" })
    SummaryLine("Condition", survey.condition.ifBlank { "-" })
    SummaryLine("Photos", "${survey.photos.size} attached")

    Surface(
      color = NelGoldBg,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, Color(0xFFFDE68A)),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("🎁 Surveyor Gift Reward", fontWeight = FontWeight.Bold, color = NelGoldInk, fontSize = 13.sp)
        Text(
          text = "Submitting adds a random ₹0.20 – ₹1.00 Gift to ${survey.surveyor.ifBlank { "Surveyor" }}. Current balance: ₹${String.format(Locale.US, "%.2f", giftSummary.balance)} / ₹100.00 (Amazon / Flipkart unlock).",
          color = NelGoldInk,
          fontSize = 12.sp
        )
      }
    }
  }
}

@Composable
private fun SuccessScreen(
  state: SuccessBannerState,
  onOpenGift: () -> Unit,
  onOpenSheet: () -> Unit,
  onOpenFolder: () -> Unit,
  onNewSurvey: () -> Unit
) {
  SectionCard {
    Text(
      text = if (state.synced) "✅ Saved to Google Sheet & Drive!" else "💾 Saved Offline (Pending Sync)",
      fontWeight = FontWeight.Bold,
      fontSize = 18.sp,
      color = if (state.synced) NelGreen else NelGoldInk
    )
    Text("Survey ID: ${state.recordId}", fontWeight = FontWeight.SemiBold, color = NelInk)
    if (state.rowNumber != null) {
      Text("Spreadsheet Row #${state.rowNumber}", color = NelMuted, fontSize = 13.sp)
    }
    if (state.errorNote.isNotBlank()) {
      Text(state.errorNote, color = NelRed, fontSize = 13.sp)
    }

    if (state.synced && state.giftAwarded > 0) {
      Surface(
        color = NelGoldBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFFFDE68A)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "🎁 +₹${String.format(Locale.US, "%.2f", state.giftAwarded)} credited under Gift!",
            fontWeight = FontWeight.Bold,
            color = NelGoldInk,
            fontSize = 15.sp
          )
          Text(
            text = "Gift Wallet Balance: ₹${String.format(Locale.US, "%.2f", state.giftBalance)} / ₹100.00",
            color = NelGoldInk,
            fontSize = 13.sp
          )
          if (state.canOrder) {
            Button(
              onClick = onOpenGift,
              colors = ButtonDefaults.buttonColors(containerColor = NelGoldInk)
            ) {
              Text("₹100+ Reached! Order via Amazon / Flipkart")
            }
          }
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(onClick = onOpenSheet, modifier = Modifier.weight(1f)) {
        Text("Open Sheet")
      }
      if (state.folderUrl.isNotBlank()) {
        OutlinedButton(onClick = onOpenFolder, modifier = Modifier.weight(1f)) {
          Text("Open Drive")
        }
      }
    }

    Button(
      onClick = onNewSurvey,
      colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
      modifier = Modifier.fillMaxWidth()
    ) {
      Text("+ Start New Pole Survey", fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun SurveyBottomBar(
  currentStep: Int,
  isSubmitting: Boolean,
  onBack: () -> Unit,
  onNext: () -> Unit,
  onSaveDraft: () -> Unit,
  onSubmit: () -> Unit
) {
  Surface(color = Color.White, shadowElevation = 6.dp) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (currentStep > 0) {
        OutlinedButton(onClick = onBack) {
          Text("Back")
        }
      }
      OutlinedButton(onClick = onSaveDraft) {
        Text("Draft")
      }
      if (currentStep < SurveyCatalog.stepTitles.lastIndex) {
        Button(
          onClick = onNext,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          modifier = Modifier.weight(1f)
        ) {
          Text("Next ->")
        }
      } else {
        Button(
          onClick = onSubmit,
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          modifier = Modifier.weight(1f)
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("Submit & Save")
          }
        }
      }
    }
  }
}

@Composable
private fun GiftWalletDialog(
  summary: GiftSummary,
  isRefreshing: Boolean,
  isPlacingOrder: Boolean,
  onRefresh: () -> Unit,
  onOpenStore: (String) -> Unit,
  onSaveOrder: (String, String, String, String) -> Unit,
  onOpenSheet: () -> Unit,
  onDismiss: () -> Unit
) {
  var platform by remember { mutableStateOf("Amazon") }
  var amountText by remember(summary.balance) {
    mutableStateOf(if (summary.balance >= 100.0) String.format(Locale.US, "%.2f", summary.balance) else "100.00")
  }
  var orderLink by remember { mutableStateOf("") }
  var orderNotes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("🎁 Surveyor Gift Wallet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        TextButton(onClick = onRefresh, enabled = !isRefreshing) {
          Text(if (isRefreshing) "..." else "Refresh")
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Surveyor: ${summary.surveyor}", fontWeight = FontWeight.SemiBold, color = NelInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatPill("Balance", "₹${String.format(Locale.US, "%.2f", summary.balance)}", Modifier.weight(1f))
          StatPill("Earned", "₹${String.format(Locale.US, "%.2f", summary.totalEarned)}", Modifier.weight(1f))
          StatPill("Ordered", "₹${String.format(Locale.US, "%.2f", summary.totalRedeemed)}", Modifier.weight(1f))
        }

        val progress = (summary.balance / summary.orderThreshold).toFloat().coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { progress },
          color = NelGreen,
          modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
        )
        Text(
          text = if (summary.canOrder) {
            "Unlocked! You can order via Amazon or Flipkart and save the order link to Google Sheets."
          } else {
            "Earn ₹0.20 – ₹1.00 random Gift on every survey. Need ₹${String.format(Locale.US, "%.2f", (summary.orderThreshold - summary.balance).coerceAtLeast(0.0))} more to reach ₹100."
          },
          fontSize = 12.sp,
          color = NelMuted
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { onOpenStore("https://www.amazon.in/") },
            enabled = summary.canOrder,
            modifier = Modifier.weight(1f)
          ) { Text("Amazon") }
          OutlinedButton(
            onClick = { onOpenStore("https://www.flipkart.com/") },
            enabled = summary.canOrder,
            modifier = Modifier.weight(1f)
          ) { Text("Flipkart") }
        }

        HorizontalDivider(color = NelLine)
        Text("Save Order Link to Spreadsheet", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Amazon", "Flipkart").forEach { p ->
            ChoiceChip(selected = platform == p, label = p, onClick = { platform = p })
          }
        }
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it },
          label = { Text("Order Amount (₹)") },
          singleLine = true,
          enabled = summary.canOrder,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = orderLink,
          onValueChange = { orderLink = it },
          label = { Text("Amazon / Flipkart Order URL *") },
          singleLine = true,
          enabled = summary.canOrder,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = orderNotes,
          onValueChange = { orderNotes = it },
          label = { Text("Product / Order Note") },
          singleLine = true,
          enabled = summary.canOrder,
          modifier = Modifier.fillMaxWidth()
        )
        Button(
          onClick = { onSaveOrder(platform, amountText, orderLink, orderNotes) },
          enabled = summary.canOrder && !isPlacingOrder,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(if (isPlacingOrder) "Saving..." else "Save Order Link to Sheet")
        }

        if (summary.recent.isNotEmpty()) {
          HorizontalDivider(color = NelLine)
          Text("Recent Gift Activity", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          summary.recent.take(6).forEach { tx ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${tx.entryType} (${tx.platform})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(tx.surveyId.ifBlank { tx.orderLink }, fontSize = 11.sp, color = NelMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              Text(
                text = (if (tx.amount >= 0) "+" else "") + "₹${String.format(Locale.US, "%.2f", tx.amount)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (tx.amount >= 0) NelGreen else NelRed
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onOpenSheet) { Text("Open Sheet") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

@Composable
private fun SettingsDialog(
  endpointUrl: String,
  connectionStatus: String,
  pendingCount: Int,
  isSyncing: Boolean,
  onSaveEndpoint: (String) -> Unit,
  onResetEndpoint: () -> Unit,
  onTestConnection: () -> Unit,
  onSyncPending: () -> Unit,
  onOpenSheet: () -> Unit,
  onDismiss: () -> Unit
) {
  var urlInput by remember(endpointUrl) { mutableStateOf(endpointUrl) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Cloud Sync Settings", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("Worker / Apps Script URL") },
          modifier = Modifier.fillMaxWidth()
        )
        if (connectionStatus.isNotBlank()) {
          Text(connectionStatus, fontSize = 12.sp, color = NelMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = { onSaveEndpoint(urlInput) },
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            modifier = Modifier.weight(1f)
          ) { Text("Save URL") }
          OutlinedButton(onClick = onTestConnection, modifier = Modifier.weight(1f)) {
            Text("Test")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onSyncPending,
            enabled = pendingCount > 0 && !isSyncing,
            modifier = Modifier.weight(1f)
          ) { Text(if (isSyncing) "Syncing..." else "Sync Pending ($pendingCount)") }
          OutlinedButton(onClick = onResetEndpoint, modifier = Modifier.weight(1f)) {
            Text("Default URL")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onOpenSheet) { Text("Open Sheet") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

@Composable
private fun SavedSurveysDialog(
  records: List<SavedSurveyRecord>,
  isSyncing: Boolean,
  onSyncAll: () -> Unit,
  onLoadRecord: (SavedSurveyRecord) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Saved Surveys (${records.size})", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (records.isEmpty()) {
          Text("No surveys saved on this device yet.", color = NelMuted, fontSize = 13.sp)
        } else {
          records.forEach { rec ->
            Surface(
              onClick = { onLoadRecord(rec) },
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, NelLine),
              color = Color.White,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(rec.id, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  Text(
                    text = if (rec.synced) "Synced" else if (rec.status == "draft") "Draft" else "Pending",
                    color = if (rec.synced) NelGreen else NelGoldInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
                Text(
                  text = "${rec.state.district.ifBlank { "-" }} • ${rec.state.poleType.ifBlank { "pole" }}",
                  fontSize = 12.sp,
                  color = NelMuted
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onSyncAll, enabled = !isSyncing) {
        Text(if (isSyncing) "Syncing..." else "Sync Pending")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    }
  )
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
  Card(
    colors = CardDefaults.cardColors(containerColor = Color.White),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, NelLine),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      content()
    }
  }
}

@Composable
private fun ChoiceChip(selected: Boolean, label: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    color = if (selected) NelMint else Color.White,
    shape = RoundedCornerShape(999.dp),
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) NelGreen else NelLine)
  ) {
    Text(
      text = label,
      color = if (selected) NelGreen else NelInk,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      fontSize = 12.sp,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
    )
  }
}

@Composable
private fun SummaryLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, color = NelMuted, fontSize = 13.sp)
    Text(value, color = NelInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
  }
}

@Composable
private fun StatPill(title: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    color = Color(0xFFF9FAFB),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, NelLine),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(title, fontSize = 10.sp, color = NelMuted)
      Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NelInk)
    }
  }
}

private fun createTempPhotoUri(context: Context, slot: String): Uri {
  val dir = File(context.cacheDir, "photos").apply { mkdirs() }
  val file = File(dir, "${slot}_${System.currentTimeMillis()}.jpg")
  return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun decodeDataUrlBitmap(dataUrl: String): ImageBitmap? {
  if (!dataUrl.contains(",")) return null
  return try {
    val raw = dataUrl.substringAfter(",")
    val bytes = Base64.decode(raw, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
  } catch (_: Throwable) {
    null
  }
}

private fun openExternalUrl(context: Context, url: String) {
  val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  context.startActivity(intent)
}

@SuppressLint("MissingPermission")
private fun fetchSingleGps(
  context: Context,
  onResult: (String, String, String) -> Unit,
  onError: (String) -> Unit
) {
  val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
  if (lm == null) {
    onError("Location service unavailable")
    return
  }
  val provider = when {
    lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
    else -> null
  }
  if (provider == null) {
    onError("Enable GPS / Location on device")
    return
  }

  val emitLocation = { loc: Location ->
    onResult(
      String.format(Locale.US, "%.6f", loc.latitude),
      String.format(Locale.US, "%.6f", loc.longitude),
      if (loc.hasAccuracy()) String.format(Locale.US, "%.1f", loc.accuracy) else ""
    )
  }

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    lm.getCurrentLocation(provider, CancellationSignal(), context.mainExecutor) { loc ->
      if (loc != null) {
        emitLocation(loc)
      } else {
        val last = lm.getLastKnownLocation(provider)
        if (last != null) emitLocation(last) else onError("GPS fix timed out; try outdoors or enter manually")
      }
    }
  } else {
    val last = lm.getLastKnownLocation(provider)
    if (last != null) {
      emitLocation(last)
    } else {
      @Suppress("DEPRECATION")
      lm.requestSingleUpdate(
        provider,
        object : LocationListener {
          override fun onLocationChanged(location: Location) = emitLocation(location)
          @Deprecated("Deprecated in Java")
          override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
          override fun onProviderEnabled(provider: String) {}
          override fun onProviderDisabled(provider: String) {}
        },
        Looper.getMainLooper()
      )
    }
  }
}
