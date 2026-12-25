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
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.neltech.polesurvey.BuildConfig
import com.example.neltechpolesurvey.data.AdminSurveyorSummary
import com.example.neltechpolesurvey.data.DeliveryAddressBook
import com.example.neltechpolesurvey.data.FastLocationFetcher
import com.example.neltechpolesurvey.data.GiftOrderItem
import com.example.neltechpolesurvey.data.MapPoleMarker
import com.example.neltechpolesurvey.data.PoleType
import com.example.neltechpolesurvey.data.StepSensorTracker
import com.example.neltechpolesurvey.data.SurveyRepository
import com.example.neltechpolesurvey.ui.theme.NelBg
import com.example.neltechpolesurvey.ui.theme.NelGoldBg
import com.example.neltechpolesurvey.ui.theme.NelGoldInk
import com.example.neltechpolesurvey.ui.theme.NelGreen
import com.example.neltechpolesurvey.ui.theme.NelInk
import com.example.neltechpolesurvey.ui.theme.NelLine
import com.example.neltechpolesurvey.ui.theme.NelMint
import com.example.neltechpolesurvey.ui.theme.NelMuted
import com.example.neltechpolesurvey.ui.theme.NelRed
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
  DisposableEffect(Unit) {
    stepTracker.start()
    onDispose { stepTracker.stop() }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(vm.toastMessage) {
    val msg = vm.toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      vm.dismissToast()
    }
  }

  var showLocDetailsSheet by remember { mutableStateOf(false) }
  var showSalarySheet by remember { mutableStateOf(false) }
  var showHistorySheet by remember { mutableStateOf(false) }
  var showNotifSheet by remember { mutableStateOf(false) }
  var showGiftRequestSheet by remember { mutableStateOf(false) }
  var showMyOrdersSheet by remember { mutableStateOf(false) }

  var editSalaryTarget by remember { mutableStateOf<AdminSurveyorSummary?>(null) }
  var editOrderTarget by remember { mutableStateOf<GiftOrderItem?>(null) }
  var showAdminNotifySheet by remember { mutableStateOf(false) }
  var showAdminAppControlSheet by remember { mutableStateOf(false) }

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

  val permLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { perms ->
    val locOk = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (locOk) {
      vm.updateStepSnapshot(stepTracker.snapshot())
      vm.startLocating()
      FastLocationFetcher.fetchFastLocation(
        context,
        onPreviewFix = { vm.onLocationFix(it, isFinal = false) },
        onFinalFix = { vm.onLocationFix(it, isFinal = true) },
        onError = { vm.onLocationError(it) }
      )
    } else {
      vm.onLocationError("Location permission denied")
    }
  }

  val requestLocationAndSensors: () -> Unit = {
    vm.updateStepSnapshot(stepTracker.snapshot())
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (fine || coarse) {
      vm.startLocating()
      FastLocationFetcher.fetchFastLocation(
        context,
        onPreviewFix = { vm.onLocationFix(it, isFinal = false) },
        onFinalFix = { vm.onLocationFix(it, isFinal = true) },
        onError = { vm.onLocationError(it) }
      )
    } else {
      val ask = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ask.add(Manifest.permission.ACTIVITY_RECOGNITION)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.add(Manifest.permission.POST_NOTIFICATIONS)
      permLauncher.launch(ask.toTypedArray())
    }
  }

  val activeSession = vm.session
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column {
            Text("⚡ NelTech Pole Survey", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(
              text = if (vm.lang == "ta") "மின்கம்பம் கணக்கெடுப்பு" else "Field Survey & Rewards",
              color = Color.White.copy(alpha = 0.85f),
              fontSize = 11.sp
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.toggleLang() }) {
              Text(if (vm.lang == "ta") "EN" else "தமிழ்", color = Color.White, fontWeight = FontWeight.Bold)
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
                Text("🔔 $unread", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
              }
            }
            if (activeSession != null) {
              TextButton(onClick = { vm.logout() }) {
                Text("Logout", color = Color.White, fontSize = 12.sp)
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
              label = { Text("Overview", fontWeight = FontWeight.Bold) }
            )
            NavigationBarItem(
              selected = vm.adminPage == 1,
              onClick = { vm.setAdminTab(1) },
              icon = { Text("🎁", fontSize = 18.sp) },
              label = { Text("Gift Orders", fontWeight = FontWeight.Bold) }
            )
          } else {
            NavigationBarItem(
              selected = vm.surveyorPage == 0,
              onClick = { vm.setSurveyorTab(0) },
              icon = { Text("⚡", fontSize = 18.sp) },
              label = { Text(if (vm.lang == "ta") "Survey" else "Survey", fontWeight = FontWeight.Bold) }
            )
            NavigationBarItem(
              selected = vm.surveyorPage == 1,
              onClick = { vm.setSurveyorTab(1) },
              icon = { Text("💰", fontSize = 18.sp) },
              label = { Text(if (vm.lang == "ta") "Dashboard" else "Dashboard", fontWeight = FontWeight.Bold) }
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
          reason = vm.unpublishReason,
          onRetry = { vm.checkAppStatus(showToastIfLive = true) },
          onAdminLogin = { vm.switchToAdminLoginFromPaused() }
        )
      } else if (activeSession == null) {
        LoginView(
          isLoading = vm.isLoggingIn,
          onSurveyorLogin = vm::loginSurveyor,
          onAdminLogin = vm::loginAdmin
        )
      } else if (activeSession.role == "ADMIN") {
        if (vm.adminPage == 0) {
          AdminOverviewPage(
            vm = vm,
            onOpenSalaryEdit = { editSalaryTarget = it },
            onOpenNotify = { showAdminNotifySheet = true },
            onOpenAppControl = { showAdminAppControlSheet = true },
            onOpenNotificationAccess = {
              runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
          )
        } else {
          AdminGiftOrdersPage(
            vm = vm,
            onManageOrder = { editOrderTarget = it },
            onOpenLink = { url -> openUrl(context, url) },
            onCopyAddress = { text -> copyToClipboard(context, text); vm.showToast("Address copied") }
          )
        }
      } else {
        if (vm.surveyorPage == 0) {
          SurveyorQuickSurveyPage(
            vm = vm,
            onGetLocation = requestLocationAndSensors,
            onOpenLocDetails = {
              vm.updateStepSnapshot(stepTracker.snapshot())
              showLocDetailsSheet = true
            }
          )
        } else {
          SurveyorDashboardPage(
            vm = vm,
            onOpenSalary = { showSalarySheet = true },
            onOpenHistory = { showHistorySheet = true },
            onOpenNotifs = {
              showNotifSheet = true
              vm.markNotificationsRead()
            },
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
        Text("📍 Location & Step Sensors", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Latitude: ${fix?.lat ?: "-"}")
        Text("Longitude: ${fix?.lng ?: "-"}")
        Text("GPS Accuracy: ${if (fix != null) "±${"%.1f".format(fix.accuracyMeters)} m" else "-"}")
        Text("Mock Location: ${if (fix?.isMock == true) "Yes" else "No"}")
        Text("Steps: ${vm.stepSnapshot.totalSteps} (${vm.stepSnapshot.sensorSource})")
        Text("Address: ${vm.detectedAddress.ifBlank { "-" }}")
        Spacer(Modifier.height(14.dp))
      }
    }
  }

  if (showSalarySheet) {
    ModalBottomSheet(onDismissRequest = { showSalarySheet = false }) {
      val sal = vm.dashboardData?.salary
      Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("💰 Salary Details", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Monthly Salary: ₹${"%.2f".format(sal?.monthlySalary ?: 0.0)}")
        Text("Paid Amount: ₹${"%.2f".format(sal?.paidSalary ?: 0.0)}", color = NelGreen, fontWeight = FontWeight.Bold)
        Text("Pending Salary: ₹${"%.2f".format(sal?.pendingSalary ?: 0.0)}", color = NelGoldInk, fontWeight = FontWeight.Bold)
        Text("Last Paid: ${sal?.lastPaidAt?.ifBlank { "—" } ?: "—"}")
        Text("Admin Note: ${sal?.salaryNote?.ifBlank { "—" } ?: "—"}")
        Spacer(Modifier.height(14.dp))
      }
    }
  }

  if (showHistorySheet) {
    ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("📜 Survey History", fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
          Text("No poles surveyed yet.", color = NelMuted)
        } else {
          all.forEach { item ->
            Card(
              colors = CardDefaults.cardColors(containerColor = if (item.pendingSync) NelGoldBg else NelBg),
              shape = RoundedCornerShape(14.dp)
            ) {
              Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("${item.poleId} · ${item.poleType}", fontWeight = FontWeight.Bold)
                  Text(
                    text = if (item.pendingSync) "Pending Sync" else "+₹${"%.2f".format(item.giftInr)}",
                    color = if (item.pendingSync) NelGoldInk else NelGreen,
                    fontWeight = FontWeight.Bold
                  )
                }
                Text(item.address.ifBlank { "${item.lat}, ${item.lng}" }, fontSize = 12.sp, color = NelMuted)
              }
            }
          }
        }
        Spacer(Modifier.height(14.dp))
      }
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
        Text("🔔 Notifications", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        val notifs = vm.dashboardData?.notifications ?: emptyList()
        if (notifs.isEmpty()) {
          Text("No notifications yet.", color = NelMuted)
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
      availBalance = vm.dashboardData?.wallet?.availableBalance ?: 0.0,
      savedAddress = vm.deliveryBook,
      initialUrl = vm.pendingSharedLink ?: "",
      defaultReceiver = vm.session?.name ?: "",
      defaultPhone = vm.session?.phone ?: "",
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
      orders = vm.dashboardData?.orders ?: emptyList(),
      onDismiss = { showMyOrdersSheet = false },
      onCancel = { vm.cancelGiftOrder(it) },
      onTrack = { openUrl(context, it) }
    )
  }

  /* ==================== ADMIN BOTTOM SHEETS ==================== */

  editSalaryTarget?.let { s ->
    AdminEditSalarySheet(
      surveyor = s,
      onDismiss = { editSalaryTarget = null },
      onSave = { monthly, paid, note ->
        vm.adminSaveSalary(s.surveyorId, s.name, monthly, paid, note) { editSalaryTarget = null }
      }
    )
  }

  editOrderTarget?.let { o ->
    AdminEditOrderSheet(
      order = o,
      onDismiss = { editOrderTarget = null },
      onSave = { status, extId, paid, eta, trackUrl, otp, remarks ->
        vm.adminSaveOrder(o.giftRequestId, status, extId, paid, eta, trackUrl, otp, remarks) { editOrderTarget = null }
      }
    )
  }

  if (showAdminNotifySheet) {
    AdminSendNoticeSheet(
      onDismiss = { showAdminNotifySheet = false },
      onSend = { target, title, msg ->
        vm.adminSendNotice(target, title, msg) { showAdminNotifySheet = false }
      }
    )
  }

  if (showAdminAppControlSheet) {
    AdminAppControlSheet(
      current = vm.adminData?.appConfig ?: vm.appConfig,
      onDismiss = { showAdminAppControlSheet = false },
      onSave = { pub, msg, verCode, verName, apkUrl, notes, push ->
        vm.adminSaveAppConfig(pub, msg, verCode, verName, apkUrl, notes, push) { showAdminAppControlSheet = false }
      }
    )
  }
}

