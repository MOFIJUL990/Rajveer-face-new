package com.rajveercafe.customer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rajveercafe.customer.feature.RajveerCustomerAppRoot

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val databaseId = runCatching {
      val id = resources.getIdentifier("firestore_database_id", "string", packageName)
      if (id != 0) getString(id) else ""
    }.getOrDefault("")
    val webClientId = runCatching {
      val id = resources.getIdentifier("default_web_client_id", "string", packageName)
      if (id != 0) getString(id) else ""
    }.getOrDefault("")
    setContent {
      RajveerCustomerAppRoot(
        databaseId = databaseId,
        webClientId = webClientId,
      )
    }
  }
}
