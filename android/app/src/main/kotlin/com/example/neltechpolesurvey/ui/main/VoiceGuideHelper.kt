package com.example.neltechpolesurvey.ui.main

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight on-device Tamil & English voice guidance helper for non-technical & elderly surveyors.
 */
class VoiceGuideHelper(context: Context) : TextToSpeech.OnInitListener {
  private var tts: TextToSpeech? = runCatching { TextToSpeech(context.applicationContext, this) }.getOrNull()
  private var ready = false
  private var pendingText: Pair<String, String>? = null

  override fun onInit(status: Int) {
    if (status == TextToSpeech.SUCCESS) {
      ready = true
      pendingText?.let { (text, lang) ->
        speak(text, lang)
        pendingText = null
      }
    }
  }

  fun speak(text: String, lang: String) {
    val engine = tts ?: return
    if (!ready) {
      pendingText = text to lang
      return
    }
    runCatching {
      val locale = if (lang == "ta") Locale("ta", "IN") else Locale.ENGLISH
      val res = engine.setLanguage(locale)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        engine.setLanguage(Locale.getDefault())
      }
      engine.setSpeechRate(0.92f)
      engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "neltech_voice")
    }
  }

  fun shutdown() {
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
  }
}
