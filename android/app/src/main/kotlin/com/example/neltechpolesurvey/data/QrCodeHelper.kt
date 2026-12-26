package com.example.neltechpolesurvey.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import kotlin.math.roundToInt

data class ParsedPoleQr(
  val poleId: String,
  val fiveDigitCode: String,
  val lat: Double,
  val lng: Double,
  val rawText: String
)

object QrCodeHelper {
  private const val WEB_SCAN_BASE = "https://neltech-electric-pole-survey.neltech2021.workers.dev/"

  fun buildQrContent(poleId: String, fiveDigitCode: String, lat: Double, lng: Double): String {
    val p = URLEncoder.encode(poleId, "UTF-8")
    val c = URLEncoder.encode(fiveDigitCode, "UTF-8")
    return "${WEB_SCAN_BASE}?qr=1&pole=$p&code=$c&lat=${"%.6f".format(lat)}&lng=${"%.6f".format(lng)}"
  }

  /**
   * Generates a crisp high-contrast PNG Bitmap containing the QR matrix plus
   * Pole ID, unique 5-digit code, and Lat/Lng printed directly below the code.
   */
  fun generateLabeledQrBitmap(
    poleId: String,
    fiveDigitCode: String,
    lat: Double,
    lng: Double
  ): Bitmap {
    val content = buildQrContent(poleId, fiveDigitCode, lat, lng)
    val qrSize = 520
    val hints = mapOf(
      EncodeHintType.MARGIN to 2,
      EncodeHintType.CHARACTER_SET to "UTF-8"
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, qrSize, qrSize, hints)

    val width = 600
    val height = 740
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)

