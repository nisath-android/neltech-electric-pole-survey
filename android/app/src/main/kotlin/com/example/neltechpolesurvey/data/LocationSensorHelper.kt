package com.example.neltechpolesurvey.data

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.result.IntentSenderRequest
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class StepSensorSnapshot(
  val totalSteps: Int = 0,
  val hasStepSensor: Boolean = false,
  val sensorSource: String = "Accelerometer",
  val isMoving: Boolean = false
)

data class FastLocationFix(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Float,
  val isMock: Boolean,
  val isCachedPreview: Boolean = false,
  val altitudeMeters: Double? = null,
  val provider: String = "fused",
  val sampleCount: Int = 1,
  val satellitesUsed: Int? = null,
  val dualFrequencyDetected: Boolean? = null,
  val speedMps: Float = 0f,
  val locationAgeMs: Long = 0L,
  val locationQuality: String = HybridLocationMath.classifyQuality(accuracyMeters),
  val captureDurationMs: Long = 0L,
  val hybridUsed: Boolean = false,
  val isMoving: Boolean = false
)

/**
 * Pure-Kotlin Hybrid Accuracy math: Kalman fusion, outlier rejection,
 * inverse-variance weighted averaging, and threshold classification.
 */
object HybridLocationMath {
  fun classifyQuality(accuracyMeters: Float): String = when {
    accuracyMeters <= 3.0f -> "EXCELLENT"
    accuracyMeters <= 5.0f -> "GOOD"
    accuracyMeters <= 10.0f -> "ACCEPTABLE"
    accuracyMeters <= 20.0f -> "POOR"
    else -> "VERY_POOR"
  }

  fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371000.0
    val dLat = (lat2 - lat1) * PI / 180.0
    val dLng = (lng2 - lng1) * PI / 180.0
    val a = sin(dLat / 2) * sin(dLat / 2) +
      cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLng / 2) * sin(dLng / 2)
    return 2.0 * r * atan2(sqrt(a), sqrt(1.0 - a))
  }
}

data class KalmanFilteredResult(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Float,
  val sampleCount: Int
)

/**
 * 2D position Kalman filter + outlier rejection + inverse-variance sample accumulator.
 */
class KalmanLocationFilter(private val qMetersPerSec: Float = 1.5f) {
  private var variance = -1.0
  private var lat = 0.0
  private var lng = 0.0
  private var lastTimeMs = 0L
  private var bestAccuracy = Float.MAX_VALUE
  private var sumW = 0.0
  private var sumWLat = 0.0
  private var sumWLng = 0.0
  private var count = 0

  fun reset() {
    variance = -1.0
    lat = 0.0
    lng = 0.0
    lastTimeMs = 0L
    bestAccuracy = Float.MAX_VALUE
    sumW = 0.0
    sumWLat = 0.0
    sumWLng = 0.0
    count = 0
  }

  fun process(
    sampleLat: Double,
    sampleLng: Double,
    accuracyMeters: Float,
    timestampMs: Long,
    isMoving: Boolean = false
  ): Boolean {
    if (!sampleLat.isFinite() || !sampleLng.isFinite()) return false
    val acc = (if (accuracyMeters.isFinite()) accuracyMeters else 50.0f).coerceAtLeast(1.0f)
    if (count >= 1) {
      // Reject clear outliers when stationary or orders of magnitude worse than best fix
      if (count >= 2 && acc > bestAccuracy * 3.0f && acc > 25.0f) return false
      val dist = HybridLocationMath.haversineMeters(lat, lng, sampleLat, sampleLng)
      val maxJump = max(35.0, (bestAccuracy + acc) * 2.5)
      if (!isMoving && count >= 2 && dist > maxJump && acc > bestAccuracy * 1.5f) {
        return false
      }
    }

    if (acc < bestAccuracy) bestAccuracy = acc

    if (variance < 0.0) {
      lat = sampleLat
      lng = sampleLng
      variance = (acc * acc).toDouble()
      lastTimeMs = timestampMs
    } else {
      val dtMs = (timestampMs - lastTimeMs).coerceAtLeast(0L)
      if (dtMs > 0L) {
        val processSpeed = if (isMoving) qMetersPerSec * 2.0f else qMetersPerSec * 0.6f
        variance += (dtMs / 1000.0) * processSpeed * processSpeed
        lastTimeMs = timestampMs
      }
      val measVar = (acc * acc).toDouble()
      val k = variance / (variance + measVar)
      lat += k * (sampleLat - lat)
      lng += k * (sampleLng - lng)
      variance *= (1.0 - k)
    }

    val w = 1.0 / (acc.toDouble() * acc.toDouble())
    sumW += w
    sumWLat += w * sampleLat
    sumWLng += w * sampleLng
    count += 1
    return true
  }

