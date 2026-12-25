package com.example.neltechpolesurvey

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.example.neltechpolesurvey.ui.theme.NelTechPoleSurveyTheme

class MainActivity : ComponentActivity() {
  private val sharedProductText = mutableStateOf<String?>(null)
  private val triggerUpdateFromNotif = mutableStateOf(false)
  private val openTabFromNotif = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    extractIntentExtras(intent)
    enableEdgeToEdge()
    setContent {
      NelTechPoleSurveyTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(
            sharedProductText = sharedProductText.value,
            onSharedLinkConsumed = { sharedProductText.value = null },
            triggerAppUpdate = triggerUpdateFromNotif.value,
            onAppUpdateTriggered = { triggerUpdateFromNotif.value = false },
            openTabFromNotif = openTabFromNotif.value,
            onNotifTabConsumed = { openTabFromNotif.value = null }
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    extractIntentExtras(intent)
  }

  private fun extractIntentExtras(intent: Intent?) {
    if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val txt = intent.getStringExtra(Intent.EXTRA_TEXT)
      if (!txt.isNullOrBlank()) sharedProductText.value = txt
    }
    if (intent?.getBooleanExtra(EXTRA_TRIGGER_UPDATE, false) == true) {
      triggerUpdateFromNotif.value = true
    }
    val tab = intent?.getStringExtra(EXTRA_OPEN_TAB)
    if (!tab.isNullOrBlank()) {
      openTabFromNotif.value = tab
    }
  }

  companion object {
    const val EXTRA_TRIGGER_UPDATE = "trigger_update"
    const val EXTRA_OPEN_TAB = "open_tab"
  }
}
