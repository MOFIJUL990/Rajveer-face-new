package com.rajveercafe.core.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.functions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage

sealed interface FirebaseInitStatus {
  data class Ready(val app: FirebaseApp) : FirebaseInitStatus
  data class MissingConfig(
    val packageName: String,
    val missingResources: List<String>,
    val detailMessage: String,
  ) : FirebaseInitStatus
}

/**
 * Single DI entry point ensuring Firestore ALWAYS binds to the provisioned named database ID
 * (never parameterless FirebaseFirestore.getInstance()).
 *
 * Call [checkFirebaseAvailability] before constructing this class so apps missing
 * google-services.json surface an actionable configuration error instead of crashing
 * with IllegalStateException("Default FirebaseApp is not initialized").
 */
class FirebaseClientProvider(
  context: Context,
  val databaseId: String,
  functionsRegion: String = "asia-south1",
) {
  init {
    val status = checkFirebaseAvailability(context, databaseId)
    require(status is FirebaseInitStatus.Ready) {
      val missing = (status as FirebaseInitStatus.MissingConfig)
      missing.detailMessage
    }
  }

  val auth: FirebaseAuth = Firebase.auth

  val firestore: FirebaseFirestore = run {
    require(databaseId.isNotBlank()) {
      "firestore_database_id must be provided from R.string.firestore_database_id"
    }
    FirebaseFirestore.getInstance(databaseId).also { db ->
      runCatching {
        db.firestoreSettings = FirebaseFirestoreSettings.Builder()
          .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
          .build()
      }
    }
  }

  val functions: FirebaseFunctions = Firebase.functions(functionsRegion)
  val storage: FirebaseStorage = Firebase.storage

  companion object {
    private const val TAG = "FirebaseClientProvider"

    val REQUIRED_FIREBASE_STRING_RESOURCES = listOf(
      "google_app_id",
      "google_api_key",
      "project_id",
    )

    /**
     * Checks whether google-services.json resources are baked into this APK and whether
     * FirebaseApp can be initialized safely without crashing the process.
     */
    fun checkFirebaseAvailability(
      context: Context,
      databaseId: String,
    ): FirebaseInitStatus {
      val appContext = context.applicationContext ?: context
      val pkg = appContext.packageName
      val res = appContext.resources

      val missingResources = REQUIRED_FIREBASE_STRING_RESOURCES.filter { key ->
        val resId = res.getIdentifier(key, "string", pkg)
        if (resId == 0) {
          true
        } else {
          runCatching { res.getString(resId).isBlank() }.getOrDefault(true)
        }
      }.toMutableList()

      if (databaseId.isBlank()) {
        missingResources += "firestore_database_id"
      }

      if (missingResources.isNotEmpty()) {
        val msg = "Firebase configuration missing for package '$pkg'. Missing string resources: " +
          missingResources.joinToString(", ")
        Log.e(TAG, msg)
        return FirebaseInitStatus.MissingConfig(
          packageName = pkg,
          missingResources = missingResources,
          detailMessage = msg,
        )
      }

      val app = runCatching {
        FirebaseApp.getApps(appContext).firstOrNull() ?: FirebaseApp.initializeApp(appContext)
      }.onFailure { err ->
        Log.e(TAG, "FirebaseApp.initializeApp failed for package '$pkg'", err)
      }.getOrNull()

      return if (app != null) {
        FirebaseInitStatus.Ready(app)
      } else {
        val msg = "FirebaseApp failed to initialize for package '$pkg' despite resource keys being present. " +
          "Verify google-services.json matches applicationId '$pkg'."
        Log.e(TAG, msg)
        FirebaseInitStatus.MissingConfig(
          packageName = pkg,
          missingResources = listOf("FirebaseOptions (google-services.json)"),
          detailMessage = msg,
        )
      }
    }

    const val COLLECTION_USERS = "users"
    const val COLLECTION_ADMINS = "admins"
    const val COLLECTION_STAFF = "staff"
    const val COLLECTION_CATEGORIES = "categories"
    const val COLLECTION_PRODUCTS = "products"
    const val COLLECTION_BANNERS = "banners"
    const val COLLECTION_TABLES = "tables"
    const val COLLECTION_COUPONS = "coupons"
    const val COLLECTION_ORDERS = "orders"
    const val COLLECTION_PAYMENTS = "payments"
    const val COLLECTION_NOTIFICATIONS = "notifications"
    const val COLLECTION_SETTINGS = "settings"
    const val DOC_TAX_SETTINGS = "tax"
    const val COLLECTION_AUDIT_LOGS = "audit_logs"
  }
}
