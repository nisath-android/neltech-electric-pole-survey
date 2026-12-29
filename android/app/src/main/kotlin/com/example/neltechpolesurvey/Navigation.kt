package com.example.neltechpolesurvey

import androidx.compose.runtime.Composable
import com.example.neltechpolesurvey.ui.main.MainScreen

@Composable
fun MainNavigation(
  sharedProductText: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
  triggerAppUpdate: Boolean = false,
  onAppUpdateTriggered: () -> Unit = {},
  openTabFromNotif: String? = null,
  onNotifTabConsumed: () -> Unit = {},
  rapidCaptureTriggerTick: Int = 0,
  onRapidVolumeTriggerActiveChanged: (Boolean) -> Unit = {}
) {
  MainScreen(
    sharedProductText = sharedProductText,
    onSharedLinkConsumed = onSharedLinkConsumed,
    triggerAppUpdate = triggerAppUpdate,
    onAppUpdateTriggered = onAppUpdateTriggered,
    openTabFromNotif = openTabFromNotif,
    onNotifTabConsumed = onNotifTabConsumed,
    rapidCaptureTriggerTick = rapidCaptureTriggerTick,
    onRapidVolumeTriggerActiveChanged = onRapidVolumeTriggerActiveChanged
  )
}