  fun currentResult(): KalmanFilteredResult? {
    if (count == 0 || sumW <= 0.0) return null
    val wLat = sumWLat / sumW
    val wLng = sumWLng / sumW
    // Blend Kalman state with weighted centroid for stability against early bias
    val fusedLat = (lat + wLat) / 2.0
    val fusedLng = (lng + wLng) / 2.0
    val estAcc = sqrt(variance.coerceAtLeast(1.0)).toFloat().coerceAtMost(bestAccuracy)
    return KalmanFilteredResult(
      lat = fusedLat,
      lng = fusedLng,
      accuracyMeters = max(1.0f, (estAcc + bestAccuracy) / 2.0f),
      sampleCount = count
    )
  }
}

class StepSensorTracker(context: Context) : SensorEventListener {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
  private val stepDetectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
  private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  private var baseCounter: Float? = null
  private var detectedSteps = 0
  private var accelSteps = 0
  private var lastAccelPeakMs = 0L
  private var lastMotionMs = 0L

  fun start() {
    val sm = sensorManager ?: return
    if (stepCounterSensor != null) sm.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_NORMAL)
    else if (stepDetectorSensor != null) sm.registerListener(this, stepDetectorSensor, SensorManager.SENSOR_DELAY_NORMAL)
    if (accelSensor != null) sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
  }

  fun stop() {
    sensorManager?.unregisterListener(this)
  }

  fun snapshot(): StepSensorSnapshot {
    val moving = (System.currentTimeMillis() - lastMotionMs) <= 2500L
    return when {
      stepCounterSensor != null -> StepSensorSnapshot(detectedSteps, true, "Hardware Step Counter", moving)
      stepDetectorSensor != null -> StepSensorSnapshot(detectedSteps, true, "Hardware Step Detector", moving)
      accelSensor != null -> StepSensorSnapshot(accelSteps, false, "Accelerometer Fallback", moving)
      else -> StepSensorSnapshot(0, false, "Unavailable", false)
    }
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null) return
    val now = System.currentTimeMillis()
    when (event.sensor.type) {
      Sensor.TYPE_STEP_COUNTER -> {
        val v = event.values.firstOrNull() ?: return
        val base = baseCounter ?: v.also { baseCounter = it }
        val next = (v - base).toInt().coerceAtLeast(0)
        if (next > detectedSteps) lastMotionMs = now
        detectedSteps = next
      }
      Sensor.TYPE_STEP_DETECTOR -> {
        detectedSteps += 1
        lastMotionMs = now
      }
      Sensor.TYPE_ACCELEROMETER -> {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val mag = sqrt(x * x + y * y + z * z)
        if (kotlin.math.abs(mag - 9.81f) > 1.35f) {
          lastMotionMs = now
        }
        if (mag > 12.6f && now - lastAccelPeakMs > 380L) {
          accelSteps += 1
          lastAccelPeakMs = now
          lastMotionMs = now
        }
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

object FastLocationFetcher {
  fun isLocationEnabled(context: Context): Boolean {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return LocationManagerCompat.isLocationEnabled(lm)
  }

  fun ensureLocationEnabled(
    activity: Activity,
    onEnabled: () -> Unit,
    onResolutionRequired: (IntentSenderRequest) -> Unit,
    onSettingsFallback: () -> Unit
  ) {
    if (isLocationEnabled(activity)) {
      onEnabled()
      return
    }
    val locReq = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L).build()
    val settingsReq = LocationSettingsRequest.Builder()
      .addLocationRequest(locReq)
      .setAlwaysShow(true)
      .build()
    LocationServices.getSettingsClient(activity)
      .checkLocationSettings(settingsReq)
      .addOnSuccessListener { onEnabled() }
      .addOnFailureListener { ex ->
        if (ex is ResolvableApiException) {
          runCatching {
            onResolutionRequired(IntentSenderRequest.Builder(ex.resolution).build())
          }.onFailure { onSettingsFallback() }
        } else {
          onSettingsFallback()
        }
      }
  }

  fun fetchLocation(
    context: Context,
    hybridEnabled: Boolean,
    isMoving: Boolean = false,
    onPreviewFix: (FastLocationFix) -> Unit,
    onFinalFix: (FastLocationFix) -> Unit,
    onError: (String) -> Unit
  ) {
    if (hybridEnabled) {
      fetchHybridLocation(context, isMoving, onPreviewFix, onFinalFix, onError)
    } else {
      fetchFastLocation(context, onPreviewFix, onFinalFix, onError)
    }
  }

  @SuppressLint("MissingPermission")
  fun fetchHybridLocation(
    context: Context,
    isMoving: Boolean = false,
    onPreviewFix: (FastLocationFix) -> Unit,
    onFinalFix: (FastLocationFix) -> Unit,
    onError: (String) -> Unit
  ) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
      onError("Location service unavailable")
      return
    }
    val gpsOn = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    val netOn = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    if (!gpsOn && !netOn && !isLocationEnabled(context)) {
      onError("Please turn ON GPS / Location")
      return
    }

    val startedAt = System.currentTimeMillis()
    val cached = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
      .filter { startedAt - it.time <= 60_000L && it.accuracy <= 60f }
      .minByOrNull { it.accuracy }

    if (cached != null) {
      onPreviewFix(toFix(cached, isCachedPreview = true, hybridUsed = true, isMoving = isMoving))
    }

    var settled = false
    val handler = android.os.Handler(Looper.getMainLooper())
    val filter = KalmanLocationFilter()
    var lastRawLoc: Location? = null
    var satellitesUsed: Int? = null
    var dualFrequency: Boolean? = null
    val listeners = mutableListOf<LocationListener>()
    var fusedCallback: LocationCallback? = null
    val fused = LocationServices.getFusedLocationProviderClient(context)

    var gnssCallback: Any? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      val cb = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
          var used = 0
          var dual = false
          for (i in 0 until status.satelliteCount) {
            if (status.usedInFix(i)) used++
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
              val freqMhz = status.getCarrierFrequencyHz(i) / 1_000_000f
              // L5 / E5a / B2a second civilian band ~ 1164 - 1230 MHz
              if (freqMhz in 1160f..1235f) dual = true
            }
          }
          satellitesUsed = used
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            dualFrequency = dual
          }
        }
      }
      gnssCallback = cb
      runCatching { lm.registerGnssStatusCallback(cb, handler) }
    }

    fun cleanup() {
      listeners.forEach { runCatching { lm.removeUpdates(it) } }
      fusedCallback?.let { runCatching { fused.removeLocationUpdates(it) } }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        (gnssCallback as? GnssStatus.Callback)?.let { runCatching { lm.unregisterGnssStatusCallback(it) } }
      }
    }

    fun settleNow() {
      if (settled) return
      settled = true
      cleanup()
      val duration = System.currentTimeMillis() - startedAt
      val filtered = filter.currentResult()
      val ref = lastRawLoc ?: cached
      if (filtered != null && ref != null) {
        val age = (System.currentTimeMillis() - ref.time).coerceAtLeast(0L)
        onFinalFix(
          FastLocationFix(
            lat = filtered.lat,
            lng = filtered.lng,
            accuracyMeters = filtered.accuracyMeters,
            isMock = isLocationMock(ref),
            isCachedPreview = false,
            altitudeMeters = if (ref.hasAltitude()) ref.altitude else null,
            provider = "hybrid_kalman",
            sampleCount = filtered.sampleCount,
            satellitesUsed = satellitesUsed,
            dualFrequencyDetected = dualFrequency,
            speedMps = if (ref.hasSpeed()) ref.speed else 0f,
            locationAgeMs = age,
            locationQuality = HybridLocationMath.classifyQuality(filtered.accuracyMeters),
            captureDurationMs = duration,
            hybridUsed = true,
            isMoving = isMoving
          )
        )
      } else if (cached != null) {
        onFinalFix(
          toFix(
            cached,
            isCachedPreview = false,
            hybridUsed = true,
            isMoving = isMoving,
            satellitesUsed = satellitesUsed,
            dualFrequencyDetected = dualFrequency,
            captureDurationMs = duration
          )
        )
      } else {
        onError("Unable to get GPS signal. Step outside & try again.")
      }
    }

    val timeoutRunnable = Runnable { settleNow() }
    handler.postDelayed(timeoutRunnable, 4500L)

    fun ingestSample(loc: Location) {
      if (settled) return
      val ageMs = System.currentTimeMillis() - loc.time
      if (ageMs > 15_000L && lastRawLoc != null) return
      val accepted = filter.process(loc.latitude, loc.longitude, loc.accuracy, System.currentTimeMillis(), isMoving)
      if (!accepted) return
      if (lastRawLoc == null || loc.accuracy <= (lastRawLoc?.accuracy ?: Float.MAX_VALUE) || ageMs < 3000L) {
        lastRawLoc = loc
      }
      val cur = filter.currentResult() ?: return
      onPreviewFix(
        FastLocationFix(
          lat = cur.lat,
          lng = cur.lng,
          accuracyMeters = cur.accuracyMeters,
          isMock = isLocationMock(loc),
          isCachedPreview = true,
          altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
          provider = "hybrid_kalman",
          sampleCount = cur.sampleCount,
          satellitesUsed = satellitesUsed,
          dualFrequencyDetected = dualFrequency,
          speedMps = if (loc.hasSpeed()) loc.speed else 0f,
          locationAgeMs = ageMs.coerceAtLeast(0L),
          locationQuality = HybridLocationMath.classifyQuality(cur.accuracyMeters),
          captureDurationMs = System.currentTimeMillis() - startedAt,
          hybridUsed = true,
          isMoving = isMoving
        )
      )
      // Lock cleanly after 3–5 fresh samples
      val enoughSamples = (cur.sampleCount >= 3 && cur.accuracyMeters <= 5.0f && !isMoving) || cur.sampleCount >= 5
      if (enoughSamples) {
        handler.removeCallbacks(timeoutRunnable)
        settleNow()
      }
    }

    val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 850L)
      .setMinUpdateIntervalMillis(500L)
      .setMaxUpdates(6)
      .build()
    val cb = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        result.locations.forEach { ingestSample(it) }
      }
    }
    fusedCallback = cb
    runCatching { fused.requestLocationUpdates(req, cb, Looper.getMainLooper()) }

    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
      if (!lm.isProviderEnabled(provider)) return@forEach
      val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { ingestSample(location) }
        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
      }
      listeners.add(listener)
      runCatching { lm.requestLocationUpdates(provider, 700L, 0f, listener, Looper.getMainLooper()) }
    }
  }

  @SuppressLint("MissingPermission")
  fun fetchFastLocation(
    context: Context,
    onPreviewFix: (FastLocationFix) -> Unit,
    onFinalFix: (FastLocationFix) -> Unit,
    onError: (String) -> Unit
  ) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
      onError("Location service unavailable")
      return
    }

    val gpsOn = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    val netOn = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    if (!gpsOn && !netOn && !isLocationEnabled(context)) {
      onError("Please turn ON GPS / Location")
      return
    }

    val startedAt = System.currentTimeMillis()
    val candidates = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
      .filter { startedAt - it.time <= 60_000L && it.accuracy <= 60f }
      .minByOrNull { it.accuracy }

    if (candidates != null) {
      onPreviewFix(toFix(candidates, isCachedPreview = true, hybridUsed = false))
    }

    var settled = false
    val handler = android.os.Handler(Looper.getMainLooper())
    var bestFresh: Location? = null
    val listeners = mutableListOf<LocationListener>()
    val cts = CancellationTokenSource()

    fun finishWith(loc: Location?) {
      if (settled) return
      settled = true
      runCatching { cts.cancel() }
      listeners.forEach { runCatching { lm.removeUpdates(it) } }
      val dur = System.currentTimeMillis() - startedAt
      if (loc != null) {
        onFinalFix(toFix(loc, isCachedPreview = false, hybridUsed = false, captureDurationMs = dur))
      } else if (candidates != null) {
        onFinalFix(toFix(candidates, isCachedPreview = false, hybridUsed = false, captureDurationMs = dur))
      } else {
        onError("Unable to get GPS signal. Step outside & try again.")
      }
    }

    val timeoutRunnable = Runnable { finishWith(bestFresh) }
    handler.postDelayed(timeoutRunnable, 6500L)

    runCatching {
      val fused = LocationServices.getFusedLocationProviderClient(context)
      fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
        .addOnSuccessListener { loc ->
          if (loc != null) {
            if (bestFresh == null || loc.accuracy < (bestFresh?.accuracy ?: Float.MAX_VALUE)) {
              bestFresh = loc
            }
            if (loc.accuracy <= 25f) {
              handler.removeCallbacks(timeoutRunnable)
              finishWith(loc)
            }
          }
        }
    }

    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
      if (!lm.isProviderEnabled(provider)) return@forEach
      val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
          if (bestFresh == null || location.accuracy < (bestFresh?.accuracy ?: Float.MAX_VALUE)) {
            bestFresh = location
          }
          if (provider == LocationManager.GPS_PROVIDER && location.accuracy <= 25f) {
            handler.removeCallbacks(timeoutRunnable)
            finishWith(location)
          } else if (bestFresh != null && !gpsOn) {
            handler.removeCallbacks(timeoutRunnable)
            finishWith(location)
          }
        }
        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
      }
      listeners.add(listener)
      runCatching {
        lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
      }
    }
  }

  fun interface RapidStreamHandle {
    fun stop()
  }

  /**
   * Continuous 1-second GPS + Kalman stream for Rapid Survey mode.
   */
  @SuppressLint("MissingPermission")
  fun startRapid1SecStream(
    context: Context,
    hybridEnabled: Boolean,
    isMovingProvider: () -> Boolean,
    onTickFix: (FastLocationFix) -> Unit,
    onError: (String) -> Unit
  ): RapidStreamHandle {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null || !isLocationEnabled(context)) {
      onError("Please turn ON GPS / Location")
      return RapidStreamHandle {}
    }
    val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
      context,
      android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
      context,
      android.Manifest.permission.ACCESS_COARSE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) {
      onError("Please allow Location permission")
      return RapidStreamHandle {}
    }

    val handler = android.os.Handler(Looper.getMainLooper())
    val filter = KalmanLocationFilter()
    val fused = LocationServices.getFusedLocationProviderClient(context)
    var satellitesUsed: Int? = null
    var dualFrequency: Boolean? = null
    val listeners = mutableListOf<LocationListener>()
    var active = true

    var gnssCallback: Any? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      val cb = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
          var used = 0
          var dual = false
          for (i in 0 until status.satelliteCount) {
            if (status.usedInFix(i)) used++
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
              val freqMhz = status.getCarrierFrequencyHz(i) / 1_000_000f
              if (freqMhz in 1160f..1235f) dual = true
            }
          }
          satellitesUsed = used
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) dualFrequency = dual
        }
      }
      gnssCallback = cb
      runCatching { lm.registerGnssStatusCallback(cb, handler) }
    }

    fun emitLoc(loc: Location) {
      if (!active) return
      val speed = if (loc.hasSpeed()) loc.speed else 0f
      val moving = isMovingProvider() || speed >= 1.2f
      val fix = if (hybridEnabled && !moving && speed < 1.2f) {
        val accepted = filter.process(loc.latitude, loc.longitude, loc.accuracy, System.currentTimeMillis(), false)
        val res = filter.currentResult()
        if (!accepted || res == null) {
          toFix(loc, isCachedPreview = false, hybridUsed = true, isMoving = false, satellitesUsed = satellitesUsed, dualFrequencyDetected = dualFrequency, captureDurationMs = 500L)
        } else {
          FastLocationFix(
            lat = res.lat,
            lng = res.lng,
            accuracyMeters = res.accuracyMeters,
            isMock = isLocationMock(loc),
            isCachedPreview = false,
            altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
            provider = "hybrid_kalman_1s",
            sampleCount = res.sampleCount,
            satellitesUsed = satellitesUsed,
            dualFrequencyDetected = dualFrequency,
            speedMps = speed,
            locationAgeMs = (System.currentTimeMillis() - loc.time).coerceAtLeast(0L),
            locationQuality = HybridLocationMath.classifyQuality(res.accuracyMeters),
            captureDurationMs = 500L,
            hybridUsed = true,
            isMoving = false
          )
        }
      } else {
        // When moving / riding two-wheeler, reset stationary Kalman centroid so coordinates never lag behind
        filter.reset()
        toFix(loc, isCachedPreview = false, hybridUsed = hybridEnabled, isMoving = moving, satellitesUsed = satellitesUsed, dualFrequencyDetected = dualFrequency, captureDurationMs = 500L)
      }
      onTickFix(fix)
    }

    val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
      .setMinUpdateIntervalMillis(300L)
      .build()
    val fusedCb = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        result.lastLocation?.let { emitLoc(it) }
      }
    }
    runCatching { fused.requestLocationUpdates(req, fusedCb, Looper.getMainLooper()) }

    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
      if (!lm.isProviderEnabled(provider)) return@forEach
      val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { emitLoc(location) }
        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
      }
      listeners.add(listener)
      runCatching { lm.requestLocationUpdates(provider, 500L, 0f, listener, Looper.getMainLooper()) }
    }

    // Immediate cached preview if fresh
    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
      .minByOrNull { it.accuracy }
      ?.let { emitLoc(it) }

    return RapidStreamHandle {
      active = false
      runCatching { fused.removeLocationUpdates(fusedCb) }
      listeners.forEach { runCatching { lm.removeUpdates(it) } }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        (gnssCallback as? GnssStatus.Callback)?.let { runCatching { lm.unregisterGnssStatusCallback(it) } }
      }
    }
  }

  private fun isLocationMock(loc: Location): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    loc.isMock
  } else {
    @Suppress("DEPRECATION")
    loc.isFromMockProvider
  }

  private fun toFix(
    loc: Location,
    isCachedPreview: Boolean,
    hybridUsed: Boolean = false,
    isMoving: Boolean = false,
    satellitesUsed: Int? = null,
    dualFrequencyDetected: Boolean? = null,
    captureDurationMs: Long = 0L
  ): FastLocationFix {
    val age = (System.currentTimeMillis() - loc.time).coerceAtLeast(0L)
    return FastLocationFix(
      lat = loc.latitude,
      lng = loc.longitude,
      accuracyMeters = loc.accuracy,
      isMock = isLocationMock(loc),
      isCachedPreview = isCachedPreview,
      altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
      provider = if (hybridUsed) "hybrid_kalman" else (loc.provider ?: "fused"),
      sampleCount = 1,
      satellitesUsed = satellitesUsed,
      dualFrequencyDetected = dualFrequencyDetected,
      speedMps = if (loc.hasSpeed()) loc.speed else 0f,
      locationAgeMs = age,
      locationQuality = HybridLocationMath.classifyQuality(loc.accuracy),
      captureDurationMs = captureDurationMs,
      hybridUsed = hybridUsed,
      isMoving = isMoving
    )
  }
}
