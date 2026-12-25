package com.example.neltechpolesurvey.ui.main

import com.example.neltechpolesurvey.data.ApkUpdater
import org.junit.Assert.assertEquals
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun normalizeDriveFileViewLink_extractsDirectDownload() {
    val input = "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
    val expected = "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQrStUvWxYz&export=download&confirm=t"
    assertEquals(expected, ApkUpdater.normalizeDownloadUrl(input))
  }

  @Test
  fun normalizeDriveOpenIdLink_extractsDirectDownload() {
    val input = "https://drive.google.com/open?id=98765_AbC-xYz"
    val expected = "https://drive.usercontent.google.com/download?id=98765_AbC-xYz&export=download&confirm=t"
    assertEquals(expected, ApkUpdater.normalizeDownloadUrl(input))
  }

  @Test
  fun normalizeDirectApkUrl_preservesUrl() {
    val input = "https://github.com/nisath-android/neltech-electric-pole-survey/releases/latest/download/app-debug.apk"
    assertEquals(input, ApkUpdater.normalizeDownloadUrl("  $input  "))
  }
}
