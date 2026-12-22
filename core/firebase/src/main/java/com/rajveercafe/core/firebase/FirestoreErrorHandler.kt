package com.rajveercafe.core.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

/**
 * Structured JSON logger required for all Firestore failures.
 * Never exposes raw debug JSON directly to users.
 */
fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
    ?: causes.firstOrNull { it !is CancellationException }
    ?: exception

  val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
  val providerInfoList = currentUser?.providerData?.map { provider ->
    JSONObject().apply {
      put("providerId", provider.providerId)
      put("email", provider.email)
    }
  } ?: emptyList()

  val authInfoJson = JSONObject().apply {
    put("userId", currentUser?.uid)
    put("email", currentUser?.email)
    put("emailVerified", currentUser?.isEmailVerified)
    put("tenantId", currentUser?.tenantId)
    put("providerInfo", JSONArray(providerInfoList))
  }

  val errorInfoJson = JSONObject().apply {
    put("error", rootError.message ?: rootError.toString())
    put("operationType", operationType.value)
    put("path", path)
    put("authInfo", authInfoJson)
  }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  return jsonString
}

/**
 * Extracts the underlying FirebaseFirestoreException when snapshots() wraps errors in CancellationException.
 */
fun Throwable.unwrapFirestoreError(): FirebaseFirestoreException? =
  generateSequence(this) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>()
    .firstOrNull()

fun Throwable.userFriendlyMessage(fallback: String = "Unable to complete request. Check connection and try again."): String {
  val firestore = unwrapFirestoreError()
  val msg = (firestore ?: this).message.orEmpty()
  return when {
    msg.contains("Quota exceeded", ignoreCase = true) ->
      "Daily Firestore quota reached. Please try again tomorrow or upgrade your Firebase plan."
    msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
      "You do not have permission for this action."
    msg.contains("UNAVAILABLE", ignoreCase = true) || msg.contains("offline", ignoreCase = true) ->
      "You appear to be offline. Drafts are saved locally; reconnect to sync with the server."
    msg.contains("EMAIL_UNVERIFIED", ignoreCase = true) ->
      "Please verify your email address before ordering."
    msg.contains("PHONE_UNVERIFIED", ignoreCase = true) ->
      "Please verify and link your mobile number via OTP before ordering."
    msg.contains("CONFLICT_REFRESH_REQUIRED", ignoreCase = true) ->
      "This order was updated by another device. Refreshing latest state."
    msg.contains("TOKEN_EXPIRED", ignoreCase = true) ->
      "This table QR code has expired. Ask staff for the refreshed QR code."
    msg.contains("TOKEN_ROTATED", ignoreCase = true) ->
      "This table QR code was rotated. Please scan the latest QR on your table."
    msg.contains("ALREADY_PAID", ignoreCase = true) ->
      "Counter payment has already been confirmed for this order."
    msg.contains("NOT_FOUND", ignoreCase = true) ->
      "Cloud service endpoint is not deployed yet. Complete Firebase Console setup in docs/FIREBASE_SETUP.md."
    msg.isNotBlank() -> msg
    else -> fallback
  }
}