/* ==================== UNPUBLISHED / PAUSED VIEW ==================== */

@Composable
private fun UnpublishedMaintenanceView(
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
        modifier = Modifier.fillMaxWidth().padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text("⏸️", fontSize = 40.sp)
        Text("App Paused by Admin", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NelInk)
        Text(reason.ifBlank { "App is temporarily paused for maintenance." }, color = NelMuted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.weight(1f)) {
            Text("↻ Check Again")
          }
          OutlinedButton(onClick = onAdminLogin, modifier = Modifier.weight(1f)) {
            Text("🛡 Admin Login")
          }
        }
      }
    }
  }
}

/* ==================== LOGIN VIEW ==================== */

@Composable
private fun LoginView(
  isLoading: Boolean,
  onSurveyorLogin: (String, String, String, String) -> Unit,
  onAdminLogin: (String) -> Unit
) {
  var isAdmin by remember { mutableStateOf(false) }
  var email by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var pin by remember { mutableStateOf("") }
  var adminPin by remember { mutableStateOf("") }

  val googleAccountPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      val chosen = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.trim().orEmpty()
      if (chosen.isNotBlank()) {
        email = chosen
        if (name.isBlank()) name = chosen.substringBefore("@")
        onSurveyorLogin(name, phone, pin, chosen)
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, NelLine)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("NelTech Survey Login", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NelInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(selected = !isAdmin, onClick = { isAdmin = false }, label = { Text("👷 Surveyor") })
          FilterChip(selected = isAdmin, onClick = { isAdmin = true }, label = { Text("🛡 Admin") })
        }

        if (!isAdmin) {
          Button(
            onClick = {
              @Suppress("DEPRECATION")
              val intent = AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)
              googleAccountPicker.launch(intent)
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = NelMint, contentColor = NelGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
          ) {
            Text("📧 Use Phone Gmail (1-Tap Auto Login)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
          }
          OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Phone Email (Auto / Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name / பெயர்") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = phone, onValueChange = { phone = it.take(10) }, label = { Text("Mobile (10 digits)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = pin, onValueChange = { pin = it.take(6) }, label = { Text("4-Digit PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        } else {
          OutlinedTextField(value = adminPin, onValueChange = { adminPin = it }, label = { Text("Admin PIN") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        }

        Button(
          onClick = { if (isAdmin) onAdminLogin(adminPin) else onSurveyorLogin(name, phone, pin, email) },
          enabled = !isLoading,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
          if (isLoading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
          else Text("Continue →", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/* ==================== SURVEYOR PAGE 1: QUICK SURVEY ==================== */

@Composable
private fun SurveyorQuickSurveyPage(
  vm: MainScreenViewModel,
  onGetLocation: () -> Unit,
  onOpenLocDetails: () -> Unit
) {
  val ta = vm.lang == "ta"
  val dash = vm.dashboardData
  val pendingCount = vm.offlineQueue.size

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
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
            Text("🚀 Update v${vm.appConfig.latestVersionName} Ready", fontWeight = FontWeight.ExtraBold, color = NelGoldInk, fontSize = 13.sp)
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
            Text(if (prog != null) "${prog}%" else "Install Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      StatusPill("Today: ${dash?.todayPoles ?: 0} | ₹${"%.2f".format(dash?.todayGift ?: 0.0)}", NelMint, NelGreen)
      StatusPill("Serial: ${vm.nextPoleSerial}", NelMint, NelGreen)
      if (pendingCount > 0) {
        Surface(
          onClick = { vm.syncOfflineQueue(false) },
          color = NelGoldBg,
          shape = RoundedCornerShape(999.dp)
        ) {
          Text(
            text = if (vm.isSyncing) "Syncing..." else "⏳ $pendingCount Sync",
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
        OsmPoleMapView(
          markers = vm.mapMarkers + pendingMarkers,
          myLat = vm.currentFix?.lat,
          myLng = vm.currentFix?.lng,
          modifier = Modifier
            .fillMaxWidth()
            .height(195.dp)
            .clip(RoundedCornerShape(14.dp))
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("🟢 Pole   🟡 Pending   🔵 Me", fontSize = 11.sp, color = NelMuted)
          TextButton(onClick = onOpenLocDetails) {
            Text("📊 Accuracy & Steps", fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Main 3-Click Card
    Card(
      colors = CardDefaults.cardColors(containerColor = Color.White),
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, NelLine)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
          onClick = onGetLocation,
          enabled = !vm.isLocating,
          colors = ButtonDefaults.buttonColors(containerColor = NelGoldBg, contentColor = NelInk),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(58.dp)
        ) {
          if (vm.isLocating) {
            CircularProgressIndicator(color = NelInk, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Getting Fast GPS...", fontWeight = FontWeight.Bold)
          } else {
            Text(
              text = if (ta) "📍 இடம் எடு (Get Current Location)" else "📍 Get Current Location",
              fontSize = 16.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }
        }

        Surface(
          color = Color(0xFFF5FAF6),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, NelLine)
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Detected Address", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelGreen)
              vm.currentFix?.let {
                Text("±${"%.1f".format(it.accuracyMeters)}m", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NelMuted)
              }
            }
            Text(
              text = vm.detectedAddress.ifBlank { "Tap \"Get Current Location\" above" },
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = NelInk
            )
          }
        }

        val dup = vm.duplicateMatch
        if (dup != null) {
          Surface(color = Color(0xFFFFF0EE), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFF2BFBA))) {
            Text(
              text = "🚫 Already Surveyed! (${dup.poleId} · ${dup.distanceMeters}m away). Re-survey blocked.",
              color = NelRed,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
          }
        } else if (vm.currentFix != null) {
          Surface(color = NelMint, shape = RoundedCornerShape(14.dp)) {
            Text(
              text = "✅ Location Verified — Select Pole Type & Submit",
              color = NelGreen,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
          }
        }

        Text(
          text = if (ta) "கம்பத்தின் வகையைத் தேர்வு செய்யவும்" else "Select Electric Pole Type",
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
                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                  PoleIconCanvas(pt, modifier = Modifier.fillMaxWidth().height(72.dp))
                  Spacer(Modifier.height(6.dp))
                  Text(if (ta) pt.ta else pt.en, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(if (ta) pt.en else pt.ta, fontSize = 11.sp, color = NelMuted, maxLines = 1)
                }
              }
            }
          }
        }

        Button(
          onClick = { vm.submitCurrentSurvey() },
          enabled = vm.currentFix != null && vm.selectedPoleType != null && vm.duplicateMatch == null && !vm.isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().height(58.dp)
        ) {
          if (vm.isSubmitting) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
          else Text(if (ta) "✓ சேமி (Submit Survey)" else "✓ Submit Survey", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}

/* ==================== SURVEYOR PAGE 2: DASHBOARD ==================== */

@Composable
private fun SurveyorDashboardPage(
  vm: MainScreenViewModel,
  onOpenSalary: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenNotifs: () -> Unit,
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
    // Salary Card
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column {
            Text("SALARY OVERVIEW / சம்பள விவரம்", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
            Text(vm.session?.name ?: "Surveyor", fontSize = 14.sp, color = NelMuted)
          }
          OutlinedButton(onClick = { vm.refreshSurveyorDashboard(false) }) { Text("↻ Refresh", fontSize = 12.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox("Monthly Salary", "₹${"%.0f".format(sal?.monthlySalary ?: 0.0)}", Modifier.weight(1f))
          StatBox("Paid / வழங்கியது", "₹${"%.0f".format(sal?.paidSalary ?: 0.0)}", Modifier.weight(1f), NelGreen)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox("Pending / நிலுவை", "₹${"%.0f".format(sal?.pendingSalary ?: 0.0)}", Modifier.weight(1f), NelGoldInk)
          StatBox("Total / Today Poles", "${d?.totalPoles ?: 0} / ${d?.todayPoles ?: 0}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(onClick = onOpenSalary, modifier = Modifier.weight(1f)) { Text("💰 Salary", fontSize = 12.sp) }
          OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) { Text("📜 History", fontSize = 12.sp) }
          OutlinedButton(onClick = onOpenNotifs, modifier = Modifier.weight(1f)) { Text("🔔 ${d?.unreadNotifications ?: 0}", fontSize = 12.sp) }
        }
      }
    }

    // Gift Wallet & Orders Card
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GIFT WALLET & ORDERS / பரிசு", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NelGreen)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox("Available Gift", "₹${"%.2f".format(wal?.availableBalance ?: 0.0)}", Modifier.weight(1f), NelGreen)
          StatBox("Reserved / Spent", "₹${"%.0f".format(wal?.reservedAmount ?: 0.0)} / ₹${"%.0f".format(wal?.spentAmount ?: 0.0)}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(onClick = { onOpenShoppingApp("https://www.amazon.in") }, modifier = Modifier.weight(1f)) { Text("Amazon", fontSize = 12.sp) }
          OutlinedButton(onClick = { onOpenShoppingApp("https://www.flipkart.com") }, modifier = Modifier.weight(1f)) { Text("Flipkart", fontSize = 12.sp) }
          OutlinedButton(onClick = { onOpenShoppingApp("https://www.meesho.com") }, modifier = Modifier.weight(1f)) { Text("Meesho", fontSize = 12.sp) }
        }
        Button(
          onClick = onOpenGiftReq,
          colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(54.dp)
        ) {
          Text("🎁 Request Gift Order", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        OutlinedButton(
          onClick = onOpenMyOrders,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
          Text("📦 My Gift Orders (${d?.orders?.size ?: 0})", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/* ==================== ADMIN 2-PAGE VIEWS ==================== */

@Composable
private fun AdminOverviewPage(
  vm: MainScreenViewModel,
  onOpenSalaryEdit: (AdminSurveyorSummary) -> Unit,
  onOpenNotify: () -> Unit,
  onOpenAppControl: () -> Unit,
  onOpenNotificationAccess: () -> Unit
) {
  val adm = vm.adminData
  val cfg = adm?.appConfig ?: vm.appConfig
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🛡 ADMIN OVERVIEW", fontWeight = FontWeight.ExtraBold, color = NelGreen)
            StatusPill(
              text = if (cfg.published) "LIVE v${cfg.latestVersionName}" else "PAUSED",
              bg = if (cfg.published) NelMint else Color(0xFFFFE4E4),
              fg = if (cfg.published) NelGreen else NelRed
            )
          }
          OutlinedButton(onClick = { vm.refreshAdminOverview() }) { Text("↻ Refresh", fontSize = 12.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          StatBox("Total / Today Poles", "${adm?.totalPoles ?: 0} / ${adm?.todayPoles ?: 0}", Modifier.weight(1f))
          StatBox("Pending Salary", "₹${"%.0f".format(adm?.pendingSalaryTotal ?: 0.0)}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(onClick = onOpenNotify, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.weight(1f)) {
            Text("📣 Notify", fontSize = 12.sp)
          }
          OutlinedButton(onClick = onOpenAppControl, modifier = Modifier.weight(1f)) {
            Text("⚙ Publish/APK", fontSize = 12.sp)
          }
          OutlinedButton(onClick = onOpenNotificationAccess, modifier = Modifier.weight(1f)) {
            Text("🔔 Auto-Track", fontSize = 12.sp)
          }
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      OsmPoleMapView(
        markers = adm?.markers ?: emptyList(),
        myLat = null,
        myLng = null,
        modifier = Modifier.fillMaxWidth().height(190.dp).padding(10.dp).clip(RoundedCornerShape(14.dp))
      )
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, NelLine)) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Surveyors & Salary", fontWeight = FontWeight.Bold)
        (adm?.surveyors ?: emptyList()).forEach { s ->
          Surface(color = NelBg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelLine)) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${s.name} (${s.poleCount} poles)", fontWeight = FontWeight.Bold)
                val deviceLine = listOfNotNull(
                  s.email.takeIf { it.isNotBlank() },
                  s.deviceModel.takeIf { it.isNotBlank() },
                  s.appVersion.takeIf { it.isNotBlank() }?.let { "v$it" }
                ).joinToString(" · ")
                if (deviceLine.isNotBlank()) {
                  Text("📱 $deviceLine", fontSize = 11.sp, color = NelGreen)
                }
                Text("Paid: ₹${"%.0f".format(s.paidSalary)} | Pending: ₹${"%.0f".format(s.pendingSalary)}", fontSize = 12.sp, color = NelMuted)
              }
              OutlinedButton(onClick = { onOpenSalaryEdit(s) }) { Text("Edit Salary", fontSize = 11.sp) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminGiftOrdersPage(
  vm: MainScreenViewModel,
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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text("🎁 Gift Order Requests (${orders.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
      OutlinedButton(onClick = { vm.adminPollGmail() }) { Text("✉ Sync Gmail", fontSize = 12.sp) }
    }
    if (orders.isEmpty()) {
      Text("No gift orders yet.", color = NelMuted)
    } else {
      orders.forEach { o ->
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, NelLine)) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("${o.surveyorName} · ${o.platform}", fontWeight = FontWeight.Bold)
              StatusPill(o.orderStatus, NelMint, NelGreen)
            }
            Text("${o.productName} (₹${"%.2f".format(o.reservedAmount)})", fontWeight = FontWeight.SemiBold)
            val fullAddr = "${o.receiverName}, ${o.receiverMobile}, ${o.deliveryAddress} - ${o.deliveryPincode}"
            Text("Deliver: $fullAddr", fontSize = 12.sp, color = NelMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(onClick = { onOpenLink(o.productUrl) }) { Text("↗ Link", fontSize = 12.sp) }
              OutlinedButton(onClick = { onCopyAddress(fullAddr) }) { Text("Copy Addr", fontSize = 12.sp) }
              Button(onClick = { onManageOrder(o) }, colors = ButtonDefaults.buttonColors(containerColor = NelGreen)) {
                Text("Update", fontSize = 12.sp)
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
  availBalance: Double,
  savedAddress: DeliveryAddressBook,
  initialUrl: String,
  defaultReceiver: String,
  defaultPhone: String,
  onDismiss: () -> Unit,
  onSubmit: (String, String, String, String, DeliveryAddressBook) -> Unit
) {
  var platform by remember { mutableStateOf(detectPlatform(initialUrl)) }
  var url by remember { mutableStateOf(initialUrl) }
  var productName by remember { mutableStateOf("") }
  var price by remember { mutableStateOf("") }
  var recName by remember { mutableStateOf(savedAddress.receiverName.ifBlank { defaultReceiver }) }
  var recMobile by remember { mutableStateOf(savedAddress.receiverMobile.ifBlank { defaultPhone }) }
  var address by remember { mutableStateOf(savedAddress.deliveryAddress) }
  var pincode by remember { mutableStateOf(savedAddress.deliveryPincode) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .padding(16.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text("🎁 Request Gift Order (Avail: ₹${"%.2f".format(availBalance)})", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Amazon", "Flipkart", "Meesho").forEach { p ->
          FilterChip(selected = platform == p, onClick = { platform = p }, label = { Text(p) })
        }
      }
      OutlinedTextField(value = url, onValueChange = { url = it; platform = detectPlatform(it) }, label = { Text("Product Link (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = productName, onValueChange = { productName = it }, label = { Text("Product Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Product Price (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      HorizontalDivider(color = NelLine)
      Text("Delivery Address (Not Pole Location)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
      OutlinedTextField(value = recName, onValueChange = { recName = it }, label = { Text("Receiver Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = recMobile, onValueChange = { recMobile = it.take(10) }, label = { Text("10-Digit Mobile") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Full Address") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = pincode, onValueChange = { pincode = it.take(6) }, label = { Text("6-Digit Pincode") }, singleLine = true, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = { onSubmit(platform, url, productName, price, DeliveryAddressBook(recName, recMobile, address, pincode)) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp)
      ) {
        Text("Submit Order Request →", fontWeight = FontWeight.Bold)
      }
      Spacer(Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MyOrdersBottomSheet(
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
      Text("📦 My Gift Orders & Tracking", fontWeight = FontWeight.Bold, fontSize = 18.sp)
      if (orders.isEmpty()) {
        Text("No gift orders placed yet.", color = NelMuted)
      } else {
        orders.forEach { o ->
          var showOtp by remember { mutableStateOf(false) }
          Card(colors = CardDefaults.cardColors(containerColor = NelBg), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, NelLine)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${o.platform} · ${o.productName}", fontWeight = FontWeight.Bold)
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
                      st.replace("_", " "),
                      color = if (i == idx) Color.White else NelInk,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
              Text("Status: ${o.orderStatus} · Source: ${o.statusSource}", fontSize = 12.sp, color = NelMuted)
              if (o.externalOrderId.isNotBlank()) Text("Order ID: ${o.externalOrderId}", fontSize = 12.sp)
              if (o.expectedDelivery.isNotBlank()) Text("Expected: ${o.expectedDelivery}", fontSize = 12.sp)
              if (o.deliveryOtpAvailable) {
                Surface(color = NelGoldBg, shape = RoundedCornerShape(10.dp)) {
                  Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text(if (showOtp) "🔐 Delivery OTP: ${o.deliveryOtp}" else "🔐 Delivery OTP Available", fontWeight = FontWeight.Bold, color = NelGoldInk)
                      TextButton(onClick = { showOtp = !showOtp }) { Text(if (showOtp) "Hide" else "View OTP") }
                    }
                    Text("Share only with delivery agent when receiving your gift.", fontSize = 11.sp, color = NelGoldInk)
                  }
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (o.trackingUrl.isNotBlank()) OutlinedButton(onClick = { onTrack(o.trackingUrl) }) { Text("↗ Track") }
                if (o.orderStatus == "REQUEST_RECEIVED" || o.orderStatus == "APPROVED") {
                  OutlinedButton(onClick = { onCancel(o) }) { Text("Cancel") }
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
  surveyor: AdminSurveyorSummary,
  onDismiss: () -> Unit,
  onSave: (String, String, String) -> Unit
) {
  var monthly by remember { mutableStateOf(surveyor.monthlySalary.toString()) }
  var paid by remember { mutableStateOf(surveyor.paidSalary.toString()) }
  var note by remember { mutableStateOf(surveyor.salaryNote) }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("💰 Update Salary — ${surveyor.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text("Monthly Salary (₹)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = paid, onValueChange = { paid = it }, label = { Text("Paid Salary (₹)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
      Button(onClick = { onSave(monthly, paid, note) }, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.fillMaxWidth()) {
        Text("Save & Notify Surveyor")
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminEditOrderSheet(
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
      Text("Manage ${order.giftRequestId}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("APPROVED", "ORDER_PLACED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED", "REJECTED").forEach { st ->
          FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.replace("_", " "), fontSize = 11.sp) })
        }
      }
      OutlinedTextField(value = extId, onValueChange = { extId = it }, label = { Text("External Order ID") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = paid, onValueChange = { paid = it }, label = { Text("Actual Paid (₹)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = eta, onValueChange = { eta = it }, label = { Text("Expected Delivery") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = trackUrl, onValueChange = { trackUrl = it }, label = { Text("Tracking URL") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = otp, onValueChange = { otp = it }, label = { Text("Delivery OTP (if available)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Remarks") }, modifier = Modifier.fillMaxWidth())
      Button(
        onClick = { onSave(status, extId, paid, eta, trackUrl, otp, remarks) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth()
      ) { Text("Save & Notify Surveyor") }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSendNoticeSheet(onDismiss: () -> Unit, onSend: (String, String, String) -> Unit) {
  var target by remember { mutableStateOf("ALL") }
  var title by remember { mutableStateOf("NelTech Update") }
  var msg by remember { mutableStateOf("") }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("📣 Send Notification", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target (ALL or Surveyor Name)") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
      Button(onClick = { onSend(target, title, msg) }, colors = ButtonDefaults.buttonColors(containerColor = NelGreen), modifier = Modifier.fillMaxWidth()) {
        Text("Send")
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminAppControlSheet(
  current: com.example.neltechpolesurvey.data.AppConfigInfo,
  onDismiss: () -> Unit,
  onSave: (Boolean, String, String, String, String, String, Boolean) -> Unit
) {
  var published by remember { mutableStateOf(current.published) }
  var unpublishMsg by remember { mutableStateOf(current.unpublishMsg.ifBlank { "App paused by Admin for maintenance." }) }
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
      Text("⚙ App Publish & APK Update Control", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = published, onClick = { published = true }, label = { Text("🟢 Published") })
        FilterChip(selected = !published, onClick = { published = false }, label = { Text("⏸ Unpublished") })
      }
      OutlinedTextField(value = unpublishMsg, onValueChange = { unpublishMsg = it }, label = { Text("Pause Message") }, modifier = Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = verCode, onValueChange = { verCode = it }, label = { Text("Version Code") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = verName, onValueChange = { verName = it }, label = { Text("Version Name") }, modifier = Modifier.weight(1f))
      }
      OutlinedTextField(value = apkUrl, onValueChange = { apkUrl = it }, label = { Text("Drive Share Link / Direct APK URL") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Update Notes") }, modifier = Modifier.fillMaxWidth())
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = sendPush, onClick = { sendPush = !sendPush }, label = { Text(if (sendPush) "🔔 Send Update Notification: ON" else "🔔 Send Notification: OFF") })
      }
      Button(
        onClick = { onSave(published, unpublishMsg, verCode, verName, apkUrl, notes, sendPush) },
        colors = ButtonDefaults.buttonColors(containerColor = NelGreen),
        modifier = Modifier.fillMaxWidth()
      ) {
        Text("Save App Control Settings")
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

/* ==================== MAP, POLE CANVAS & UI HELPERS ==================== */

@Composable
private fun OsmPoleMapView(
  markers: List<MapPoleMarker>,
  myLat: Double?,
  myLng: Double?,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        controller.setZoom(16.0)
        controller.setCenter(GeoPoint(myLat ?: 11.1271, myLng ?: 78.6569))
      }
    },
    update = { map ->
      map.overlays.clear()
      val greenIcon = rememberPinDrawable(context, 0xFF26734D.toInt())
      val yellowIcon = rememberPinDrawable(context, 0xFFE2A900.toInt())
      val blueIcon = rememberPinDrawable(context, 0xFF1D70B8.toInt())

      markers.forEach { m ->
        val mk = Marker(map).apply {
          position = GeoPoint(m.lat, m.lng)
          title = "${m.poleId} (${m.poleType})"
          icon = if (m.isPendingOffline) yellowIcon else greenIcon
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        map.overlays.add(mk)
      }

      if (myLat != null && myLng != null) {
        val me = Marker(map).apply {
          position = GeoPoint(myLat, myLng)
          title = "My Location"
          icon = blueIcon
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        map.overlays.add(me)
        map.controller.animateTo(GeoPoint(myLat, myLng))
      }
      map.invalidate()
    }
  )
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
private fun PoleIconCanvas(type: PoleType, modifier: Modifier = Modifier) {
  val bg = when (type) {
    PoleType.CONCRETE -> Color(0xFFE5F4E9)
    PoleType.TRANSFORMER -> Color(0xFFFFF1BD)
    PoleType.WOODEN -> Color(0xFFF4EFE4)
    PoleType.STREETLIGHT -> Color(0xFFE6EFF4)
  }
  Canvas(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(bg)) {
    val w = size.width
    val h = size.height
    drawRect(Color.Black.copy(alpha = 0.08f), topLeft = Offset(0f, h * 0.8f), size = Size(w, h * 0.2f))
    when (type) {
      PoleType.CONCRETE -> {
        drawRoundRect(Color(0xFF8C9A93), Offset(w * 0.45f, h * 0.14f), Size(w * 0.1f, h * 0.7f), CornerRadius(6f))
        drawLine(Color(0xFF455A64), Offset(w * 0.28f, h * 0.26f), Offset(w * 0.72f, h * 0.26f), strokeWidth = 6f, cap = StrokeCap.Round)
        drawCircle(NelGreen, 6f, Offset(w * 0.34f, h * 0.23f))
        drawCircle(NelGreen, 6f, Offset(w * 0.66f, h * 0.23f))
      }
      PoleType.TRANSFORMER -> {
        drawRect(Color(0xFF75857D), Offset(w * 0.32f, h * 0.14f), Size(w * 0.07f, h * 0.7f))
        drawRect(Color(0xFF75857D), Offset(w * 0.61f, h * 0.14f), Size(w * 0.07f, h * 0.7f))
        drawRoundRect(Color(0xFF3E6352), Offset(w * 0.39f, h * 0.24f), Size(w * 0.22f, h * 0.28f), CornerRadius(8f))
      }
      PoleType.WOODEN -> {
        drawRoundRect(Color(0xFF8D6E63), Offset(w * 0.44f, h * 0.14f), Size(w * 0.12f, h * 0.7f), CornerRadius(10f))
        drawLine(Color(0xFF5D4037), Offset(w * 0.3f, h * 0.26f), Offset(w * 0.7f, h * 0.26f), strokeWidth = 6f, cap = StrokeCap.Round)
      }
      PoleType.STREETLIGHT -> {
        drawRoundRect(Color(0xFF607D8B), Offset(w * 0.42f, h * 0.18f), Size(w * 0.08f, h * 0.66f), CornerRadius(6f))
        val p = Path().apply {
          moveTo(w * 0.46f, h * 0.2f)
          quadraticTo(w * 0.62f, h * 0.1f, w * 0.74f, h * 0.24f)
        }
        drawPath(p, Color(0xFF37474F), style = Stroke(width = 6f, cap = StrokeCap.Round))
        drawCircle(Color(0xFFFFD54F), 10f, Offset(w * 0.74f, h * 0.26f))
      }
    }
  }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = NelInk) {
  Surface(modifier = modifier, color = NelBg, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, NelLine)) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(label, fontSize = 11.sp, color = NelMuted, fontWeight = FontWeight.Bold)
      Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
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

private fun copyToClipboard(context: Context, text: String) {
  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  cm?.setPrimaryClip(ClipData.newPlainText("Address", text))
}
