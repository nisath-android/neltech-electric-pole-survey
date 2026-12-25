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

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    extractSharedLink(intent)
    enableEdgeToEdge()
    setContent {
      NelTechPoleSurveyTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(
            sharedProductText = sharedProductText.value,
            onSharedLinkConsumed = { sharedProductText.value = null }
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    extractSharedLink(intent)
  }

  private fun extractSharedLink(intent: Intent?) {
    if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
      val txt = intent.getStringExtra(Intent.EXTRA_TEXT)
      if (!txt.isNullOrBlank()) sharedProductText.value = txt
    }
  }
}
