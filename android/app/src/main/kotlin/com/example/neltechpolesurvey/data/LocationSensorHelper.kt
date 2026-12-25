package com.example.neltechpolesurvey.data

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import kotlin.math.sqrt

data class StepSensorSnapshot(
  val totalSteps: Int = 0,
  val hasStepSensor: Boolean = false,
  val sensorSource: String = "Accelerometer"
)

data class FastLocationFix(
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Float,
  val isMock: Boolean,
  val isCachedPreview: Boolean = false
)

class StepSensorTracker(context: Context) : SensorEventListener {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val stepCounterSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
  private val stepDetectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
  private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  private var baseCounter: Float? = null
  private var detectedSteps = 0
  private var accelSteps = 0
  private var lastAccelPeakMs = 0L

  fun start() {
    val sm = sensorManager ?: return
    when {
      stepCounterSensor != null -> sm.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_NORMAL)
      stepDetectorSensor != null -> sm.registerListener(this, stepDetectorSensor, SensorManager.SENSOR_DELAY_NORMAL)
      accelSensor != null -> sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
    }
  }

  fun stop() {
    sensorManager?.unregisterListener(this)
  }

  fun snapshot(): StepSensorSnapshot {
    return when {
      stepCounterSensor != null -> StepSensorSnapshot(detectedSteps, true, "Hardware Step Counter")
      stepDetectorSensor != null -> StepSensorSnapshot(detectedSteps, true, "Hardware Step Detector")
      accelSensor != null -> StepSensorSnapshot(accelSteps, false, "Accelerometer Fallback")
      else -> StepSensorSnapshot(0, false, "Unavailable")
    }
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null) return
    when (event.sensor.type) {
      Sensor.TYPE_STEP_COUNTER -> {
        val v = event.values.firstOrNull() ?: return
        val base = baseCounter ?: v.also { baseCounter = it }
        detectedSteps = (v - base).toInt().coerceAtLeast(0)
      }
      Sensor.TYPE_STEP_DETECTOR -> {
        detectedSteps += 1
      }
      Sensor.TYPE_ACCELEROMETER -> {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val mag = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()
        if (mag > 12.6f && now - lastAccelPeakMs > 380L) {
          accelSteps += 1
          lastAccelPeakMs = now
        }
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

object FastLocationFetcher {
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
    if (!gpsOn && !netOn) {
      onError("Please turn ON GPS / Location")
      return
    }

    // 1. Instant cached preview (<60s old) for immediate <1s response
    val now = System.currentTimeMillis()
    val candidates = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
      .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
      .filter { now - it.time <= 60_000L && it.accuracy <= 60f }
      .minByOrNull { it.accuracy }

    if (candidates != null) {
      onPreviewFix(toFix(candidates, isCachedPreview = true))
    }

    // 2. Concurrent fresh fix across GPS + Network (auto stops after best fix or 6.5s timeout)
    var settled = false
    val handler = android.os.Handler(Looper.getMainLooper())
    var bestFresh: Location? = null
    val listeners = mutableListOf<LocationListener>()

    fun finishWith(loc: Location?) {
      if (settled) return
      settled = true
      listeners.forEach { runCatching { lm.removeUpdates(it) } }
      if (loc != null) {
        onFinalFix(toFix(loc, isCachedPreview = false))
      } else if (candidates != null) {
        onFinalFix(toFix(candidates, isCachedPreview = false))
      } else {
        onError("Unable to get GPS signal. Step outside & try again.")
      }
    }

    val timeoutRunnable = Runnable { finishWith(bestFresh) }
    handler.postDelayed(timeoutRunnable, 6500L)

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

  private fun toFix(loc: Location, isCachedPreview: Boolean): FastLocationFix {
    val mock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      loc.isMock
    } else {
      @Suppress("DEPRECATION")
      loc.isFromMockProvider
    }
    return FastLocationFix(
      lat = loc.latitude,
      lng = loc.longitude,
      accuracyMeters = loc.accuracy,
      isMock = mock,
      isCachedPreview = isCachedPreview
    )
  }
}