    // Header band
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#206B49") }
    canvas.drawRect(0f, 0f, width.toFloat(), 88f, headerPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 30f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText("EPO SURVEY · $poleId", width / 2f, 56f, titlePaint)

    // QR modules
    val qrBmp = Bitmap.createBitmap(qrSize, qrSize, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(qrSize * qrSize)
    for (y in 0 until qrSize) {
      val offset = y * qrSize
      for (x in 0 until qrSize) {
        pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
      }
    }
    qrBmp.setPixels(pixels, 0, qrSize, 0, 0, qrSize, qrSize)
    canvas.drawBitmap(qrBmp, ((width - qrSize) / 2f), 96f, null)

    // Footer details: 5-digit code + coordinates
    val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#183024")
      textSize = 34f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText("ID: $fiveDigitCode", width / 2f, 658f, codePaint)

    val coordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#54675D")
      textSize = 22f
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText("${"%.6f".format(lat)}, ${"%.6f".format(lng)}", width / 2f, 700f, coordPaint)

    return bmp
  }

  fun bitmapToPngBase64(bmp: Bitmap): String {
    val baos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
    return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
  }

  fun decodeQrFromBitmap(bmp: Bitmap): String? {
    val scaled = if (bmp.width > 1400 || bmp.height > 1400) {
      val ratio = 1400f / maxOf(bmp.width, bmp.height)
      Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).roundToInt(), (bmp.height * ratio).roundToInt(), true)
    } else bmp
    val w = scaled.width
    val h = scaled.height
    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    val source = RGBLuminanceSource(w, h, pixels)
    val binary = BinaryBitmap(HybridBinarizer(source))
    val hints = mapOf(DecodeHintType.TRY_HARDER to true)
    return runCatching { MultiFormatReader().decode(binary, hints).text }.getOrNull()
  }

  /**
   * Parses QR contents from:
   * 1) URL query params (?qr=1&pole=ecpo-144&code=15670&lat=11.0731&lng=77.3347)
   * 2) JSON ({"pole":"...","code5":"...","lat":...,"lng":...})
   * 3) geo:lat,lng or labeled lines (POLE: ..., CODE: ..., LAT: ..., LNG: ...)
   */
  fun parseQrPayload(raw: String): ParsedPoleQr? {
    val text = raw.trim()
    if (text.isBlank()) return null

    // 1. URL query format (pure Kotlin + Android Uri compatible)
    if (text.contains("lat=", ignoreCase = true) && text.contains("lng=", ignoreCase = true)) {
      val lat = extractQueryParam(text, "lat")?.toDoubleOrNull()
        ?: runCatching { Uri.parse(text).getQueryParameter("lat")?.toDoubleOrNull() }.getOrNull()
      val lng = extractQueryParam(text, "lng")?.toDoubleOrNull()
        ?: runCatching { Uri.parse(text).getQueryParameter("lng")?.toDoubleOrNull() }.getOrNull()
      if (lat != null && lng != null) {
        val pole = extractQueryParam(text, "pole")
          ?: runCatching { Uri.parse(text).getQueryParameter("pole") }.getOrNull()
        val code = extractQueryParam(text, "code")
          ?: runCatching { Uri.parse(text).getQueryParameter("code") }.getOrNull()
        return ParsedPoleQr(
          poleId = pole.orEmpty().ifBlank { "Pole" },
          fiveDigitCode = code.orEmpty(),
          lat = lat,
          lng = lng,
          rawText = text
        )
      }
    }

    // 2. JSON format (regex + JSONObject fallback)
    if (text.startsWith("{")) {
      val rLat = Regex("\"lat\"\\s*:\\s*\"?(-?\\d{1,2}\\.\\d+)\"?", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
      val rLng = Regex("\"lng\"\\s*:\\s*\"?(-?\\d{1,3}\\.\\d+)\"?", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
      if (rLat != null && rLng != null) {
        val rPole = Regex("\"pole(?:Id)?\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)
        val rCode = Regex("\"code5?\"\\s*:\\s*\"?(\\d{5})\"?", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)
        return ParsedPoleQr(
          poleId = rPole.orEmpty().ifBlank { "Pole" },
          fiveDigitCode = rCode.orEmpty(),
          lat = rLat,
          lng = rLng,
          rawText = text
        )
      }
      runCatching {
        val j = JSONObject(text)
        val lat = j.optDouble("lat", Double.NaN)
        val lng = j.optDouble("lng", Double.NaN)
        if (!lat.isNaN() && !lng.isNaN()) {
          return ParsedPoleQr(
            poleId = j.optString("pole", j.optString("poleId", "Pole")),
            fiveDigitCode = j.optString("code5", j.optString("code", "")),
            lat = lat,
            lng = lng,
            rawText = text
          )
        }
      }
    }

    // 3. geo:lat,lng or labeled lines fallback
    val latLngMatch = Regex("(-?\\d{1,2}\\.\\d{4,})[,\\s]+(-?\\d{1,3}\\.\\d{4,})").find(text)
    if (latLngMatch != null) {
      val lat = latLngMatch.groupValues[1].toDoubleOrNull()
      val lng = latLngMatch.groupValues[2].toDoubleOrNull()
      if (lat != null && lng != null) {
        val poleMatch = Regex("ecpo-\\d+", RegexOption.IGNORE_CASE).find(text)
        val codeMatch = Regex("\\b\\d{5}\\b").find(text)
        return ParsedPoleQr(
          poleId = poleMatch?.value ?: "Pole",
          fiveDigitCode = codeMatch?.value.orEmpty(),
          lat = lat,
          lng = lng,
          rawText = text
        )
      }
    }
    return null
  }

  private fun extractQueryParam(url: String, key: String): String? {
    val qIdx = url.indexOf('?')
    val query = if (qIdx >= 0) url.substring(qIdx + 1) else url
    for (part in query.split('&')) {
      val eq = part.indexOf('=')
      if (eq > 0 && part.substring(0, eq).equals(key, ignoreCase = true)) {
        return java.net.URLDecoder.decode(part.substring(eq + 1), "UTF-8")
      }
    }
    return null
  }

  fun formatDistance(meters: Double, isTamil: Boolean): String {
    return if (meters >= 1000.0) {
      val km = meters / 1000.0
      if (isTamil) "${"%.2f".format(km)} கி.மீ" else "${"%.2f".format(km)} km"
    } else {
      if (isTamil) "${"%.1f".format(meters)} மீட்டர்" else "${"%.1f".format(meters)} m"
    }
  }
}
