package com.example.neltechpolesurvey.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.neltechpolesurvey.data.SurveyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * NelTech Smart Gift Tracking Engine (Phase 2 — Android Notification Listener)
 *
 * Captures order/delivery status notifications ONLY from Amazon, Flipkart, and Meesho
 * when Admin Mode is logged in on this device. Ignores personal and OTP messages.
 */
class GiftNotificationListenerService : NotificationListenerService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val shoppingPackages = setOf(
    "in.amazon.mshop.android.shopping",
    "com.flipkart.android",
    "com.meesho.supply",
    "com.google.android.gm"
  )

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val pkg = sbn.packageName?.lowercase().orEmpty()
    if (!shoppingPackages.contains(pkg)) return

    val extras = sbn.notification?.extras ?: return
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
      ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
    if (title.isBlank() && text.isBlank()) return

    val combined = "$title $text"
    // For Gmail app notifications, only process Amazon/Flipkart/Meesho order updates
    if (pkg == "com.google.android.gm" &&
      !Regex("amazon|flipkart|meesho", RegexOption.IGNORE_CASE).containsMatchIn(combined)
    ) {
      return
    }
    // Never forward sensitive payment/login OTP messages
    if (Regex("(?:login|payment|bank|upi|card)\\s+otp", RegexOption.IGNORE_CASE).containsMatchIn(combined)) {
      return
    }

    val repo = SurveyRepository(applicationContext)
    val session = repo.getSession()
    if (session?.role != "ADMIN" || session.adminPin.isBlank()) return

    scope.launch {
      runCatching {
        repo.sendNotificationEvent(
          adminPin = session.adminPin,
          packageName = sbn.packageName,
          title = title,
          text = text
        )
      }
    }
  }
}
