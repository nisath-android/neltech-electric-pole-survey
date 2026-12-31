package com.example.neltechpolesurvey.ui.main

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.neltech.polesurvey.BuildConfig
import com.neltech.polesurvey.R
import com.example.neltechpolesurvey.data.AdminDeviceInfo
import com.example.neltechpolesurvey.data.AdminSurveyorSummary
import com.example.neltechpolesurvey.data.ChatMessageItem
import com.example.neltechpolesurvey.data.ChatThreadSummary
import com.example.neltechpolesurvey.data.DeliveryAddressBook
import com.example.neltechpolesurvey.data.FastLocationFetcher
import com.example.neltechpolesurvey.data.GiftOrderItem
import com.example.neltechpolesurvey.data.MapPoleMarker
import com.example.neltechpolesurvey.data.PoleType
import com.example.neltechpolesurvey.data.QrCodeHelper
import com.example.neltechpolesurvey.data.StepSensorTracker
import com.example.neltechpolesurvey.data.SurveyHistoryItem
import com.example.neltechpolesurvey.data.SurveyRepository
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.example.neltechpolesurvey.ui.theme.NelBg
import com.example.neltechpolesurvey.ui.theme.NelGoldAccent
import com.example.neltechpolesurvey.ui.theme.NelGoldBg
import com.example.neltechpolesurvey.ui.theme.NelGoldInk
import com.example.neltechpolesurvey.ui.theme.NelGreen
import com.example.neltechpolesurvey.ui.theme.NelInk
import com.example.neltechpolesurvey.ui.theme.NelLine
import com.example.neltechpolesurvey.ui.theme.NelMint
import com.example.neltechpolesurvey.ui.theme.NelMuted
import com.example.neltechpolesurvey.ui.theme.NelRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  sharedProductText: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
  triggerAppUpdate: Boolean = false,
  onAppUpdateTriggered: () -> Unit = {},
  openTabFromNotif: String? = null,
  onNotifTabConsumed: () -> Unit = {},
  rapidCaptureTriggerTick: Int = 0,
  onRapidVolumeTriggerActiveChanged: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val vm: MainScreenViewModel = viewModel {
    MainScreenViewModel(context.applicationContext, SurveyRepository(context.applicationContext))
  }

  // Configure osmdroid tile cache privately inside app cacheDir
  LaunchedEffect(Unit) {
    val cfg = Configuration.getInstance()
    cfg.userAgentValue = context.packageName
    val base = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    cfg.osmdroidBasePath = base
    cfg.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
  }

  // Live Step Sensor + Accelerometer tracker
  val stepTracker = remember { StepSensorTracker(context.applicationContext) }
  val voiceHelper = remember { VoiceGuideHelper(context.applicationContext) }
  DisposableEffect(Unit) {
    stepTracker.start()
    val mainHandler = Handler(Looper.getMainLooper())
    val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val netCb = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        mainHandler.post { vm.updateConnectivityState(true) }
      }

      override fun onLost(network: Network) {
        mainHandler.post { vm.updateConnectivityState(vm.repo.isNetworkAvailable()) }
      }

      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        mainHandler.post { vm.updateConnectivityState(online) }
      }
    }
    runCatching {
      val req = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
      cm?.registerNetworkCallback(req, netCb)
    }
    onDispose {
      runCatching { cm?.unregisterNetworkCallback(netCb) }
      stepTracker.stop()
      voiceHelper.shutdown()
    }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(vm.toastMessage) {
    val msg = vm.toastMessage
    if (!msg.isNullOrBlank()) {
      if (vm.session == null && vm.voiceGuidanceEnabled) {
        voiceHelper.speak(msg, vm.lang)
      }
      snackbarHostState.showSnackbar(msg)
      vm.dismissToast()
    }
  }

  var showLocDetailsSheet by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var showNotifSheet by remember { mutableStateOf(false) }
  var showGiftRequestSheet by remember { mutableStateOf(false) }
  var showMyOrdersSheet by remember { mutableStateOf(false) }

  var editSalaryTarget by remember { mutableStateOf<AdminSurveyorSummary?>(null) }
  var editOrderTarget by remember { mutableStateOf<GiftOrderItem?>(null) }
  var showAdminNotifySheet by remember { mutableStateOf(false) }
  var showAdminAppControlSheet by remember { mutableStateOf(false) }
  var showEnquiryChatTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
  var showAdminInboxSheet by remember { mutableStateOf(false) }
  var showAdminDevicesSheet by remember { mutableStateOf(false) }
  var showProfileScreen by remember { mutableStateOf(false) }
  var showLogoutConfirmDialog by remember { mutableStateOf(false) }
  var showSplash by remember { mutableStateOf(true) }

  LaunchedEffect(Unit) {
    delay(1300L)
    showSplash = false
  }

  LaunchedEffect(openTabFromNotif, vm.session?.role) {
    val tab = openTabFromNotif
    if (!tab.isNullOrBlank() && vm.session?.role == "SURVEYOR") {
      showProfileScreen = false
      when (tab) {
        "gifts" -> {
          vm.setSurveyorTab(1)
          showMyOrdersSheet = true
        }
        "profile" -> showProfileScreen = true
        else -> vm.setSurveyorTab(0)
      }
      onNotifTabConsumed()
    }
  }

  LaunchedEffect(triggerAppUpdate, vm.appConfig.updateApkUrl) {
    if (triggerAppUpdate && vm.appConfig.updateApkUrl.isNotBlank()) {
      onAppUpdateTriggered()
      vm.triggerDirectApkUpdate()
    }
  }

  LaunchedEffect(sharedProductText) {
    if (!sharedProductText.isNullOrBlank() && vm.session?.role == "SURVEYOR") {
      vm.pendingSharedLink = sharedProductText
      vm.setSurveyorTab(1)
      showGiftRequestSheet = true
      onSharedLinkConsumed()
    }
  }

  val s = AppStrings.forLang(vm.lang)

  val startFastLocationFetch: () -> Unit = {
    val snap = stepTracker.snapshot()
    vm.updateStepSnapshot(snap)
    vm.startLocating()
    FastLocationFetcher.fetchLocation(
      context = context,
      hybridEnabled = vm.hybridEngineEnabled,
      isMoving = snap.isMoving,
      onPreviewFix = { vm.onLocationFix(it, isFinal = false) },
      onFinalFix = { vm.onLocationFix(it, isFinal = true) },
      onError = { vm.onLocationError(it) }
    )
  }

  val gpsResolutionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartIntentSenderForResult()
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK || FastLocationFetcher.isLocationEnabled(context)) {
      startFastLocationFetch()
    } else {
      vm.onLocationError(s.turnOnGpsMsg)
    }
  }

  val gpsSettingsFallbackLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) {
    if (FastLocationFetcher.isLocationEnabled(context)) {
      startFastLocationFetch()
    } else {
      vm.onLocationError(s.turnOnGpsMsg)
    }
  }

  val enableLocationAndFetch: () -> Unit = {
    val act = context as? Activity
    if (act != null) {
      FastLocationFetcher.ensureLocationEnabled(
        activity = act,
        onEnabled = { startFastLocationFetch() },
        onResolutionRequired = { req -> gpsResolutionLauncher.launch(req) },
        onSettingsFallback = {
          gpsSettingsFallbackLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }
      )
    } else if (FastLocationFetcher.isLocationEnabled(context)) {
      startFastLocationFetch()
    } else {
      vm.onLocationError(s.turnOnGpsMsg)
    }
  }

  val permLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { perms ->
    val locOk = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (locOk) {
      enableLocationAndFetch()
    } else {
      vm.onLocationError(s.locationPermDeniedMsg)
    }
  }

  val requestLocationAndSensors: () -> Unit = {
    vm.updateStepSnapshot(stepTracker.snapshot())
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (fine || coarse) {
      enableLocationAndFetch()
    } else {
      val ask = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ask.add(Manifest.permission.ACTIVITY_RECOGNITION)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.add(Manifest.permission.POST_NOTIFICATIONS)
      permLauncher.launch(ask.toTypedArray())
    }
  }

  val fetchLiveGpsForScannedQr: () -> Unit = {
    FastLocationFetcher.fetchLocation(
      context = context,
      hybridEnabled = vm.hybridEngineEnabled,
      isMoving = stepTracker.snapshot().isMoving,
      onPreviewFix = { vm.updateScannedQrWithLocation(it) },
      onFinalFix = { vm.updateScannedQrWithLocation(it) },
      onError = { vm.failScannedQrLocation(it) }
    )
  }

  val qrGalleryPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri != null) {
      val decoded = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          val bmp = BitmapFactory.decodeStream(stream)
          if (bmp != null) QrCodeHelper.decodeQrFromBitmap(bmp) else null
        }
      }.getOrNull()
      if (decoded.isNullOrBlank()) {
        vm.showToast(s.qrInvalidMsg)
      } else if (vm.handleScannedQrText(decoded)) {
        fetchLiveGpsForScannedQr()
      }
    }
  }

  val launchQrScanner: () -> Unit = {
    val opts = GmsBarcodeScannerOptions.Builder()
      .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
      .enableAutoZoom()
      .build()
    GmsBarcodeScanning.getClient(context, opts).startScan()
      .addOnSuccessListener { barcode ->
        val raw = barcode.rawValue.orEmpty()
        if (vm.handleScannedQrText(raw)) {
          fetchLiveGpsForScannedQr()
        }
      }
      .addOnFailureListener {
        qrGalleryPicker.launch("image/*")
      }
  }

  val activeSession = vm.session

  // Auto-fetch GPS on Survey screen entry & auto-save every N seconds (default 5s)
  LaunchedEffect(activeSession?.surveyorId, activeSession?.role, vm.surveyorPage, vm.locationIntervalSec, vm.isRapidSurveyMode) {
    if (activeSession?.role == "SURVEYOR" && vm.surveyorPage == 0 && !vm.isRapidSurveyMode) {
      val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
      val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
      if (!fine && !coarse) {
        if (vm.currentFix == null) requestLocationAndSensors()
        return@LaunchedEffect
      }
      if (!FastLocationFetcher.isLocationEnabled(context)) {
        if (vm.currentFix == null) enableLocationAndFetch()
        return@LaunchedEffect
      }
      if (vm.currentFix == null) {
        startFastLocationFetch()
      }
      while (true) {
        delay(vm.locationIntervalSec.coerceAtLeast(5) * 1000L)
        if (FastLocationFetcher.isLocationEnabled(context)) {
          val snap = stepTracker.snapshot()
          vm.updateStepSnapshot(snap)
          FastLocationFetcher.fetchLocation(
            context = context,
            hybridEnabled = vm.hybridEngineEnabled,
            isMoving = snap.isMoving,
            onPreviewFix = { vm.onLocationFix(it, isFinal = false, silentToast = true) },
            onFinalFix = { vm.onLocationFix(it, isFinal = true, silentToast = true) },
            onError = {}
          )
        }
      }
    }
  }
  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = NelBg,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      Surface(color = NelGreen, shadowElevation = 4.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Image(
            painter = painterResource(id = R.drawable.epo_app_logo),
            contentDescription = s.appTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(24.dp).clip(CircleShape)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = s.appTitle,
              color = Color.White,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp,
              maxLines = 1
            )
            Text(
              text = s.appSubtitle,
              color = Color.White.copy(alpha = 0.85f),
              fontSize = 9.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
              onClick = { vm.toggleLang() },
              color = Color.White.copy(alpha = 0.14f),
              shape = RoundedCornerShape(999.dp)
            ) {
              Text(
                "🌐 ${s.langBadge}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                maxLines = 1
              )
            }
            if (activeSession?.role == "SURVEYOR") {
              Surface(
                onClick = { showProfileScreen = !showProfileScreen },
                color = if (showProfileScreen) NelGoldAccent else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp)
              ) {
                Text(
                  "👤",
                  color = if (showProfileScreen) NelInk else Color.White,
                  fontSize = 10.sp,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                )
              }
            }
            if (activeSession != null) {
              Surface(
                onClick = {
                  if (activeSession.role == "ADMIN") {
                    showAdminInboxSheet = true
                  } else {
                    showEnquiryChatTarget = activeSession.surveyorId to activeSession.name
                  }
                },
                color = Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp)
              ) {
                Text(
                  "💬 ${vm.unreadChatCount}",
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                  maxLines = 1
                )
              }
            }
            if (activeSession?.role == "SURVEYOR") {
              val unread = vm.dashboardData?.unreadNotifications ?: 0
              Surface(
                onClick = {
                  showNotifSheet = true
                  vm.markNotificationsRead()
                },
                color = Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp)
              ) {
                Text("🔔 $unread", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp), maxLines = 1)
              }
            }
            if (activeSession != null) {
              Surface(
                onClick = { showLogoutConfirmDialog = true },
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
              ) {
                Text(s.logout, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp), maxLines = 1)
              }
            }
          }
        }
      }
    },
    bottomBar = {
      if (activeSession != null) {
        NavigationBar(containerColor = Color.White, modifier = Modifier.navigationBarsPadding()) {
          if (activeSession.role == "ADMIN") {
            NavigationBarItem(
              selected = vm.adminPage == 0,
              onClick = { vm.setAdminTab(0) },
              icon = { Text("📊", fontSize = 18.sp) },
              label = { Text(s.tabAdminOverview, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2) }
            )
            NavigationBarItem(
              selected = vm.adminPage == 1,
              onClick = { vm.setAdminTab(1) },
              icon = { Text("🎁", fontSize = 18.sp) },
              label = { Text(s.tabAdminOrders, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2) }
            )
          } else {
            NavigationBarItem(
              selected = !showProfileScreen && vm.surveyorPage == 0,
              onClick = { showProfileScreen = false; vm.setSurveyorTab(0) },
              icon = { Text("⚡", fontSize = 18.sp) },
              label = { Text(s.tabSurvey, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2) }
            )
            NavigationBarItem(
              selected = !showProfileScreen && vm.surveyorPage == 1,
              onClick = { showProfileScreen = false; vm.setSurveyorTab(1) },
              icon = { Text("💰", fontSize = 18.sp) },
              label = { Text(s.tabDashboard, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2) }
            )
          }
        }
      }
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (vm.isUnpublishedPaused && activeSession?.role != "ADMIN") {
        UnpublishedMaintenanceView(
          s = s,
          reason = vm.unpublishReason,
          onRetry = { vm.checkAppStatus(showToastIfLive = true) },
          onAdminLogin = { vm.switchToAdminLoginFromPaused() }
        )
      } else if (activeSession == null) {
        LoginView(
          vm = vm,
          s = s,
          voiceHelper = voiceHelper
        )
      } else if (activeSession.role == "ADMIN") {
        if (vm.adminPage == 0) {
          AdminOverviewPage(
            vm = vm,
            s = s,
            onOpenSalaryEdit = { editSalaryTarget = it },
            onOpenNotify = { showAdminNotifySheet = true },
            onOpenAppControl = { showAdminAppControlSheet = true },
            onOpenNotificationAccess = {
              runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            },
            onOpenDevices = { showAdminDevicesSheet = true },
            onOpenEnquiries = { showAdminInboxSheet = true },
            onOpenSurveyorChat = { srv -> showEnquiryChatTarget = srv.surveyorId to srv.name }
          )
        } else {
          AdminGiftOrdersPage(
            vm = vm,
            s = s,
            onManageOrder = { editOrderTarget = it },
            onOpenLink = { url -> openUrl(context, url) },
            onCopyAddress = { text -> copyToClipboard(context, text); vm.showToast(s.addressCopiedMsg) }
          )
        }
      } else if (showProfileScreen && activeSession.role == "SURVEYOR") {
        UserProfileScreen(
          vm = vm,
          s = s,
          onBack = { showProfileScreen = false }
        )
      } else {
        if (vm.surveyorPage == 0) {
          SurveyorQuickSurveyPage(
            vm = vm,
            s = s,
            onGetLocation = requestLocationAndSensors,
            onScanQr = launchQrScanner,
            onOpenLocDetails = {
              vm.updateStepSnapshot(stepTracker.snapshot())
              showLocDetailsSheet = true
            },
            onOpenEnquiry = {
              showEnquiryChatTarget = (activeSession.surveyorId) to (activeSession.name)
            },
            onBannerClick = { vm.setSurveyorTab(1) }
          )
        } else {
          SurveyorDashboardPage(
            vm = vm,
            s = s,
            onOpenSpinWheel = { vm.openManualSpinWheel() },
            onScanQr = launchQrScanner,
            onOpenHistory = { showHistorySheet = true },
            onOpenNotifs = {
              showNotifSheet = true
              vm.markNotificationsRead()
            },
            onOpenEnquiry = {
              showEnquiryChatTarget = (activeSession.surveyorId) to (activeSession.name)
            },
            onOpenProfile = { showProfileScreen = true },
            onOpenGiftReq = { showGiftRequestSheet = true },
            onOpenMyOrders = { showMyOrdersSheet = true },
            onOpenShoppingApp = { url -> openUrl(context, url) }
          )
        }
      }
    }
  }

  /* ==================== SURVEYOR BOTTOM SHEETS ==================== */

  if (showLocDetailsSheet) {
    ModalBottomSheet(onDismissRequest = { showLocDetailsSheet = false }) {
      val fix = vm.currentFix
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("📍 ${s.locSensorsTitle}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("${s.engineModeLabel}: ${if (fix?.hybridUsed == true) s.hybridOnHint else s.hybridOffHint}", fontWeight = FontWeight.SemiBold, color = NelGreen)
        Text("${s.qualityLabel}: ${fix?.locationQuality ?: "-"} | ${s.samplesLabel}: ${fix?.sampleCount ?: 0}")
        Text("${s.satellitesLabel}: ${fix?.satellitesUsed?.toString() ?: "-"} | ${s.dualFreqLabel}: ${when (fix?.dualFrequencyDetected) { true -> s.yesWord; false -> s.noWord; else -> "-" }}")
        Text("${s.movementLabel}: ${if (vm.stepSnapshot.isMoving) s.movingWord else s.stationaryWord} (${vm.stepSnapshot.sensorSource})")
        Text("${s.latitudeLabel}: ${fix?.lat ?: "-"}")
        Text("${s.longitudeLabel}: ${fix?.lng ?: "-"}")
        Text("${s.gpsAccuracyLabel}: ${if (fix != null) "±${"%.1f".format(fix.accuracyMeters)} ${s.metersUnit}" else "-"}")
        Text("${s.mockLocationLabel}: ${if (fix?.isMock == true) s.yesWord else s.noWord}")
        Text("${s.stepsLabel}: ${vm.stepSnapshot.totalSteps}")
        Text("${s.addressLabel}: ${vm.detectedAddress.ifBlank { "-" }}")
        Spacer(Modifier.height(14.dp))
      }
    }
  }

  if (showHistorySheet) {
    var pendingDeleteHistory by remember { mutableStateOf<SurveyHistoryItem?>(null) }
    ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("📜 ${s.surveyHistoryTitle}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val pending = vm.offlineQueue.map {
          com.example.neltechpolesurvey.data.SurveyHistoryItem(
            surveyId = it.surveyId,
            poleId = it.localPoleId,
            poleType = it.poleType,
            address = it.formattedAddress,
            lat = it.lat,
            lng = it.lng,
            createdAt = it.createdAt,
            pendingSync = true
          )
        }
        val all = pending + (vm.dashboardData?.history ?: emptyList())
        if (all.isEmpty()) {
          Text(s.noPolesYet, color = NelMuted)
        } else {
          all.forEach { item ->
            Card(
              colors = CardDefaults.cardColors(containerColor = if (item.pendingSync) NelGoldBg else NelBg),
              shape = RoundedCornerShape(14.dp)
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("${item.poleId} · ${s.poleNameByKey(item.poleType)}", fontWeight = FontWeight.Bold)
                  Text(
                    text = if (item.pendingSync) s.pendingSyncTag else "+₹${"%.2f".format(item.giftInr)}",
                    color = if (item.pendingSync) NelGoldInk else NelGreen,
                    fontWeight = FontWeight.Bold
                  )
                }
                Text(item.address.ifBlank { "${item.lat}, ${item.lng}" }, fontSize = 12.sp, color = NelMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (item.lat != 0.0 || item.lng != 0.0) {
                    OutlinedButton(
                      onClick = {
                        showHistorySheet = false
                        vm.focusHistoryPoleOnMap(item)
                      },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      shape = RoundedCornerShape(999.dp),
                      modifier = Modifier.heightIn(min = 34.dp)
                    ) {
                      Text("🗺 ${s.viewOnMapBtn}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelGreen)
                    }
                  }
                  OutlinedButton(
                    onClick = { pendingDeleteHistory = item },
                    enabled = !vm.isDeletingSurvey,
                    border = BorderStroke(1.dp, NelRed.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.heightIn(min = 34.dp)
                  ) {
                    Text("🗑 ${s.deletePoleBtn}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelRed)
                  }
                }
              }
            }
          }
        }
        Spacer(Modifier.height(14.dp))
      }
    }
    pendingDeleteHistory?.let { target ->
      AlertDialog(
        onDismissRequest = { pendingDeleteHistory = null },
        title = { Text(s.deleteConfirmTitle, fontWeight = FontWeight.Bold, color = NelInk) },
        text = { Text("${target.poleId}\n${s.deleteConfirmBody}", color = NelMuted) },
        confirmButton = {
          Button(
            onClick = {
              val del = target
              pendingDeleteHistory = null
              vm.deleteFalseSurvey(del.surveyId, del.poleId, del.pendingSync)
            },
            enabled = !vm.isDeletingSurvey,
            colors = ButtonDefaults.buttonColors(containerColor = NelRed)
          ) {
            Text(s.deletePoleBtn, fontWeight = FontWeight.Bold, color = Color.White)
          }
        },
        dismissButton = {
          OutlinedButton(onClick = { pendingDeleteHistory = null }) {
            Text(s.cancelBtn, fontWeight = FontWeight.SemiBold)
          }
        }
      )
    }
  }

  if (showNotifSheet) {
    ModalBottomSheet(onDismissRequest = { showNotifSheet = false }) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("🔔 ${s.notificationsTitle}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val notifs = vm.dashboardData?.notifications ?: emptyList()
        if (notifs.isEmpty()) {
          Text(s.noNotificationsYet, color = NelMuted)
        } else {
          notifs.forEach { n ->
            Card(colors = CardDefaults.cardColors(containerColor = NelBg), shape = RoundedCornerShape(14.dp)) {
              Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Text(n.title, fontWeight = FontWeight.Bold)
                Text(n.message, fontSize = 13.sp)
              }
            }
          }
        }
        Spacer(Modifier.height(14.dp))
      }
    }
  }

  if (showGiftRequestSheet) {
    GiftRequestBottomSheet(
      s = s,
      availBalance = vm.dashboardData?.wallet?.availableBalance ?: 0.0,
      savedAddress = vm.deliveryBook,
      initialUrl = vm.pendingSharedLink ?: "",
      defaultReceiver = vm.session?.name ?: "",
      defaultPhone = vm.session?.phone ?: "",
      onExtractProduct = { raw -> vm.repo.extractProductFromUrl(raw) },
      onDismiss = {
        vm.pendingSharedLink = null
        showGiftRequestSheet = false
      },
      onSubmit = { platform, url, name, price, addr ->
        vm.submitGiftOrder(platform, url, name, price, addr) {
          vm.pendingSharedLink = null
          showGiftRequestSheet = false
        }
      }
    )
  }

  if (showMyOrdersSheet) {
    MyOrdersBottomSheet(
      s = s,
      orders = vm.dashboardData?.orders ?: emptyList(),
      onDismiss = { showMyOrdersSheet = false },
      onCancel = { vm.cancelGiftOrder(it) },
      onTrack = { openUrl(context, it) }
    )
  }

  /* ==================== ADMIN BOTTOM SHEETS ==================== */

  editSalaryTarget?.let { targetSrv ->
    AdminEditSalarySheet(
      s = s,
      surveyor = targetSrv,
      onDismiss = { editSalaryTarget = null },
      onSave = { monthly, paid, note ->
        vm.adminSaveSalary(targetSrv.surveyorId, targetSrv.name, monthly, paid, note) { editSalaryTarget = null }
      }
    )
  }

  editOrderTarget?.let { o ->
    AdminEditOrderSheet(
      s = s,
      order = o,
      onDismiss = { editOrderTarget = null },
      onSave = { status, extId, paid, eta, trackUrl, otp, remarks ->
        vm.adminSaveOrder(o.giftRequestId, status, extId, paid, eta, trackUrl, otp, remarks) { editOrderTarget = null }
      }
    )
  }

  if (showAdminNotifySheet) {
    AdminSendNoticeSheet(
      s = s,
      onDismiss = { showAdminNotifySheet = false },
      onSend = { target, title, msg ->
        vm.adminSendNotice(target, title, msg) { showAdminNotifySheet = false }
      }
    )
  }

  if (showAdminAppControlSheet) {
    AdminAppControlSheet(
      s = s,
      current = vm.adminData?.appConfig ?: vm.appConfig,
      onDismiss = { showAdminAppControlSheet = false },
      onSave = { pub, msg, verCode, verName, apkUrl, notes, push ->
        vm.adminSaveAppConfig(pub, msg, verCode, verName, apkUrl, notes, push) { showAdminAppControlSheet = false }
      }
    )
  }

  if (showAdminDevicesSheet) {
    AdminDevicesSheet(
      s = s,
      devices = vm.adminData?.adminDevices ?: emptyList(),
      maxDevices = vm.adminData?.maxAdminDevices ?: 3,
      currentDeviceId = vm.session?.deviceId.orEmpty(),
      onRemoveDevice = { vm.adminRemoveDevice(it) },
      onDismiss = { showAdminDevicesSheet = false }
    )
  }

  if (showAdminInboxSheet) {
    AdminEnquiryInboxSheet(
      s = s,
      threads = vm.chatThreads,
      onRefresh = { vm.loadChatMessages("", "") },
      onSelectThread = { t ->
        showAdminInboxSheet = false
        showEnquiryChatTarget = t.surveyorId to t.surveyorName
      },
      onDismiss = { showAdminInboxSheet = false }
    )
  }

  showEnquiryChatTarget?.let { (targetId, targetName) ->
    EnquiryChatSheet(
      s = s,
      vm = vm,
      targetSurveyorId = targetId,
      targetSurveyorName = targetName,
      onDismiss = {
        showEnquiryChatTarget = null
        if (vm.session?.role == "ADMIN") vm.refreshAdminOverview()
        else vm.refreshSurveyorDashboard(silent = true)
      }
    )
  }

  if (!showSplash && vm.showDisclaimerDialog) {
    AppDisclaimerDialog(
      s = s,
      onAgree = { vm.dismissDisclaimer() }
    )
  }

  if (showLogoutConfirmDialog && activeSession != null) {
    AlertDialog(
      onDismissRequest = { showLogoutConfirmDialog = false },
      title = { Text(s.logoutConfirmTitle, fontWeight = FontWeight.Bold, color = NelInk) },
      text = { Text(s.logoutConfirmBody, color = NelMuted) },
      confirmButton = {
        Button(
          onClick = {
            showLogoutConfirmDialog = false
            showProfileScreen = false
            vm.logout()
          },
          colors = ButtonDefaults.buttonColors(containerColor = NelRed)
        ) {
          Text(s.logout, fontWeight = FontWeight.Bold, color = Color.White)
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { showLogoutConfirmDialog = false }) {
          Text(s.cancelBtn, fontWeight = FontWeight.SemiBold)
        }
      }
    )
  }

  if (vm.isRapidSurveyMode && activeSession?.role == "SURVEYOR") {
    RapidSurveyOverlay(
      vm = vm,
      s = s,
      context = context,
      voiceHelper = voiceHelper,
      hybridEnabled = vm.hybridEngineEnabled,
      rapidCaptureTriggerTick = rapidCaptureTriggerTick,
      onRapidVolumeTriggerActiveChanged = onRapidVolumeTriggerActiveChanged,
      isMovingProvider = { stepTracker.snapshot().isMoving },
      onUpdateSteps = { vm.updateStepSnapshot(stepTracker.snapshot()) },
      onDismiss = { vm.exitRapidSurveyMode() }
    )
  }

  vm.generatedQrState?.let { qrUi ->
    GeneratedQrDialog(
      s = s,
      state = qrUi,
      onDismiss = { vm.dismissGeneratedQr() }
    )
  }

  vm.scannedQrState?.let { scanUi ->
    QrDistanceResultDialog(
      s = s,
      state = scanUi,
      voiceHelper = voiceHelper,
      isTamil = vm.lang == "ta",
      onPickGalleryQr = { qrGalleryPicker.launch("image/*") },
      onViewOnMap = {
        vm.focusHistoryPoleOnMap(
          SurveyHistoryItem(
            surveyId = "QR-${scanUi.poleId}",
            poleId = scanUi.poleId,
            poleType = "concrete",
            address = "${s.qrCode5Label}: ${scanUi.fiveDigitCode}",
            lat = scanUi.qrLat,
            lng = scanUi.qrLng
          )
        )
        vm.dismissScannedQr()
      },
      onDismiss = { vm.dismissScannedQr() }
    )
  }

  if (vm.showSpinWheelDialog && activeSession?.role == "SURVEYOR") {
    SpinWheelDialog(
      s = s,
      isSubmitting = vm.isSpinningReward,
      onSpinComplete = { amt -> vm.submitSpinReward(amt) },
      onDismiss = { vm.dismissSpinWheel() }
    )
  }

  if (showSplash) {
    EpoSplashOverlay(s = s)
  }
}

