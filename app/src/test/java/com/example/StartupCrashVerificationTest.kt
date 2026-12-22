package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.rajveercafe.core.common.TableTokenValidator
import com.rajveercafe.core.firebase.FirebaseClientProvider
import com.rajveercafe.core.firebase.FirebaseInitStatus
import java.io.PrintWriter
import java.io.StringWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCrashVerificationTest {

  @Test
  fun `reproduce default FirebaseApp uninitialized crash stack trace`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirebaseApp.getApps(context).forEach { it.delete() }

    var caught: Throwable? = null
    try {
      Firebase.auth
    } catch (t: Throwable) {
      caught = t
    }

    assertTrue(
      "Expected IllegalStateException when FirebaseApp is not initialized, got: $caught",
      caught is IllegalStateException,
    )
    assertTrue(
      "Expected 'Default FirebaseApp is not initialized' message, got: ${caught?.message}",
      caught?.message.orEmpty().contains("Default FirebaseApp is not initialized"),
    )

    val sw = StringWriter()
    caught?.printStackTrace(PrintWriter(sw))
    println("=== REPRODUCED_LAUNCH_CRASH_STACK_TRACE_START ===")
    println(sw.toString().trim())
    println("=== REPRODUCED_LAUNCH_CRASH_STACK_TRACE_END ===")
  }

  @Test
  fun `checkFirebaseAvailability reports exact missing keys without crashing`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    val fakePkgContext = object : ContextWrapper(base) {
      override fun getApplicationContext(): Context = this
      override fun getPackageName(): String = "com.rajveercafe.customer.missing_test"
      override fun getResources(): Resources = base.resources
    }

    val status = FirebaseClientProvider.checkFirebaseAvailability(
      context = fakePkgContext,
      databaseId = "",
    )

    assertTrue("Expected MissingConfig when Firebase keys and databaseId are missing", status is FirebaseInitStatus.MissingConfig)
    val missing = status as FirebaseInitStatus.MissingConfig
    assertEquals("com.rajveercafe.customer.missing_test", missing.packageName)
    assertTrue(missing.missingResources.contains("google_app_id"))
    assertTrue(missing.missingResources.contains("google_api_key"))
    assertTrue(missing.missingResources.contains("project_id"))
    assertTrue(missing.missingResources.contains("firestore_database_id"))
    assertFalse(missing.detailMessage.isBlank())
  }

  @Test
  fun `TableTokenValidator generates URL-safe unpadded token without java util Base64`() {
    val token = TableTokenValidator.generateRawToken(18)
    assertEquals(24, token.length)
    assertTrue("Expected URL-safe unpadded base64 token, got: $token", Regex("^[A-Za-z0-9\\-_]+$").matches(token))
  }
}
