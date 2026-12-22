package com.rajveercafe.core.firebase

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class CafeMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    Log.i("CafeFCM", "New FCM token registered (length=${token.length})")
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)
    ensureNotificationChannels(this)
    val title = message.notification?.title ?: message.data["title"] ?: "Rajveer Cafe"
    val body = message.notification?.body ?: message.data["body"] ?: "Your order status has changed."
    val channelId = message.data["channelId"] ?: CHANNEL_ORDERS

    val notification = NotificationCompat.Builder(this, channelId)
      .setSmallIcon(android.R.drawable.ic_dialog_info)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .build()

    runCatching {
      NotificationManagerCompat.from(this)
        .notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notification)
    }.onFailure {
      Log.w("CafeFCM", "Notification skipped (permission not granted): ${it.message}")
    }
  }

  companion object {
    const val CHANNEL_ORDERS = "rajveer_orders"
    const val CHANNEL_OFFERS = "rajveer_offers"

    fun ensureNotificationChannels(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
          NotificationChannel(
            CHANNEL_ORDERS,
            "Order Updates",
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = "Live updates when your order is accepted, preparing, ready, or cancelled."
          }
        )
        manager.createNotificationChannel(
          NotificationChannel(
            CHANNEL_OFFERS,
            "Cafe Offers & Announcements",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Seasonal brews, coupons, and Rajveer Cafe announcements."
          }
        )
      }
    }
  }
}