/* ==================== UNPUBLISHED / PAUSED VIEW ==================== */

@Composable
private fun UnpublishedMaintenanceView(
  s: UiStrings,
  reason: String,
  onRetry: () -> Unit,
  onAdminLogin: () -> Unit
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(20.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, NelLine)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text("⏸️", fontSize = 36.sp)
        Text(s.pausedTitle, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelInk, textAlign = TextAlign.Center)
        Text(reason.ifBlank { s.pausedDefaultMsg }, color = NelMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
          ) {
            Text("↻ ${s.checkAgainBtn}", fontSize = 12.sp, textAlign = TextAlign.Center)
          }
          OutlinedButton(
            onClick = onAdminLogin,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
          ) {
            Text("🛡 ${s.adminLoginBtn}", fontSize = 12.sp, textAlign = TextAlign.Center)
          }
        }
      }
    }
  }
}

/* ==================== LOGIN VIEW ==================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoginView(
  vm: MainScreenViewModel,
  s: UiStrings,
  voiceHelper: VoiceGuideHelper
) {
  val haptic = LocalHapticFeedback.current
  var phone by remember(vm.loginPhoneDraft) { mutableStateOf(vm.loginPhoneDraft) }
  var name by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var showPin by remember { mutableStateOf(false) }
  var pendingGoogleAdminEmail by remember { mutableStateOf<String?>(null) }
  var googleAdminPw by remember { mutableStateOf("") }
  var showGoogleAdminPw by remember { mutableStateOf(false) }
  var showHelpSheet by remember { mutableStateOf(false) }

  val googleAccountPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      val chosen = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim().orEmpty()
      if (chosen.isNotBlank()) {
        vm.handleGoogleAccountChosen(chosen) { adminEmail ->
          googleAdminPw = ""
          pendingGoogleAdminEmail = adminEmail
        }
      }
    }
  }

  LaunchedEffect(vm.voicePromptTick, vm.loginIsAdminMatch, vm.loginFlowStep) {
    if (vm.voiceGuidanceEnabled && vm.voicePromptTick > 0) {
      val spoken = when {
        vm.loginFlowStep == 1 && vm.loginIsAdminMatch -> s.voiceAdminPinPrompt
        vm.loginFlowStep == 1 -> s.voicePinPrompt
        vm.loginFlowStep == 2 -> s.voiceNewRegPrompt
        else -> s.voiceMobilePrompt
      }
      voiceHelper.speak(spoken, vm.lang)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(NelBg)
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Centered Hero Illustration (Pole + Phone Pin + Gift Check)
    LoginHeroIllustration(modifier = Modifier.size(width = 210.dp, height = 124.dp))

    // Welcome Heading & Subtitle
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = s.welcomeHeading,
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        color = NelGreen,
        textAlign = TextAlign.Center
      )
      Text(
        text = "${s.welcomeLine1}\n${s.welcomeLine2}",
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = NelMuted,
        textAlign = TextAlign.Center
      )
      Surface(
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          val textToSpeak = when {
            vm.loginFlowStep == 1 && vm.loginIsAdminMatch -> s.voiceAdminPinPrompt
            vm.loginFlowStep == 1 -> s.voicePinPrompt
            vm.loginFlowStep == 2 -> s.voiceNewRegPrompt
            else -> s.voiceMobilePrompt
          }
          voiceHelper.speak(textToSpeak, vm.lang)
        },
        color = NelMint,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, NelLine)
      ) {
        Text(
          text = "🔊 ${s.voiceGuideBtn}",
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          color = NelGreen,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
      }
    }

    if (vm.loginFlowStep == 0) {
      // Unified State 1: Mobile / Email Input -> Continue -> OR -> Google Login
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = s.yourMobileLabel,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = NelGreen
        )
        Surface(
          color = Color.White,
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(1.5.dp, if (phone.contains("@") || phone.filter { it.isDigit() }.length == 10) NelGreen else NelLine),
          modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Text(if (phone.contains("@")) "✉️" else "📞", fontSize = 18.sp)
            if (!phone.contains("@")) {
              Text("+91", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NelInk)
              VerticalDivider(modifier = Modifier.height(22.dp), color = NelLine)
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
              if (phone.isEmpty()) {
                Text("9876543210 / email", fontSize = 16.sp, color = NelMuted.copy(alpha = 0.6f))
              }
              BasicTextField(
                value = phone,
                onValueChange = { raw -> phone = raw.take(64) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = NelInk),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }

        Spacer(Modifier.height(4.dp))

        Button(
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.beginSurveyorPhoneStep(phone)
          },
          enabled = !vm.isLoggingIn && (phone.contains("@") || phone.filter { it.isDigit() }.length == 10),
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen, contentColor = Color.White),
          shape = RoundedCornerShape(18.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
        ) {
          if (vm.isLoggingIn) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
          else Text("${s.continueBtn} →", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          HorizontalDivider(modifier = Modifier.weight(1f), color = NelLine)
          Text(s.orWord, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NelMuted)
          HorizontalDivider(modifier = Modifier.weight(1f), color = NelLine)
        }

        OutlinedButton(
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            @Suppress("DEPRECATION")
            val intent = AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
            googleAccountPicker.launch(intent)
          },
          enabled = !vm.isLoggingIn,
          colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = NelInk),
          border = BorderStroke(1.dp, NelLine),
          shape = RoundedCornerShape(18.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
        ) {
          GoogleGIcon(modifier = Modifier.size(22.dp))
          Spacer(Modifier.width(10.dp))
          Text(s.googleSignInBtn, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
      }
    } else {
      // Unified State 2: Existing User PIN / Admin Password OR New User Registration (Name + Set PIN)
      val isNewUser = vm.loginFlowStep == 2
      val isAdminAccount = vm.loginIsAdminMatch
      Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, NelLine),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(if (isNewUser) "📝" else "🔒", fontSize = 28.sp)
          Text(
            text = if (isNewUser) s.newUserHeading else s.pinStepHeading,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            color = NelInk,
            textAlign = TextAlign.Center
          )
          val draftLabel = if (vm.loginPhoneDraft.contains("@")) vm.loginPhoneDraft else "+91 ${vm.loginPhoneDraft}"
          Text(
            text = draftLabel + (if (!isNewUser && vm.loginExistingNameHint.isNotBlank()) " · ${vm.loginExistingNameHint}" else ""),
            fontSize = 14.sp,
            color = NelMuted,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
          )

          if (isNewUser) {
            OutlinedTextField(
              value = name,
              onValueChange = { name = it },
              label = { Text(s.nameLabel) },
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth()
            )
          }

          OutlinedTextField(
            value = pin,
            onValueChange = { raw ->
              pin = if (isAdminAccount) raw else raw.filter { it.isDigit() }.take(6)
            },
            label = { Text(if (isAdminAccount) s.passwordOrPinLabel else s.pinPlaceholder) },
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(onClick = { showPin = !showPin }) {
                Text(if (showPin) "🙈" else "👁", fontSize = 18.sp)
              }
            },
            keyboardOptions = KeyboardOptions(
              keyboardType = if (isAdminAccount) KeyboardType.Password else KeyboardType.NumberPassword
            ),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
          )

          Button(
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              vm.loginSurveyor(name, vm.loginPhoneDraft, pin, "")
            },
            enabled = !vm.isLoggingIn && pin.length >= 4 && (!isNewUser || name.isNotBlank()),
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen, contentColor = Color.White),
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
          ) {
            if (vm.isLoggingIn) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
            else Text(if (isNewUser) s.registerAndEnterBtn else s.enterBtn, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
          }

          TextButton(
            onClick = {
              pin = ""
              name = ""
              showPin = false
              vm.resetLoginStep()
            }
          ) {
            Text(s.changeMobileBtn, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelGreen)
          }
        }
      }
    }

    pendingGoogleAdminEmail?.let { gEmail ->
      AlertDialog(
        onDismissRequest = { pendingGoogleAdminEmail = null },
        title = { Text("🔒 ${s.pinStepHeading}", fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(gEmail, fontSize = 13.sp, color = NelMuted, fontWeight = FontWeight.SemiBold)
            Text(s.googleAdminPasswordHint, fontSize = 12.sp, color = NelInk)
            OutlinedTextField(
              value = googleAdminPw,
              onValueChange = { googleAdminPw = it },
              label = { Text(s.passwordOrPinLabel) },
              visualTransformation = if (showGoogleAdminPw) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showGoogleAdminPw = !showGoogleAdminPw }) {
                  Text(if (showGoogleAdminPw) "🙈" else "👁", fontSize = 18.sp)
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
          }
        },
        confirmButton = {
          Button(
            onClick = {
              val chosen = gEmail
              val pw = googleAdminPw
              pendingGoogleAdminEmail = null
              vm.loginSurveyor(chosen.substringBefore("@"), "", pw, chosen)
            },
            enabled = googleAdminPw.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen)
          ) { Text(s.enterBtn) }
        },
        dismissButton = {
          TextButton(onClick = { pendingGoogleAdminEmail = null }) { Text(s.cancelBtn) }
        }
      )
    }

    // Footer Help Link
    TextButton(
      onClick = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        voiceHelper.speak(s.helpBody, vm.lang)
        showHelpSheet = true
      }
    ) {
      Text("🎧 ${s.needHelpLink}", fontSize = 14.sp, color = NelMuted, fontWeight = FontWeight.SemiBold)
    }
  }

  if (showHelpSheet) {
    ModalBottomSheet(onDismissRequest = { showHelpSheet = false }) {
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🎧 ${s.helpTitle}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
        Text(s.helpBody, fontSize = 15.sp, lineHeight = 22.sp, color = NelInk)
        Spacer(Modifier.height(14.dp))
      }
    }
  }
}

@Composable
private fun RoleSelectCard(
  icon: String,
  title: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    color = if (selected) NelMint else Color.White,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NelGreen else NelLine),
    modifier = modifier.heightIn(min = 92.dp)
  ) {
    Box(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(20.dp)
          .clip(CircleShape)
          .background(if (selected) NelGreen else NelLine.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
      ) {
        if (selected) Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
      }
      Column(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(icon, fontSize = 24.sp)
        Text(
          text = title,
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold,
          color = if (selected) NelGreen else NelInk,
          textAlign = TextAlign.Center,
          maxLines = 2
        )
      }
    }
  }
}

@Composable
private fun LoginHeroIllustration(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    // Pastel circle backdrop
    drawCircle(color = NelMint, radius = h * 0.46f, center = Offset(w * 0.5f, h * 0.52f))

    // Left: Electric Pole + Wires
    val poleX = w * 0.22f
    drawLine(Color(0xFF6B8074), Offset(poleX, h * 0.16f), Offset(poleX, h * 0.86f), strokeWidth = 6f, cap = StrokeCap.Round)
    drawLine(Color(0xFF43584D), Offset(poleX - w * 0.08f, h * 0.26f), Offset(poleX + w * 0.08f, h * 0.26f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(Color(0xFF43584D), Offset(poleX - w * 0.06f, h * 0.36f), Offset(poleX + w * 0.06f, h * 0.36f), strokeWidth = 4f, cap = StrokeCap.Round)
    val wirePath = Path().apply {
      moveTo(w * 0.04f, h * 0.24f)
      quadraticTo(w * 0.13f, h * 0.30f, poleX - w * 0.07f, h * 0.26f)
      moveTo(poleX + w * 0.07f, h * 0.26f)
      quadraticTo(w * 0.34f, h * 0.32f, w * 0.41f, h * 0.29f)
    }
    drawPath(wirePath, Color(0xFF7B8E83), style = Stroke(width = 2.5f))

    // Center: Dark green smartphone with white screen & map pin
    val phoneW = w * 0.23f
    val phoneH = h * 0.72f
    val phoneLeft = w * 0.5f - phoneW / 2f
    val phoneTop = h * 0.15f
    drawRoundRect(NelGreen, Offset(phoneLeft, phoneTop), Size(phoneW, phoneH), CornerRadius(18f))
    drawRoundRect(Color.White, Offset(phoneLeft + 5f, phoneTop + 10f), Size(phoneW - 10f, phoneH - 20f), CornerRadius(12f))
    drawCircle(NelMint, radius = phoneW * 0.26f, center = Offset(w * 0.5f, phoneTop + phoneH * 0.45f))
    drawCircle(NelGreen, radius = phoneW * 0.14f, center = Offset(w * 0.5f, phoneTop + phoneH * 0.42f))
    drawCircle(Color.White, radius = phoneW * 0.05f, center = Offset(w * 0.5f, phoneTop + phoneH * 0.42f))

    // Right: Gold gift box + green checkmark circle
    val boxLeft = w * 0.69f
    val boxTop = h * 0.52f
    val boxW = w * 0.19f
    val boxH = h * 0.28f
    drawRoundRect(NelGoldAccent, Offset(boxLeft, boxTop), Size(boxW, boxH), CornerRadius(8f))
    drawRoundRect(Color(0xFFD9A640), Offset(boxLeft - 3f, boxTop - 7f), Size(boxW + 6f, 10f), CornerRadius(5f))
    drawLine(NelGreen, Offset(boxLeft + boxW / 2f, boxTop - 7f), Offset(boxLeft + boxW / 2f, boxTop + boxH), strokeWidth = 4f)
    drawCircle(NelGreen, radius = 11f, center = Offset(boxLeft + boxW - 2f, boxTop - 10f))
  }
}

@Composable
private fun GoogleGIcon(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val stroke = Stroke(width = size.minDimension * 0.19f, cap = StrokeCap.Butt)
    val pad = size.minDimension * 0.12f
    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
    val tl = Offset(pad, pad)
    drawArc(Color(0xFFEA4335), startAngle = -145f, sweepAngle = 105f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
    drawArc(Color(0xFFFBBC05), startAngle = 140f, sweepAngle = 75f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
    drawArc(Color(0xFF34A853), startAngle = 45f, sweepAngle = 95f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
    drawArc(Color(0xFF4285F4), startAngle = -10f, sweepAngle = 60f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
    drawLine(Color(0xFF4285F4), Offset(size.width * 0.52f, size.height * 0.5f), Offset(size.width - pad, size.height * 0.5f), strokeWidth = size.minDimension * 0.18f)
  }
}

/* ==================== SURVEYOR PAGE 1: QUICK SURVEY ==================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveyorQuickSurveyPage(
  vm: MainScreenViewModel,
  s: UiStrings,
  onGetLocation: () -> Unit,
  onScanQr: () -> Unit,
  onOpenLocDetails: () -> Unit,
  onOpenEnquiry: () -> Unit,
  onBannerClick: () -> Unit
) {
  val dash = vm.dashboardData
  val pendingCount = vm.offlineQueue.size
  var isMapFullView by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (vm.isBlockedByAdmin) {
      BlockedAccountBanner(s = s, onOpenEnquiry = onOpenEnquiry)
    }
    if (vm.appConfig.updateApkUrl.isNotBlank() && vm.appConfig.latestVersionCode > BuildConfig.VERSION_CODE) {
      Card(
        colors = CardDefaults.cardColors(containerColor = NelGoldBg),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFE0C870))
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("🚀 ${s.updateReadyPrefix} (${vm.appConfig.latestVersionName})", fontWeight = FontWeight.ExtraBold, color = NelGoldInk, fontSize = 13.sp)
            if (vm.appConfig.updateNotes.isNotBlank()) {
              Text(vm.appConfig.updateNotes, fontSize = 11.sp, color = NelGoldInk)
            }
          }
          val prog = vm.updateDownloadProgress
          Button(
            onClick = { vm.triggerDirectApkUpdate() },
            enabled = prog == null,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen)
          ) {
            Text(if (prog != null) "${prog}%" else s.installNow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth()
    ) {
      StatusPill("${s.todayLabel}: ${dash?.todayPoles ?: 0} | ₹${"%.2f".format(dash?.todayGift ?: 0.0)}", NelMint, NelGreen)
      StatusPill("${s.serialLabel}: ${vm.nextPoleSerial}", NelMint, NelGreen)
      Surface(
        onClick = { vm.enterRapidSurveyMode() },
        color = NelGreen,
        shape = RoundedCornerShape(999.dp)
      ) {
        Text(
          text = "⚡ ${s.rapidSurveyBtn}",
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
      }
      Surface(
        onClick = onScanQr,
        color = NelGoldBg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Color(0xFFE0C870))
      ) {
        Text(
          text = "📷 ${s.qrScanBtn}",
          color = NelGoldInk,
          fontSize = 11.sp,
          fontWeight = FontWeight.ExtraBold,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
      }
      if (pendingCount > 0) {
        Surface(
          onClick = { vm.syncOfflineQueue(false) },
          color = NelGoldBg,
          shape = RoundedCornerShape(999.dp)
        ) {
          Text(
            text = if (vm.isSyncing) s.syncing else "⏳ $pendingCount ${s.syncSuffix}",
            color = NelGoldInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
          )
        }
      }
    }

    // OpenStreetMap Card
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, NelLine)
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val pendingMarkers = vm.offlineQueue.map {
          MapPoleMarker(it.localPoleId, it.poleType, it.lat, it.lng, isOwn = true, isPendingOffline = true)
        }
        val combinedMarkers = vm.mapMarkers + pendingMarkers
        var mapRecenterTick by remember { mutableStateOf(0) }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(215.dp)
            .clip(RoundedCornerShape(14.dp))
        ) {
          val focusPole = vm.focusedMapPole
          OsmPoleMapView(
            markers = combinedMarkers,
            myLat = vm.currentFix?.lat,
            myLng = vm.currentFix?.lng,
            focusLat = focusPole?.lat,
            focusLng = focusPole?.lng,
            focusLabel = focusPole?.poleId,
            recenterTick = mapRecenterTick,
            myLocationLabel = s.legendMe,
            modifier = Modifier.fillMaxSize()
          )
          Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            if (vm.currentFix != null) {
              Surface(
                onClick = {
                  vm.clearFocusedMapPole()
                  mapRecenterTick++
                },
                color = Color.White.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, NelLine)
              ) {
                Text(
                  text = "🎯",
                  fontSize = 12.sp,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
              }
            }
            Surface(
              onClick = { isMapFullView = true },
              color = Color.White.copy(alpha = 0.94f),
              shape = RoundedCornerShape(999.dp),
              shadowElevation = 4.dp,
              border = BorderStroke(1.dp, NelLine)
            ) {
              Text(
                text = "⛶ ${s.fullViewBtn}",
                color = NelGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
              )
            }
          }
        }
        vm.focusedMapPole?.let { fp ->
          Surface(
            onClick = { vm.clearFocusedMapPole() },
            color = NelGoldBg,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color(0xFFE0C870)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = "📍 ${s.viewingPolePrefix} ${fp.poleId} · ${s.backToMyGpsBtn}",
              color = NelGoldInk,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
          }
        }
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalArrangement = Arrangement.Center
        ) {
          Text("🟢 ${s.legendPole}   🟡 ${s.legendPending}   🔵 ${s.legendMe}", fontSize = 11.sp, color = NelMuted)
          TextButton(
            onClick = onOpenLocDetails,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text("📊 ${s.accuracyAndStepsBtn}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
        if (isMapFullView) {
          val focusPole = vm.focusedMapPole
          FullScreenMapDialog(
            markers = combinedMarkers,
            myLat = vm.currentFix?.lat,
            myLng = vm.currentFix?.lng,
            focusLat = focusPole?.lat,
            focusLng = focusPole?.lng,
            focusLabel = focusPole?.poleId,
            s = s,
            isLocating = vm.isLocating,
            hasFix = vm.currentFix != null,
            onGetLocation = onGetLocation,
            onMinimize = { isMapFullView = false }
          )
        }
      }
    }

    // Main 3-Click Card + Auto GPS Interval Dropdown
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, NelLine)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var intervalMenuOpen by remember { mutableStateOf(false) }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Button(
            onClick = onGetLocation,
            enabled = !vm.isLocating,
            colors = ButtonDefaults.buttonColors(containerColor = NelGoldBg, contentColor = NelInk),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp)
          ) {
            if (vm.isLocating) {
              CircularProgressIndicator(color = NelInk, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(6.dp))
              Text(s.gettingFastGps, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
            } else {
              Text(
                text = "📍 ${if (vm.currentFix == null) s.getLocationBtn else s.refreshLocationBtn}",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
              )
            }
          }
          Box {
            OutlinedButton(
              onClick = { intervalMenuOpen = true },
              shape = RoundedCornerShape(16.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
              modifier = Modifier.heightIn(min = 52.dp)
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.autoGpsIntervalLabel, fontSize = 9.sp, color = NelMuted, maxLines = 1)
                Text("⏱ ${vm.locationIntervalSec}s ▾", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
              }
            }
            DropdownMenu(
              expanded = intervalMenuOpen,
              onDismissRequest = { intervalMenuOpen = false }
            ) {
              listOf(5, 10, 15, 30, 60, 120).forEach { sec ->
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "$sec sec",
                      fontWeight = if (sec == vm.locationIntervalSec) FontWeight.ExtraBold else FontWeight.Normal,
                      color = if (sec == vm.locationIntervalSec) NelGreen else NelInk
                    )
                  },
                  onClick = {
                    vm.setGpsIntervalSec(sec)
                    intervalMenuOpen = false
                  }
                )
              }
            }
          }
        }
        if (vm.lastAutoSaveLabel.isNotBlank()) {
          Text(
            text = "🕒 ${s.autoGpsSavedPrefix}: ${vm.lastAutoSaveLabel}",
            fontSize = 11.sp,
            color = NelGreen,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        // Manual Hybrid Location Engine ON / OFF Control
        Surface(
          color = if (vm.hybridEngineEnabled) Color(0xFFF1F9F4) else NelBg,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, if (vm.hybridEngineEnabled) NelGreen.copy(alpha = 0.4f) else NelLine)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = "🛰 ${s.hybridToggleLabel}",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (vm.hybridEngineEnabled) NelGreen else NelInk
              )
              Text(
                text = if (vm.hybridEngineEnabled) s.hybridOnHint else s.hybridOffHint,
                fontSize = 11.sp,
                color = NelMuted
              )
            }
            Switch(
              checked = vm.hybridEngineEnabled,
              onCheckedChange = { checked ->
                vm.toggleHybridEngine(checked)
                onGetLocation()
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = NelGreen
              )
            )
          }
        }

        // Offline-First & Auto Sync ON / OFF Control
        Surface(
          color = if (vm.autoSyncEnabled) Color(0xFFF1F9F4) else NelGoldBg.copy(alpha = 0.65f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, if (vm.autoSyncEnabled) NelGreen.copy(alpha = 0.4f) else NelGoldAccent)
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = if (vm.autoSyncEnabled) "🔄 ${s.autoSyncLabel}" else "📴 ${s.autoSyncLabel}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (vm.autoSyncEnabled) NelGreen else NelGoldInk
                  )
                  Surface(
                    color = if (vm.isOnlineNow) NelMint else Color(0xFFFFF0EE),
                    shape = RoundedCornerShape(999.dp)
                  ) {
                    Text(
                      text = if (vm.isOnlineNow) "● ${s.onlineNetworkBadge}" else "● ${s.offlineNetworkBadge}",
                      color = if (vm.isOnlineNow) NelGreen else NelRed,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                  }
                }
                Text(
                  text = if (vm.autoSyncEnabled) s.autoSyncOnHint else s.autoSyncOffHint,
                  fontSize = 11.sp,
                  color = NelMuted
                )
              }
              Switch(
                checked = vm.autoSyncEnabled,
                onCheckedChange = { checked -> vm.toggleAutoSync(checked) },
                colors = SwitchDefaults.colors(
                  checkedThumbColor = Color.White,
                  checkedTrackColor = NelGreen
                )
              )
            }
            if (pendingCount > 0) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "⏳ $pendingCount ${s.syncSuffix}",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = NelGoldInk
                )
                Button(
                  onClick = { vm.syncOfflineQueue(silent = false) },
                  enabled = !vm.isSyncing,
                  colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                  shape = RoundedCornerShape(999.dp),
                  modifier = Modifier.heightIn(min = 32.dp)
                ) {
                  Text(
                    text = if (vm.isSyncing) s.syncing else "☁ ${s.syncNowBtn}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                  )
                }
              }
            }
          }
        }

        Surface(
          color = Color(0xFFF5FAF6),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, NelLine)
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(s.detectedAddressLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelGreen)
              vm.currentFix?.let {
                Text("±${"%.1f".format(it.accuracyMeters)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelMuted)
              }
            }
            Text(
              text = vm.detectedAddress.ifBlank { s.tapGetLocationHint },
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = NelInk
            )
          }
        }

        val dup = vm.duplicateMatch
        val fixNow = vm.currentFix
        val poorHybridBlocked = vm.hybridEngineEnabled && fixNow != null && fixNow.accuracyMeters > 20f
        if (dup != null) {
          Surface(color = Color(0xFFFFF0EE), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFF2BFBA))) {
            Text(
              text = "🚫 ${s.alreadySurveyedPrefix} (${dup.poleId} · ${dup.distanceMeters}${s.awayBlockedSuffix}",
              color = NelRed,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
          }
        } else if (fixNow != null) {
          val acc = fixNow.accuracyMeters
          val ui = when {
            acc <= 5.0f -> AccuracyBannerUi(NelMint, NelGreen, s.accAccurateTitle, s.accAccurateSub, "✅")
            acc <= 10.0f -> AccuracyBannerUi(NelGoldBg, NelGoldInk, s.accVerifyTitle, s.accVerifySub, "⚠️")
            else -> AccuracyBannerUi(Color(0xFFFFF0EE), NelRed, s.accWaitTitle, s.accWaitSub, "📡")
          }
          Surface(color = ui.bg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, ui.fg.copy(alpha = 0.25f))) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "${ui.icon} ${"%.1f".format(acc)} ${s.metersUnit} · ${ui.title}",
                color = ui.fg,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
              )
              Text(
                text = ui.sub,
                color = ui.fg.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
              )
            }
          }
        }

        Text(
          text = s.selectPoleTypeTitle,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 14.sp
        )

        val rows = PoleType.entries.chunked(2)
        rows.forEach { pair ->
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { pt ->
              val selected = vm.selectedPoleType == pt
              Surface(
                onClick = { vm.selectPoleType(pt) },
                color = if (selected) NelMint else Color.White,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NelGreen else NelLine),
                modifier = Modifier.weight(1f)
              ) {
                Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                  Image(
                    painter = painterResource(id = poleDrawableRes(pt)),
                    contentDescription = s.poleName(pt),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(12.dp))
                  )
                  Spacer(Modifier.height(6.dp))
                  Text(
                    text = s.poleName(pt),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3
                  )
                }
              }
            }
          }
        }

        Button(
          onClick = { vm.submitCurrentSurvey() },
          enabled = vm.currentFix != null && vm.selectedPoleType != null && vm.duplicateMatch == null && !poorHybridBlocked && !vm.isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(18.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
          if (vm.isSubmitting) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
          else Text("✓ ${s.submitSurveyBtn}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        }
      }
    }

    BottomEpoBannerCard(s = s, onClick = onBannerClick)
  }
}

/* ==================== SURVEYOR PAGE 2: DASHBOARD ==================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveyorDashboardPage(
  vm: MainScreenViewModel,
  s: UiStrings,
  onOpenSpinWheel: () -> Unit,
  onScanQr: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenNotifs: () -> Unit,
  onOpenEnquiry: () -> Unit,
  onOpenProfile: () -> Unit,
  onOpenGiftReq: () -> Unit,
  onOpenMyOrders: () -> Unit,
  onOpenShoppingApp: (String) -> Unit
) {
  val d = vm.dashboardData
  val sal = d?.salary
  val wal = d?.wallet

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (vm.isBlockedByAdmin) {
      BlockedAccountBanner(s = s, onOpenEnquiry = onOpenEnquiry)
    }
    // Survey & Gift Overview Card (100% Gift-based, zero salary terms)
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(s.salaryOverviewHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
            Text(vm.session?.name ?: s.surveyorDefaultName, fontSize = 14.sp, color = NelMuted)
          }
          OutlinedButton(
            onClick = { vm.refreshSurveyorDashboard(false) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
          ) {
            Text("↻ ${s.refreshBtn}", fontSize = 12.sp)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox(s.totalTodayPolesLabel, "${d?.totalPoles ?: 0} / ${d?.todayPoles ?: 0}", Modifier.weight(1f))
          StatBox("${s.todayLabel} ${s.giftShort}", "₹${"%.2f".format(d?.todayGift ?: 0.0)}", Modifier.weight(1f), NelGreen)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox(s.availableGiftLabel, "₹${"%.2f".format(wal?.availableBalance ?: 0.0)}", Modifier.weight(1f), NelGreen)
          StatBox(s.pendingLabel, "₹${"%.0f".format(sal?.pendingSalary ?: 0.0)}", Modifier.weight(1f), NelGoldInk)
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          val spunToday = vm.spinUsedToday || (d?.spinUsedToday == true)
          Button(
            onClick = onOpenSpinWheel,
            enabled = !spunToday,
            colors = ButtonDefaults.buttonColors(
              containerColor = if (spunToday) NelLine else NelGoldAccent,
              contentColor = if (spunToday) NelMuted else NelInk,
              disabledContainerColor = NelLine.copy(alpha = 0.6f),
              disabledContentColor = NelMuted
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text(
              text = if (spunToday) "✓ ${s.spinUsedTodayBtn}" else "🎡 ${s.spinNowBtn}",
              fontSize = 11.sp,
              fontWeight = FontWeight.ExtraBold,
              textAlign = TextAlign.Center
            )
          }
          OutlinedButton(
            onClick = onOpenHistory,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) { Text("📜 ${s.historyBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
          OutlinedButton(
            onClick = onScanQr,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) { Text("📷 ${s.qrScanBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
          OutlinedButton(
            onClick = onOpenNotifs,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) { Text("🔔 ${d?.unreadNotifications ?: 0}", fontSize = 11.sp, textAlign = TextAlign.Center) }
          Button(
            onClick = onOpenEnquiry,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) { Text("💬 ${s.enquiryBtn} (${vm.unreadChatCount})", fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
          OutlinedButton(
            onClick = onOpenProfile,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) { Text("👤 ${s.profileBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
        }
      }
    }

    // Gift Wallet & Orders Card
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(s.giftWalletHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox(s.availableGiftLabel, "₹${"%.2f".format(wal?.availableBalance ?: 0.0)}", Modifier.weight(1f), NelGreen)
          StatBox(s.reservedSpentLabel, "₹${"%.0f".format(wal?.reservedAmount ?: 0.0)} / ₹${"%.0f".format(wal?.spentAmount ?: 0.0)}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { onOpenShoppingApp("https://www.amazon.in") },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 40.dp)
          ) { Text(s.amazonName, fontSize = 11.sp, textAlign = TextAlign.Center) }
          OutlinedButton(
            onClick = { onOpenShoppingApp("https://www.flipkart.com") },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 40.dp)
          ) { Text(s.flipkartName, fontSize = 11.sp, textAlign = TextAlign.Center) }
          OutlinedButton(
            onClick = { onOpenShoppingApp("https://www.meesho.com") },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f).heightIn(min = 40.dp)
          ) { Text(s.meeshoName, fontSize = 11.sp, textAlign = TextAlign.Center) }
        }
        Button(
          onClick = onOpenGiftReq,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
          Text("🎁 ${s.requestGiftBtn}", fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        OutlinedButton(
          onClick = onOpenMyOrders,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
          Text("📦 ${s.myGiftOrdersPrefix} (${d?.orders?.size ?: 0})", fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
      }
    }

    BottomEpoBannerCard(s = s, onClick = onOpenGiftReq)
  }
}

/* ==================== ADMIN 2-PAGE VIEWS ==================== */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOverviewPage(
  vm: MainScreenViewModel,
  s: UiStrings,
  onOpenSalaryEdit: (AdminSurveyorSummary) -> Unit,
  onOpenNotify: () -> Unit,
  onOpenAppControl: () -> Unit,
  onOpenNotificationAccess: () -> Unit,
  onOpenDevices: () -> Unit,
  onOpenEnquiries: () -> Unit,
  onOpenSurveyorChat: (AdminSurveyorSummary) -> Unit
) {
  val adm = vm.adminData
  val cfg = adm?.appConfig ?: vm.appConfig
  var isAdminMapFullView by remember { mutableStateOf(false) }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🛡 ${s.adminOverviewTitle}", fontWeight = FontWeight.ExtraBold, color = NelGreen, fontSize = 13.sp)
            StatusPill(
              text = if (cfg.published) "${s.liveTag} ${cfg.latestVersionName}" else s.pausedTag,
              bg = if (cfg.published) NelMint else Color(0xFFFFE4E4),
              fg = if (cfg.published) NelGreen else NelRed
            )
          }
          OutlinedButton(
            onClick = { vm.refreshAdminOverview() },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
          ) { Text("↻ ${s.refreshBtn}", fontSize = 12.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox(s.totalTodayPolesLabel, "${adm?.totalPoles ?: 0} / ${adm?.todayPoles ?: 0}", Modifier.weight(1f))
          StatBox(s.pendingSalaryLabel, "₹${"%.0f".format(adm?.pendingSalaryTotal ?: 0.0)}", Modifier.weight(1f))
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Button(
            onClick = onOpenNotify,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text("📣 ${s.notifyBtn}", fontSize = 11.sp, textAlign = TextAlign.Center)
          }
          Button(
            onClick = onOpenEnquiries,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text("💬 ${s.enquiriesBtn} (${adm?.unreadChatCount ?: 0})", fontSize = 11.sp, textAlign = TextAlign.Center)
          }
          OutlinedButton(
            onClick = onOpenDevices,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text("📱 ${s.devicesBtn} (${adm?.adminDevices?.size ?: 0}/${adm?.maxAdminDevices ?: 3})", fontSize = 11.sp, textAlign = TextAlign.Center)
          }
          OutlinedButton(
            onClick = onOpenAppControl,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text("⚙ ${s.publishApkBtn}", fontSize = 11.sp, textAlign = TextAlign.Center)
          }
          OutlinedButton(
            onClick = onOpenNotificationAccess,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
          ) {
            Text("🔔 ${s.autoTrackBtn}", fontSize = 11.sp, textAlign = TextAlign.Center)
          }
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(210.dp)
          .padding(10.dp)
          .clip(RoundedCornerShape(14.dp))
      ) {
        OsmPoleMapView(
          markers = adm?.markers ?: emptyList(),
          myLat = null,
          myLng = null,
          myLocationLabel = s.legendMe,
          modifier = Modifier.fillMaxSize()
        )
        Surface(
          onClick = { isAdminMapFullView = true },
          color = Color.White.copy(alpha = 0.94f),
          shape = RoundedCornerShape(999.dp),
          shadowElevation = 4.dp,
          border = BorderStroke(1.dp, NelLine),
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
        ) {
          Text(
            text = "⛶ ${s.fullViewBtn}",
            color = NelGreen,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
          )
        }
      }
      if (isAdminMapFullView) {
        FullScreenMapDialog(
          markers = adm?.markers ?: emptyList(),
          myLat = null,
          myLng = null,
          s = s,
          isLocating = false,
          hasFix = false,
          onGetLocation = null,
          onMinimize = { isAdminMapFullView = false }
        )
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.surveyorsAndSalaryTitle, fontWeight = FontWeight.Bold)
        (adm?.surveyors ?: emptyList()).forEach { srv ->
          Surface(color = NelBg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelLine)) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("${srv.name} (${srv.poleCount} ${s.polesWord})", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (!srv.active) {
                  StatusPill(s.blockedTag, Color(0xFFFFE4E4), NelRed)
                }
              }
              val deviceLine = listOfNotNull(
                srv.email.takeIf { it.isNotBlank() },
                srv.deviceModel.takeIf { it.isNotBlank() },
                srv.appVersion.takeIf { it.isNotBlank() }
              ).joinToString(" · ")
              if (deviceLine.isNotBlank()) {
                Text("📱 $deviceLine", fontSize = 11.sp, color = NelGreen)
              }
              Text("${s.paidLabel}: ₹${"%.0f".format(srv.paidSalary)} | ${s.pendingLabel}: ₹${"%.0f".format(srv.pendingSalary)}", fontSize = 12.sp, color = NelMuted)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                OutlinedButton(
                  onClick = { onOpenSalaryEdit(srv) },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("💰 ${s.editSalaryBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
                Button(
                  onClick = { onOpenSurveyorChat(srv) },
                  colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text("💬 ${s.enquiryBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
                OutlinedButton(
                  onClick = { vm.adminToggleSurveyor(srv.surveyorId, srv.name, !srv.active) },
                  border = BorderStroke(1.dp, if (srv.active) NelRed else NelGreen),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                  Text(
                    text = if (srv.active) "🚫 ${s.blockBtn}" else "✓ ${s.unblockBtn}",
                    color = if (srv.active) NelRed else NelGreen,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminGiftOrdersPage(
  vm: MainScreenViewModel,
  s: UiStrings,
  onManageOrder: (GiftOrderItem) -> Unit,
  onOpenLink: (String) -> Unit,
  onCopyAddress: (String) -> Unit
) {
  val orders = vm.adminData?.orders ?: emptyList()
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text("🎁 ${s.giftOrderRequestsTitle} (${orders.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
      OutlinedButton(
        onClick = { vm.adminPollGmail() },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
      ) { Text("✉ ${s.syncGmailBtn}", fontSize = 12.sp) }
    }
    if (orders.isEmpty()) {
      Text(s.noGiftOrdersYet, color = NelMuted)
    } else {
      orders.forEach { o ->
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, NelLine)) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Text("${o.surveyorName} · ${s.platformLabel(o.platform)}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
              StatusPill(s.orderStageLabel(o.orderStatus), NelMint, NelGreen)
            }
            Text("${o.productName} (₹${"%.2f".format(o.reservedAmount)})", fontWeight = FontWeight.SemiBold)
            val fullAddr = "${o.receiverName}, ${o.receiverMobile}, ${o.deliveryAddress} - ${o.deliveryPincode}"
            Text("${s.deliverToLabel}: $fullAddr", fontSize = 12.sp, color = NelMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = { onOpenLink(o.productUrl) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
              ) { Text("↗ ${s.openLinkBtn}", fontSize = 12.sp) }
              OutlinedButton(
                onClick = { onCopyAddress(fullAddr) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
              ) { Text(s.copyAddrBtn, fontSize = 12.sp) }
              Button(
                onClick = { onManageOrder(o) },
                colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
              ) {
                Text(s.updateBtn, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}

/* ==================== BOTTOM SHEETS ==================== */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GiftRequestBottomSheet(
  s: UiStrings,
  availBalance: Double,
  savedAddress: DeliveryAddressBook,
  initialUrl: String,
  defaultReceiver: String,
  defaultPhone: String,
  onExtractProduct: suspend (String) -> SurveyRepository.ExtractedProductInfo,
  onDismiss: () -> Unit,
  onSubmit: (String, String, String, String, DeliveryAddressBook) -> Unit
) {
  var platform by remember { mutableStateOf(detectPlatform(initialUrl)) }
  var url by remember { mutableStateOf(initialUrl) }
  var productName by remember { mutableStateOf("") }
  var price by remember { mutableStateOf("") }
  var isExtracting by remember { mutableStateOf(false) }
  var lastExtractedInput by remember { mutableStateOf("") }
  var lastAutoName by remember { mutableStateOf("") }
  var lastAutoPrice by remember { mutableStateOf("") }
  var recName by remember { mutableStateOf(savedAddress.receiverName.ifBlank { defaultReceiver }) }
  var recMobile by remember { mutableStateOf(savedAddress.receiverMobile.ifBlank { defaultPhone }) }
  var address by remember { mutableStateOf(savedAddress.deliveryAddress) }
  var pincode by remember { mutableStateOf(savedAddress.deliveryPincode) }

  LaunchedEffect(url) {
    val trimmed = url.trim()
    if (!trimmed.contains("http://") && !trimmed.contains("https://")) return@LaunchedEffect
    if (trimmed == lastExtractedInput) return@LaunchedEffect
    delay(350L)
    lastExtractedInput = trimmed
    isExtracting = true
    val info = runCatching { onExtractProduct(trimmed) }.getOrNull()
    isExtracting = false
    if (info != null) {
      platform = info.platform
      if (info.resolvedUrl.isNotBlank() && info.resolvedUrl != trimmed) {
        lastExtractedInput = info.resolvedUrl
        url = info.resolvedUrl
      }
      if (info.productName.isNotBlank() && (productName.isBlank() || productName == lastAutoName)) {
        productName = info.productName
        lastAutoName = info.productName
      }
      if (info.price > 0.0 && (price.isBlank() || price == lastAutoPrice)) {
        val formattedPrice = if (info.price % 1.0 == 0.0) info.price.toInt().toString() else "%.2f".format(info.price)
        price = formattedPrice
        lastAutoPrice = formattedPrice
      }
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .padding(16.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text("🎁 ${s.requestGiftTitle} (${s.availBalanceLabel}: ₹${"%.2f".format(availBalance)})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Amazon", "Flipkart", "Meesho").forEach { p ->
          FilterChip(selected = platform == p, onClick = { platform = p }, label = { Text(s.platformLabel(p)) })
        }
      }
      OutlinedTextField(
        value = url,
        onValueChange = { url = it; platform = detectPlatform(it) },
        label = { Text(s.productLinkLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      if (isExtracting) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NelGreen)
          Text(s.extractingProductHint, fontSize = 12.sp, color = NelGreen, fontWeight = FontWeight.SemiBold)
        }
      }
      OutlinedTextField(value = productName, onValueChange = { productName = it }, label = { Text(s.productNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text(s.productPriceLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      HorizontalDivider(color = NelLine)
      Text(s.deliveryAddrHeader, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(value = recName, onValueChange = { recName = it }, label = { Text(s.receiverNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = recMobile, onValueChange = { recMobile = it.take(10) }, label = { Text(s.tenDigitMobileLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(s.fullAddressLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = pincode, onValueChange = { pincode = it.take(6) }, label = { Text(s.sixDigitPincodeLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = { onSubmit(platform, url, productName, price, DeliveryAddressBook(recName, recMobile, address, pincode)) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp)
      ) {
        Text("${s.submitOrderReqBtn} →", fontWeight = FontWeight.Bold)
      }
      Spacer(Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MyOrdersBottomSheet(
  s: UiStrings,
  orders: List<GiftOrderItem>,
  onDismiss: () -> Unit,
  onCancel: (GiftOrderItem) -> Unit,
  onTrack: (String) -> Unit
) {
  val stages = listOf("REQUEST_RECEIVED", "APPROVED", "ORDER_PLACED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED")
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .padding(16.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text("📦 ${s.myGiftOrdersTitle}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
      if (orders.isEmpty()) {
        Text(s.noGiftOrdersYet, color = NelMuted)
      } else {
        orders.forEach { o ->
          var showOtp by remember { mutableStateOf(false) }
          Card(colors = CardDefaults.cardColors(containerColor = NelBg), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, NelLine)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Text("${s.platformLabel(o.platform)} · ${o.productName}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("₹${"%.2f".format(o.reservedAmount)}", fontWeight = FontWeight.Bold, color = NelGreen)
              }
              val idx = stages.indexOf(o.orderStatus)
              FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                stages.forEachIndexed { i, st ->
                  Surface(
                    color = when {
                      i < idx -> NelMint
                      i == idx -> NelGreen
                      else -> Color(0xFFE7ECE8)
                    },
                    shape = RoundedCornerShape(999.dp)
                  ) {
                    Text(
                      s.orderStageLabel(st),
                      color = if (i == idx) Color.White else NelInk,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
              if (o.externalOrderId.isNotBlank()) Text("#${o.externalOrderId}", fontSize = 12.sp)
              if (o.expectedDelivery.isNotBlank()) Text("${s.expectedLabel}: ${o.expectedDelivery}", fontSize = 12.sp)
              if (o.deliveryOtpAvailable) {
                Surface(color = NelGoldBg, shape = RoundedCornerShape(10.dp)) {
                  Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text(if (showOtp) "🔐 ${s.deliveryOtpLabel}: ${o.deliveryOtp}" else "🔐 ${s.deliveryOtpLabel}", fontWeight = FontWeight.Bold, color = NelGoldInk)
                      TextButton(onClick = { showOtp = !showOtp }) { Text(if (showOtp) "✕" else "👁") }
                    }
                    Text(s.otpWarning, fontSize = 11.sp, color = NelGoldInk)
                  }
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (o.trackingUrl.isNotBlank()) OutlinedButton(onClick = { onTrack(o.trackingUrl) }) { Text("↗ ${s.trackBtn}") }
                if (o.orderStatus == "REQUEST_RECEIVED" || o.orderStatus == "APPROVED") {
                  OutlinedButton(onClick = { onCancel(o) }) { Text(s.cancelBtn) }
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminEditSalarySheet(
  s: UiStrings,
  surveyor: AdminSurveyorSummary,
  onDismiss: () -> Unit,
  onSave: (String, String, String) -> Unit
) {
  var monthly by remember { mutableStateOf(surveyor.monthlySalary.toString()) }
  var paid by remember { mutableStateOf(surveyor.paidSalary.toString()) }
  var note by remember { mutableStateOf(surveyor.salaryNote) }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("💰 ${s.editSalaryTitlePrefix} — ${surveyor.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text(s.monthlyInrLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = paid, onValueChange = { paid = it }, label = { Text(s.paidInrLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(s.noteLabel) }, modifier = Modifier.fillMaxWidth())
      Button(onClick = { onSave(monthly, paid, note) }, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.fillMaxWidth()) {
        Text(s.saveAndNotifyBtn)
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminEditOrderSheet(
  s: UiStrings,
  order: GiftOrderItem,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String, String, String) -> Unit
) {
  var status by remember { mutableStateOf(order.orderStatus) }
  var extId by remember { mutableStateOf(order.externalOrderId) }
  var paid by remember { mutableStateOf(if (order.actualPaidAmount > 0) order.actualPaidAmount.toString() else order.reservedAmount.toString()) }
  var eta by remember { mutableStateOf(order.expectedDelivery) }
  var trackUrl by remember { mutableStateOf(order.trackingUrl) }
  var otp by remember { mutableStateOf(order.deliveryOtp) }
  var remarks by remember { mutableStateOf(order.adminRemarks) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("${s.manageTitlePrefix} ${order.giftRequestId}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("APPROVED", "ORDER_PLACED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED", "REJECTED").forEach { st ->
          FilterChip(selected = status == st, onClick = { status = st }, label = { Text(s.orderStageLabel(st), fontSize = 11.sp) })
        }
      }
      OutlinedTextField(value = extId, onValueChange = { extId = it }, label = { Text(s.externalOrderIdLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = paid, onValueChange = { paid = it }, label = { Text(s.actualPaidInrLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = eta, onValueChange = { eta = it }, label = { Text(s.expectedDeliveryLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = trackUrl, onValueChange = { trackUrl = it }, label = { Text(s.trackingUrlLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = otp, onValueChange = { otp = it }, label = { Text(s.deliveryOtpOptionalLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text(s.remarksLabel) }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = { onSave(status, extId, paid, eta, trackUrl, otp, remarks) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth()
      ) { Text(s.saveAndNotifyBtn) }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSendNoticeSheet(s: UiStrings, onDismiss: () -> Unit, onSend: (String, String, String) -> Unit) {
  var target by remember { mutableStateOf("ALL") }
  var title by remember { mutableStateOf(s.appTitle) }
  var msg by remember { mutableStateOf("") }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("📣 ${s.sendNotificationTitle}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text(s.targetLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(s.titleLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text(s.messageLabel) }, modifier = Modifier.fillMaxWidth())
      Button(onClick = { onSend(target, title, msg) }, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.fillMaxWidth()) {
        Text(s.sendBtn)
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminAppControlSheet(
  s: UiStrings,
  current: com.example.neltechpolesurvey.data.AppConfigInfo,
  onDismiss: () -> Unit,
  onSave: (Boolean, String, String, String, String, String, Boolean) -> Unit
) {
  var published by remember { mutableStateOf(current.published) }
  var unpublishMsg by remember { mutableStateOf(current.unpublishMsg.ifBlank { s.pausedDefaultMsg }) }
  var verCode by remember { mutableStateOf(current.latestVersionCode.toString()) }
  var verName by remember { mutableStateOf(current.latestVersionName) }
  var apkUrl by remember { mutableStateOf(current.updateApkUrl) }
  var notes by remember { mutableStateOf(current.updateNotes) }
  var sendPush by remember { mutableStateOf(true) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .padding(16.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text("⚙ ${s.appControlTitle}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = published, onClick = { published = true }, label = { Text("🟢 ${s.publishedChip}") })
        FilterChip(selected = !published, onClick = { published = false }, label = { Text("⏸ ${s.unpublishedChip}") })
      }
      OutlinedTextField(value = unpublishMsg, onValueChange = { unpublishMsg = it }, label = { Text(s.pauseMsgLabel) }, modifier = Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = verCode, onValueChange = { verCode = it }, label = { Text(s.versionCodeLabel) }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = verName, onValueChange = { verName = it }, label = { Text(s.versionNameLabel) }, modifier = Modifier.weight(1f))
      }
      OutlinedTextField(value = apkUrl, onValueChange = { apkUrl = it }, label = { Text(s.driveApkUrlLabel) }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(s.updateNotesLabel) }, modifier = Modifier.fillMaxWidth())
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = sendPush, onClick = { sendPush = !sendPush }, label = { Text("🔔 ${if (sendPush) s.sendUpdatePushOn else s.sendUpdatePushOff}") })
      }
      Button(
        onClick = { onSave(published, unpublishMsg, verCode, verName, apkUrl, notes, sendPush) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(s.saveAppConfigBtn)
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

/* ==================== MAP, POLE IMAGES & UI HELPERS ==================== */

private fun poleDrawableRes(type: PoleType): Int = when (type) {
  PoleType.CONCRETE -> R.drawable.pole_concrete
  PoleType.TRANSFORMER -> R.drawable.pole_transformer
  PoleType.WOODEN -> R.drawable.pole_wooden
  PoleType.STREETLIGHT -> R.drawable.pole_streetlight
}

@Composable
private fun FullScreenMapDialog(
  markers: List<MapPoleMarker>,
  myLat: Double?,
  myLng: Double?,
  focusLat: Double? = null,
  focusLng: Double? = null,
  focusLabel: String? = null,
  s: UiStrings,
  isLocating: Boolean,
  hasFix: Boolean,
  onGetLocation: (() -> Unit)?,
  onMinimize: () -> Unit
) {
  Dialog(
    onDismissRequest = onMinimize,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
      Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("🟢 ${s.legendPole}   🟡 ${s.legendPending}   🔵 ${s.legendMe}", fontSize = 12.sp, color = NelInk, fontWeight = FontWeight.Bold)
          Button(
            onClick = onMinimize,
            colors = ButtonDefaults.buttonColors(containerColor = NelMint, contentColor = NelGreen),
            shape = RoundedCornerShape(999.dp)
          ) {
            Text("✕ ${s.minimizeBtn}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
          }
        }
        OsmPoleMapView(
          markers = markers,
          myLat = myLat,
          myLng = myLng,
          focusLat = focusLat,
          focusLng = focusLng,
          focusLabel = focusLabel,
          myLocationLabel = s.legendMe,
          modifier = Modifier.weight(1f).fillMaxWidth()
        )
        if (onGetLocation != null) {
          Button(
            onClick = onGetLocation,
            enabled = !isLocating,
            colors = ButtonDefaults.buttonColors(containerColor = NelGoldBg, contentColor = NelInk),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp)
          ) {
            if (isLocating) {
              CircularProgressIndicator(color = NelInk, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(8.dp))
              Text(s.gettingFastGps, fontWeight = FontWeight.Bold)
            } else {
              Text("📍 ${if (hasFix) s.refreshLocationBtn else s.getLocationBtn}", fontWeight = FontWeight.ExtraBold)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun OsmPoleMapView(
  markers: List<MapPoleMarker>,
  myLat: Double?,
  myLng: Double?,
  focusLat: Double? = null,
  focusLng: Double? = null,
  focusLabel: String? = null,
  recenterTick: Int = 0,
  myLocationLabel: String,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val lastFocusedKey = remember { mutableStateOf("") }
  val hasCenteredOnGps = remember { mutableStateOf(false) }
  val lastRecenterTick = remember { mutableStateOf(recenterTick) }
  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        isHorizontalMapRepetitionEnabled = false
        isVerticalMapRepetitionEnabled = false
        controller.setZoom(if (focusLat != null) 18.5 else 16.5)
        controller.setCenter(GeoPoint(focusLat ?: myLat ?: 11.1271, focusLng ?: myLng ?: 78.6569))
        // Prevent outer Jetpack Compose verticalScroll from stealing map pan/zoom drag gestures
        setOnTouchListener { v, event ->
          val disallow = when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN,
            android.view.MotionEvent.ACTION_MOVE,
            android.view.MotionEvent.ACTION_POINTER_DOWN -> true
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL -> false
            else -> null
          }
          if (disallow != null) {
            var p = v.parent
            while (p != null) {
              p.requestDisallowInterceptTouchEvent(disallow)
              p = p.parent
            }
          }
          false
        }
      }
    },
    update = { map ->
      map.overlays.clear()
      val greenIcon = rememberPinDrawable(context, 0xFF26734D.toInt())
      val yellowIcon = rememberPinDrawable(context, 0xFFE2A900.toInt())
      val blueIcon = rememberPinDrawable(context, 0xFF1D70B8.toInt())
      val focusIcon = rememberPinDrawable(context, 0xFFD93025.toInt())

      markers.forEach { m ->
        val mk = Marker(map).apply {
          position = GeoPoint(m.lat, m.lng)
          title = m.poleId
          icon = if (m.isPendingOffline) yellowIcon else greenIcon
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        map.overlays.add(mk)
      }

      if (myLat != null && myLng != null) {
        val me = Marker(map).apply {
          position = GeoPoint(myLat, myLng)
          title = myLocationLabel
          icon = blueIcon
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        map.overlays.add(me)
      }

      if (focusLat != null && focusLng != null) {
        val focusMk = Marker(map).apply {
          position = GeoPoint(focusLat, focusLng)
          title = focusLabel ?: "Pole"
          icon = focusIcon
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        map.overlays.add(focusMk)
        val fKey = "F:${"%.6f".format(focusLat)},${"%.6f".format(focusLng)}"
        if (lastFocusedKey.value != fKey) {
          lastFocusedKey.value = fKey
          map.controller.setZoom(18.5)
          map.controller.animateTo(GeoPoint(focusLat, focusLng))
        }
      } else if (myLat != null && myLng != null) {
        val manualRecenter = lastRecenterTick.value != recenterTick
        val returningFromPoleFocus = lastFocusedKey.value.startsWith("F:")
        if (!hasCenteredOnGps.value || manualRecenter || returningFromPoleFocus) {
          hasCenteredOnGps.value = true
          lastRecenterTick.value = recenterTick
          lastFocusedKey.value = "GPS"
          map.controller.setZoom(17.5)
          map.controller.animateTo(GeoPoint(myLat, myLng))
        }
      }
      map.invalidate()
    }
  )
}

@Composable
private fun BlockedAccountBanner(s: UiStrings, onOpenEnquiry: () -> Unit) {
  Card(
    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEFEF)),
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, Color(0xFFF2BFBA))
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "🚫 ${s.blockedAccountMsg}",
        color = NelRed,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.weight(1f).padding(end = 8.dp)
      )
      Button(
        onClick = onOpenEnquiry,
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
      ) {
        Text("💬 ${s.enquiryBtn}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminDevicesSheet(
  s: UiStrings,
  devices: List<AdminDeviceInfo>,
  maxDevices: Int,
  currentDeviceId: String,
  onRemoveDevice: (String) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text("📱 ${s.adminDevicesTitle} (${devices.size}/$maxDevices)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      devices.forEach { d ->
        Surface(color = NelBg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelLine)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text = d.deviceModel.ifBlank { "Device" } + if (d.deviceId == currentDeviceId) " (This)" else "",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
              )
              val sub = listOfNotNull(d.identifier.takeIf { it.isNotBlank() }, d.deviceOs.takeIf { it.isNotBlank() }).joinToString(" · ")
              if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = NelMuted)
            }
            OutlinedButton(
              onClick = { onRemoveDevice(d.deviceId) },
              border = BorderStroke(1.dp, NelRed),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text(s.removeDeviceBtn, color = NelRed, fontSize = 11.sp)
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminEnquiryInboxSheet(
  s: UiStrings,
  threads: List<ChatThreadSummary>,
  onRefresh: () -> Unit,
  onSelectThread: (ChatThreadSummary) -> Unit,
  onDismiss: () -> Unit
) {
  LaunchedEffect(Unit) { onRefresh() }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("💬 ${s.enquiriesBtn}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        OutlinedButton(onClick = onRefresh, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
          Text("↻ ${s.refreshBtn}", fontSize = 12.sp)
        }
      }
      if (threads.isEmpty()) {
        Text(s.noThreadsYet, color = NelMuted, modifier = Modifier.padding(vertical = 12.dp))
      } else {
        threads.forEach { t ->
          Surface(
            onClick = { onSelectThread(t) },
            color = NelBg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, NelLine)
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(t.surveyorName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (t.unreadCount > 0) StatusPill("${t.unreadCount}", Color(0xFFFFE4E4), NelRed)
              }
              Text(t.lastMessage, fontSize = 12.sp, color = NelMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnquiryChatSheet(
  s: UiStrings,
  vm: MainScreenViewModel,
  targetSurveyorId: String,
  targetSurveyorName: String,
  onDismiss: () -> Unit
) {
  val isAdmin = vm.session?.role == "ADMIN"
  var draft by remember { mutableStateOf("") }

  LaunchedEffect(targetSurveyorId, targetSurveyorName) {
    while (true) {
      vm.loadChatMessages(targetSurveyorId, targetSurveyorName)
      delay(6000)
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = if (isAdmin) "💬 $targetSurveyorName" else "💬 ${s.enquiryBtn}",
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp
        )
        OutlinedButton(
          onClick = { vm.loadChatMessages(targetSurveyorId, targetSurveyorName) },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
        ) { Text("↻ ${s.refreshBtn}", fontSize = 12.sp) }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 180.dp, max = 320.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (vm.chatMessages.isEmpty()) {
          Text(s.noMessagesYet, color = NelMuted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
        } else {
          vm.chatMessages.forEach { m ->
            val mine = (isAdmin && m.senderRole == "ADMIN") || (!isAdmin && m.senderRole == "SURVEYOR")
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
            ) {
              Surface(
                color = if (mine) NelGreen else NelMint,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(0.84f)
              ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(m.message, color = if (mine) Color.White else NelInk, fontSize = 14.sp)
                  Text(
                    text = m.senderName.ifBlank { m.senderRole },
                    color = if (mine) Color.White.copy(alpha = 0.78f) else NelMuted,
                    fontSize = 10.sp
                  )
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          placeholder = { Text(if (isAdmin) s.chatAdminPlaceholder else s.chatPlaceholder, fontSize = 13.sp) },
          singleLine = false,
          maxLines = 3,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.weight(1f)
        )
        Button(
          onClick = {
            vm.sendChatMessage(draft, targetSurveyorId, targetSurveyorName) { draft = "" }
          },
          enabled = !vm.isSendingChat && draft.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
          modifier = Modifier.heightIn(min = 52.dp)
        ) {
          Text(s.sendBtn, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
      }
      Spacer(Modifier.height(14.dp))
    }
  }
}

@Composable
private fun EpoSplashOverlay(s: UiStrings) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF164E35)),
    contentAlignment = Alignment.Center
  ) {
    Image(
      painter = painterResource(id = R.drawable.epo_splash_banner),
      contentDescription = s.appTitle,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize()
    )
    Surface(
      color = Color(0xCC182B22),
      shape = RoundedCornerShape(999.dp),
      border = BorderStroke(1.dp, NelGoldAccent),
      modifier = Modifier.padding(top = 260.dp)
    ) {
      Text(
        text = s.appSubtitle,
        color = Color(0xFFFFE59E),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp)
      )
    }
  }
}

@Composable
private fun BottomEpoBannerCard(s: UiStrings, onClick: () -> Unit) {
  val resId = if (s.isTamil) R.drawable.epo_bottom_banner_ta else R.drawable.epo_bottom_banner_en
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, NelLine),
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Image(
      painter = painterResource(id = resId),
      contentDescription = s.appTitle,
      contentScale = ContentScale.FillWidth,
      modifier = Modifier.fillMaxWidth()
    )
  }
}

@Composable
private fun UserProfileScreen(
  vm: MainScreenViewModel,
  s: UiStrings,
  onBack: () -> Unit
) {
  val activeSession = vm.session ?: return
  val dash = vm.dashboardData
  var fullName by remember(activeSession.name) { mutableStateOf(activeSession.name) }
  var recName by remember(vm.deliveryBook.receiverName, activeSession.name) {
    mutableStateOf(vm.deliveryBook.receiverName.ifBlank { activeSession.name })
  }
  var recMobile by remember(vm.deliveryBook.receiverMobile, activeSession.phone) {
    mutableStateOf(vm.deliveryBook.receiverMobile.ifBlank { activeSession.phone })
  }
  var delAddr by remember(vm.deliveryBook.deliveryAddress) { mutableStateOf(vm.deliveryBook.deliveryAddress) }
  var delPin by remember(vm.deliveryBook.deliveryPincode) { mutableStateOf(vm.deliveryBook.deliveryPincode) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text("👤 ${s.profileTitle}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelInk)
      OutlinedButton(
        onClick = onBack,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
      ) { Text("← ${s.backWord}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.accountDetailsHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Image(
            painter = painterResource(id = R.drawable.epo_app_logo),
            contentDescription = activeSession.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(CircleShape)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(activeSession.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NelInk)
            if (activeSession.surveyorId.isNotBlank()) {
              Text(activeSession.surveyorId, fontSize = 12.sp, color = NelGreen, fontWeight = FontWeight.Bold)
            }
            if (activeSession.phone.isNotBlank()) {
              Text("📞 +91 ${activeSession.phone}", fontSize = 12.sp, color = NelMuted)
            }
            if (activeSession.email.isNotBlank()) {
              Text("✉ ${activeSession.email}", fontSize = 12.sp, color = NelMuted)
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
          StatBox(s.totalTodayPolesLabel, "${dash?.totalPoles ?: 0} / ${dash?.todayPoles ?: 0}", Modifier.weight(1f))
          StatBox(s.availableGiftLabel, "₹${"%.2f".format(dash?.wallet?.availableBalance ?: 0.0)}", Modifier.weight(1f), NelGreen)
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(s.savedDeliveryHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
        OutlinedTextField(
          value = fullName,
          onValueChange = { fullName = it },
          label = { Text(s.nameLabel) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = recName,
          onValueChange = { recName = it },
          label = { Text(s.receiverNameLabel) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = recMobile,
          onValueChange = { recMobile = it.filter { ch -> ch.isDigit() }.take(10) },
          label = { Text(s.tenDigitMobileLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = delAddr,
          onValueChange = { delAddr = it },
          label = { Text(s.fullAddressLabel) },
          maxLines = 3,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = delPin,
          onValueChange = { delPin = it.filter { ch -> ch.isDigit() }.take(6) },
          label = { Text(s.sixDigitPincodeLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth()
        )
        Button(
          onClick = {
            vm.saveProfileAndDeliveryAddress(
              nextName = fullName,
              addr = DeliveryAddressBook(
                receiverName = recName,
                receiverMobile = recMobile,
                deliveryAddress = delAddr,
                deliveryPincode = delPin
              )
            )
          },
          enabled = !vm.isSavingProfile,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
          if (vm.isSavingProfile) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
          else Text("✓ ${s.saveProfileBtn}", fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        OutlinedButton(
          onClick = { vm.previewCustomNotificationWidget() },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
        ) {
          Text("🔔 ${s.testTrayNotifBtn}", fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
      }
    }

    BottomEpoBannerCard(s = s, onClick = onBack)
  }
}

private fun rememberPinDrawable(context: Context, colorInt: Int): BitmapDrawable {
  val size = 44
  val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val c = AndroidCanvas(bmp)
  val p = Paint(Paint.ANTI_ALIAS_FLAG)
  p.color = android.graphics.Color.WHITE
  c.drawCircle(size / 2f, size / 2f, size / 2f, p)
  p.color = colorInt
  c.drawCircle(size / 2f, size / 2f, size / 2f - 4f, p)
  p.color = android.graphics.Color.WHITE
  p.textSize = 20f
  p.textAlign = Paint.Align.CENTER
  c.drawText("⚡", size / 2f, size / 2f + 7f, p)
  return BitmapDrawable(context.resources, bmp)
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = NelInk) {
  Surface(modifier = modifier, color = NelBg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelLine)) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = NelMuted, fontWeight = FontWeight.Bold)
      Text(value, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
    }
  }
}

@Composable
private fun StatusPill(text: String, bg: Color, fg: Color) {
  Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
    Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
  }
}

private fun detectPlatform(url: String): String = when {
  url.contains("flipkart", ignoreCase = true) || url.contains("fkrt", ignoreCase = true) -> "Flipkart"
  url.contains("meesho", ignoreCase = true) -> "Meesho"
  else -> "Amazon"
}

private fun openUrl(context: Context, url: String) {
  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private data class AccuracyBannerUi(
  val bg: Color,
  val fg: Color,
  val title: String,
  val sub: String,
  val icon: String
)

private fun copyToClipboard(context: Context, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  cm?.setPrimaryClip(ClipData.newPlainText("Address", text))
}

@Composable
private fun AppDisclaimerDialog(
  s: UiStrings,
  onAgree: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onAgree,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("⚠️", fontSize = 22.sp)
        Text(s.disclaimerTitle, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = NelGreen)
      }
    },
    text = {
      Text(
        text = s.disclaimerBody,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = NelInk
      )
    },
    confirmButton = {
      Button(
        onClick = onAgree,
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(s.disclaimerAgreeBtn, fontWeight = FontWeight.Bold)
      }
    }
  )
}

@Composable
private fun SpinWheelDialog(
  s: UiStrings,
  isSubmitting: Boolean,
  onSpinComplete: (Double) -> Unit,
  onDismiss: () -> Unit
) {
  val slices = remember { listOf(0.20, 0.50, 0.30, 0.80, 0.40, 1.00, 0.25, 0.75) }
  val sliceColors = remember {
    listOf(
      Color(0xFF26734D), Color(0xFFE5A93B),
      Color(0xFF2E8B57), Color(0xFF1D70B8),
      Color(0xFF3E9C67), Color(0xFFD97706),
      Color(0xFF185A3A), Color(0xFF0F766E)
    )
  }
  val rotation = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()
  var isAnimating by remember { mutableStateOf(false) }
  var wonAmount by remember { mutableStateOf<Double?>(null) }

  Dialog(onDismissRequest = { if (!isAnimating && !isSubmitting) onDismiss() }) {
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.5.dp, NelLine)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text("🎡 ${s.spinTitle}", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen, textAlign = TextAlign.Center)
        Text(s.spinSubtitle, fontSize = 12.sp, color = NelMuted, textAlign = TextAlign.Center)

        // Pointer triangle + Wheel
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text("▼", fontSize = 22.sp, color = Color(0xFFD93025), fontWeight = FontWeight.ExtraBold)
          Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val n = slices.size
              val sweep = 360f / n
              val radius = size.minDimension / 2f - 6f
              val cx = size.width / 2f
              val cy = size.height / 2f
              for (i in 0 until n) {
                val startDeg = rotation.value + i * sweep - 90f - sweep / 2f
                drawArc(
                  color = sliceColors[i % sliceColors.size],
                  startAngle = startDeg,
                  sweepAngle = sweep,
                  useCenter = true,
                  topLeft = Offset(cx - radius, cy - radius),
                  size = Size(radius * 2f, radius * 2f)
                )
              }
              drawCircle(
                color = Color.White,
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 6f)
              )
              drawCircle(
                color = NelGoldAccent,
                radius = 22f,
                center = Offset(cx, cy)
              )
            }
            Text("₹", color = NelInk, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
          }
        }

        // Amount legend chips
        Text(
          text = slices.joinToString("  ·  ") { "₹${"%.2f".format(it)}" },
          fontSize = 11.sp,
          color = NelMuted,
          textAlign = TextAlign.Center
        )

        if (wonAmount != null) {
          Surface(color = NelMint, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelGreen)) {
            Text(
              text = "🎁 ${s.spinWonPrefix}: +₹${"%.2f".format(wonAmount!!)}!",
              color = NelGreen,
              fontSize = 17.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
          }
          Button(
            onClick = onDismiss,
            enabled = !isSubmitting,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
          ) {
            Text(s.spinCloseBtn, fontWeight = FontWeight.Bold)
          }
        } else {
          Button(
            onClick = {
              if (isAnimating) return@Button
              isAnimating = true
              val winIdx = slices.indices.random()
              val winVal = slices[winIdx]
              val sweep = 360f / slices.size
              val desiredMod = (360f - (winIdx * sweep)) % 360f
              val currentMod = ((rotation.value % 360f) + 360f) % 360f
              val delta = ((desiredMod - currentMod + 360f) % 360f)
              val target = rotation.value + 5 * 360f + delta
              scope.launch {
                rotation.animateTo(
                  targetValue = target,
                  animationSpec = tween(durationMillis = 3000, easing = FastOutSlowInEasing)
                )
                wonAmount = winVal
                isAnimating = false
                onSpinComplete(winVal)
              }
            },
            enabled = !isAnimating && !isSubmitting,
            colors = ButtonDefaults.buttonColors(containerColor = NelGoldAccent, contentColor = NelInk),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
          ) {
            Text(if (isAnimating) s.spinSpinningBtn else "🎯 ${s.spinBtn}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun GeneratedQrDialog(
  s: UiStrings,
  state: GeneratedQrUiState,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.5.dp, NelLine)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("📱 ${s.qrGeneratedTitle}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
        Text("${state.poleId} · ${s.qrCode5Label}: ${state.fiveDigitCode}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NelInk)
        Text("${"%.6f".format(state.lat)}, ${"%.6f".format(state.lng)}", fontSize = 12.sp, color = NelMuted)

        Image(
          bitmap = state.bitmap.asImageBitmap(),
          contentDescription = state.poleId,
          modifier = Modifier
            .size(220.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, NelLine, RoundedCornerShape(14.dp))
        )

        Surface(
          color = when {
            state.driveSaved -> NelMint
            state.isUploading -> NelGoldBg
            else -> Color(0xFFFFF0EE)
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (state.isUploading) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NelGoldInk)
              Spacer(Modifier.width(8.dp))
            }
            Text(
              text = when {
                state.isUploading -> s.qrUploadingMsg
                state.driveSaved -> "✓ ${s.qrSavedDriveMsg}"
                else -> "⚠ ${s.qrUploadFailedMsg}"
              },
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = when {
                state.driveSaved -> NelGreen
                state.isUploading -> NelGoldInk
                else -> NelRed
              },
              textAlign = TextAlign.Center
            )
          }
        }

        Button(
          onClick = onDismiss,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
        ) {
          Text(s.spinCloseBtn, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun QrDistanceResultDialog(
  s: UiStrings,
  state: ScannedQrDistanceState,
  voiceHelper: VoiceGuideHelper,
  isTamil: Boolean,
  onPickGalleryQr: () -> Unit,
  onViewOnMap: () -> Unit,
  onDismiss: () -> Unit
) {
  val distText = state.distanceMeters?.let { QrCodeHelper.formatDistance(it, isTamil) }
  val speakSentence = state.distanceMeters?.let { d ->
    val fmt = QrCodeHelper.formatDistance(d, isTamil)
    if (isTamil) {
      "மின்கம்பம் ${state.poleId} உங்கள் தற்போதைய இடத்திலிருந்து $fmt தூரத்தில் உள்ளது."
    } else {
      "Pole ${state.poleId} is $fmt away from your current location."
    }
  }

  LaunchedEffect(state.distanceMeters, state.poleId) {
    if (speakSentence != null && !state.isLocating) {
      voiceHelper.speak(speakSentence, if (isTamil) "ta" else "en")
    }
  }

  Dialog(onDismissRequest = onDismiss) {
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.5.dp, NelLine)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("📏 ${s.qrDistanceTitle}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
        Text(
          text = "${state.poleId}" + if (state.fiveDigitCode.isNotBlank()) " · #${state.fiveDigitCode}" else "",
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          color = NelInk
        )

        Surface(color = NelMint, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            if (distText != null) {
              Text(distText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
              Text(s.qrDistanceFromYou, fontSize = 12.sp, color = NelMuted, textAlign = TextAlign.Center)
            } else {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = NelGreen)
              Text(s.qrLocatingForDistMsg, fontSize = 12.sp, color = NelMuted, textAlign = TextAlign.Center)
            }
          }
        }

        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("QR: ${"%.6f".format(state.qrLat)}, ${"%.6f".format(state.qrLng)}", fontSize = 11.sp, color = NelMuted)
          if (state.myLat != null && state.myLng != null) {
            Text("GPS: ${"%.6f".format(state.myLat)}, ${"%.6f".format(state.myLng)}", fontSize = 11.sp, color = NelMuted)
          }
          if (state.error.isNotBlank()) {
            Text(state.error, fontSize = 11.sp, color = NelRed)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          if (speakSentence != null) {
            OutlinedButton(
              onClick = { voiceHelper.speak(speakSentence, if (isTamil) "ta" else "en") },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f)
            ) { Text("🔊 ${s.qrSpeakAgainBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
          }
          OutlinedButton(
            onClick = onPickGalleryQr,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
          ) { Text("🖼 ${s.qrScanGalleryBtn}", fontSize = 11.sp, textAlign = TextAlign.Center) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = onViewOnMap,
            colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f)
          ) { Text("🗺 ${s.qrViewOnMapBtn}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
          OutlinedButton(
            onClick = onDismiss,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f)
          ) { Text(s.cancelBtn, fontSize = 12.sp) }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RapidSurveyOverlay(
  vm: MainScreenViewModel,
  s: UiStrings,
  context: Context,
  voiceHelper: VoiceGuideHelper,
  hybridEnabled: Boolean,
  rapidCaptureTriggerTick: Int,
  onRapidVolumeTriggerActiveChanged: (Boolean) -> Unit,
  isMovingProvider: () -> Boolean,
  onUpdateSteps: () -> Unit,
  onDismiss: () -> Unit
) {
  val haptic = LocalHapticFeedback.current
  val fix = vm.currentFix
  val dup = vm.duplicateMatch
  val poorHybrid = hybridEnabled && fix != null && fix.accuracyMeters > 25f
  val canTapSave = fix != null && dup == null && !poorHybrid && !vm.isSubmitting
  val speedKmh = ((fix?.speedMps ?: 0f) * 3.6f).coerceAtLeast(0f)
  var pendingDeleteItem by remember { mutableStateOf<RapidSavedItem?>(null) }

  BackHandler { onDismiss() }

  // Keep screen awake during two-wheeler riding & wire Volume Up/Down hardware trigger
  DisposableEffect(vm.rapidVolumeTriggerEnabled) {
    onRapidVolumeTriggerActiveChanged(vm.rapidVolumeTriggerEnabled)
    val win = (context as? Activity)?.window
    win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose {
      onRapidVolumeTriggerActiveChanged(false)
      win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  var lastHandledVolTick by remember { mutableStateOf(rapidCaptureTriggerTick) }
  LaunchedEffect(rapidCaptureTriggerTick) {
    if (rapidCaptureTriggerTick > lastHandledVolTick) {
      lastHandledVolTick = rapidCaptureTriggerTick
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
      vm.submitRapidConcreteSurvey()
    }
  }

  LaunchedEffect(vm.rapidVoiceTick) {
    if (vm.rapidVoiceTick > 0 && vm.rapidVoiceText.isNotBlank()) {
      voiceHelper.speak(vm.rapidVoiceText, vm.lang)
    }
  }

  DisposableEffect(hybridEnabled) {
    val handle = FastLocationFetcher.startRapid1SecStream(
      context = context,
      hybridEnabled = hybridEnabled,
      isMovingProvider = isMovingProvider,
      onTickFix = { tickFix ->
        onUpdateSteps()
        vm.onRapidLocationTick(tickFix)
      },
      onError = { err -> vm.onLocationError(err) }
    )
    onDispose {
      handle.stop()
    }
  }

  Surface(modifier = Modifier.fillMaxSize(), color = NelBg) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // Top Header + Riding Mode / Hardware Button Pill + Live GPS & Speed Card
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("⚡ ${s.rapidModeTitle}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = NelGreen)
          OutlinedButton(
            onClick = onDismiss,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Text("✕ ${s.rapidExitBtn}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelRed)
          }
        }

        // Two-Wheeler safe riding reminder + Volume Up/Down + Auto Sync toggle pills
        Surface(
          color = NelGoldBg.copy(alpha = 0.72f),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, NelGoldAccent),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "🛵 ${s.rapidRiderHint}",
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = NelGoldInk,
              lineHeight = 15.sp
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Surface(
                onClick = { vm.toggleRapidVolumeTrigger() },
                color = if (vm.rapidVolumeTriggerEnabled) NelGreen else Color.White,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (vm.rapidVolumeTriggerEnabled) NelGreen else NelLine)
              ) {
                Text(
                  text = if (vm.rapidVolumeTriggerEnabled) "🔊 ${s.rapidVolTriggerOn}" else "🔇 ${s.rapidVolTriggerOff}",
                  color = if (vm.rapidVolumeTriggerEnabled) Color.White else NelInk,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
              }
              Surface(
                onClick = { vm.toggleAutoSync(!vm.autoSyncEnabled) },
                color = if (vm.autoSyncEnabled) NelGreen else Color.White,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, if (vm.autoSyncEnabled) NelGreen else NelGoldAccent)
              ) {
                Text(
                  text = if (vm.autoSyncEnabled) "🔄 ${s.autoSyncPillOn}" else "📴 ${s.autoSyncPillOff}",
                  color = if (vm.autoSyncEnabled) Color.White else NelGoldInk,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
              }
              val rapidPending = vm.offlineQueue.size
              if (rapidPending > 0) {
                Surface(
                  onClick = { if (!vm.isSyncing) vm.syncOfflineQueue(silent = false) },
                  color = NelMint,
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, NelGreen)
                ) {
                  Text(
                    text = if (vm.isSyncing) "⏳ ${s.syncing}" else "☁ ${s.syncNowBtn} ($rapidPending)",
                    color = NelGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }
          }
        }

        Surface(
          color = if (fix != null) NelMint else NelGoldBg,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, if (fix != null) NelGreen.copy(alpha = 0.35f) else NelLine),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = if (fix != null) "🟢 ${s.rapidLive1sMsg}" else "📡 ${s.rapidLive1sMsg}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (fix != null) NelGreen else NelGoldInk
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "🛵 ${"%.0f".format(speedKmh)} ${s.rapidSpeedUnit}",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = NelInk
                )
                fix?.let {
                  Text(
                    text = "±${"%.1f".format(it.accuracyMeters)} ${s.metersUnit}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (it.accuracyMeters <= 10f) NelGreen else NelGoldInk
                  )
                }
              }
            }
            Text(
              text = vm.detectedAddress.ifBlank { s.gettingFastGps },
              fontSize = 11.sp,
              color = NelInk,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (dup != null) {
          Surface(color = Color(0xFFFFF0EE), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelRed.copy(alpha = 0.4f))) {
            Text(
              text = "🚫 ${s.alreadySurveyedPrefix} (${dup.poleId} · ${dup.distanceMeters}${s.awayBlockedSuffix}",
              color = NelRed,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.fillMaxWidth().padding(8.dp),
              textAlign = TextAlign.Center
            )
          }
        }
      }

      // Centerpiece: Pole Type Quick Chips (Concrete default) + HUGE ROUND ONE-TAP SAVE BUTTON
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
          PoleType.entries.forEach { pt ->
            val sel = vm.rapidPoleType == pt
            FilterChip(
              selected = sel,
              onClick = { vm.selectRapidPoleType(pt) },
              label = { Text(s.poleName(pt), fontSize = 11.sp, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium) },
              colors = FilterChipDefaults.filterChipColors(selectedContainerColor = NelMint, selectedLabelColor = NelGreen)
            )
          }
        }

        StatusPill("${s.serialLabel}: ${vm.nextPoleSerial}", NelMint, NelGreen)

        Surface(
          onClick = {
            if (canTapSave) {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              vm.submitRapidConcreteSurvey()
            }
          },
          enabled = canTapSave,
          shape = CircleShape,
          color = if (canTapSave) NelGreen else NelLine,
          shadowElevation = if (canTapSave) 12.dp else 0.dp,
          border = BorderStroke(6.dp, if (canTapSave) NelMint else Color.White),
          modifier = Modifier.size(188.dp)
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(14.dp)) {
            if (vm.isSubmitting) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 4.dp, modifier = Modifier.size(44.dp))
            } else {
              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("⚡", fontSize = 32.sp)
                Text(
                  text = s.rapidTapSaveBtn,
                  color = if (canTapSave) Color.White else NelMuted,
                  fontSize = 18.sp,
                  fontWeight = FontWeight.ExtraBold,
                  textAlign = TextAlign.Center
                )
                Text(
                  text = s.poleName(vm.rapidPoleType),
                  color = if (canTapSave) Color.White.copy(alpha = 0.92f) else NelMuted,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center
                )
              }
            }
          }
        }

        val lastSaved = vm.rapidRecentSaved.firstOrNull()
        if (lastSaved != null) {
          Surface(
            color = NelMint,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, NelGreen),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = vm.rapidLastSavedLabel.ifBlank { "✓ ${lastSaved.poleId}" },
                  color = NelGreen,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.sp
                )
                if (vm.rapidRecentSaved.size > 1) {
                  Text(
                    text = "${s.rapidRecentHeader}: ${vm.rapidRecentSaved.take(4).joinToString(", ") { it.poleId }}",
                    color = NelMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
              OutlinedButton(
                onClick = { pendingDeleteItem = lastSaved },
                enabled = !vm.isDeletingSurvey,
                border = BorderStroke(1.dp, NelRed),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 32.dp)
              ) {
                Text("🗑 ${s.undoLastSavedBtn}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelRed)
              }
            }
          }
        } else if (vm.rapidLastSavedLabel.isNotBlank()) {
          Surface(color = NelMint, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelGreen)) {
            Text(
              text = vm.rapidLastSavedLabel,
              color = NelGreen,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 12.sp,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
          }
        }
      }

      // Bottom Session Counters
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        StatBox(s.rapidSessionSavedLabel, "${vm.rapidSavedCount}", Modifier.weight(1f), NelGreen)
        StatBox(
          "${s.todayLabel} ${s.giftShort}",
          "₹${"%.2f".format(vm.dashboardData?.todayGift ?: 0.0)}",
          Modifier.weight(1f),
          NelGreen
        )
      }
    }
  }

  pendingDeleteItem?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteItem = null },
      title = { Text(s.deleteConfirmTitle, fontWeight = FontWeight.Bold, color = NelInk) },
      text = { Text("${target.poleId} (${s.poleNameByKey(target.poleType)})\n${s.deleteConfirmBody}", color = NelMuted) },
      confirmButton = {
        Button(
          onClick = {
            val del = target
            pendingDeleteItem = null
            vm.deleteFalseSurvey(del.surveyId, del.poleId, del.isPendingOffline)
          },
          enabled = !vm.isDeletingSurvey,
          colors = ButtonDefaults.buttonColors(containerColor = NelRed)
        ) {
          Text(s.deletePoleBtn, fontWeight = FontWeight.Bold, color = Color.White)
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { pendingDeleteItem = null }) {
          Text(s.cancelBtn, fontWeight = FontWeight.SemiBold)
        }
      }
    )
  }
}
