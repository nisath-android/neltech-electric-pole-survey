package com.example.neltechpolesurvey.ui.main

import com.example.neltechpolesurvey.data.ApkUpdater
import com.example.neltechpolesurvey.data.HybridLocationMath
import com.example.neltechpolesurvey.data.KalmanLocationFilter
import com.example.neltechpolesurvey.data.QrCodeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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

  @Test
  fun hybridQualityThresholds_classifyAccurately() {
    assertEquals("EXCELLENT", HybridLocationMath.classifyQuality(2.5f))
    assertEquals("GOOD", HybridLocationMath.classifyQuality(4.8f))
    assertEquals("ACCEPTABLE", HybridLocationMath.classifyQuality(8.5f))
    assertEquals("POOR", HybridLocationMath.classifyQuality(16.0f))
    assertEquals("VERY_POOR", HybridLocationMath.classifyQuality(28.0f))
  }

  @Test
  fun kalmanFilter_rejectsStationaryOutlierAndFusesSamples() {
    val filter = KalmanLocationFilter()
    assertTrue(filter.process(11.108520, 77.341060, 4.0f, 1000L, isMoving = false))
    assertTrue(filter.process(11.108526, 77.341066, 3.5f, 2000L, isMoving = false))
    // Sudden 2km wild outlier with poor 50m accuracy must be rejected while stationary
    assertFalse(filter.process(11.128000, 77.359000, 50.0f, 3000L, isMoving = false))
    assertTrue(filter.process(11.108522, 77.341064, 3.0f, 4000L, isMoving = false))

    val fused = filter.currentResult()
    assertNotNull(fused)
    assertEquals(3, fused!!.sampleCount)
    assertTrue(fused.accuracyMeters <= 4.0f)
    assertTrue(HybridLocationMath.haversineMeters(11.108523, 77.341063, fused.lat, fused.lng) < 5.0)
  }

  @Test
  fun qrPayloadParser_extractsJsonAndDistanceFormatting() {
    val parsedJson = QrCodeHelper.parseQrPayload("""{"pole":"ecpo-144","code5":"15670","lat":11.073114,"lng":77.334782}""")
    assertNotNull(parsedJson)
    assertEquals("ecpo-144", parsedJson!!.poleId)
    assertEquals("15670", parsedJson.fiveDigitCode)
    assertEquals(11.073114, parsedJson.lat, 0.00001)
    val parsedUrl = QrCodeHelper.parseQrPayload(
      "https://neltech-electric-pole-survey.neltech2021.workers.dev/?qr=1&pole=ecpo-145&code=54321&lat=11.073114&lng=77.334782"
    )
    assertNotNull(parsedUrl)
    assertEquals("ecpo-145", parsedUrl!!.poleId)
    assertEquals("54321", parsedUrl.fiveDigitCode)
    assertEquals(77.334782, parsedUrl.lng, 0.00001)
    assertEquals("25.5 m", QrCodeHelper.formatDistance(25.5, isTamil = false))
    assertEquals("1.50 km", QrCodeHelper.formatDistance(1500.0, isTamil = false))
  }
}
