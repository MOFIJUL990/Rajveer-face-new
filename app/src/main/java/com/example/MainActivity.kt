package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rajveercafe.admin.feature.RajveerAdminAppRoot
import com.rajveercafe.core.ui.theme.SaffronTint
import com.rajveercafe.customer.feature.RajveerCustomerAppRoot

private enum class PreviewAppMode { CUSTOMER, ADMIN }

/**
 * Previewable host entry point inside the multi-module repository so the Streaming Emulator
 * can inspect BOTH standalone apps (Customer and Admin) without modifying their independent APKs.
 */
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val databaseId = getString(R.string.firestore_database_id)
    val webClientId = getString(R.string.default_web_client_id)

    setContent {
      var mode by rememberSaveable { mutableStateOf(PreviewAppMode.CUSTOMER) }
      val switchChip: @Composable () -> Unit = {
        Surface(
          onClick = {
            mode = if (mode == PreviewAppMode.CUSTOMER) PreviewAppMode.ADMIN else PreviewAppMode.CUSTOMER
          },
          color = SaffronTint,
          shape = RoundedCornerShape(50),
          modifier = Modifier
            .statusBarsPadding()
            .padding(end = 8.dp, top = 4.dp)
            .testTag("preview_mode_switcher"),
        ) {
          Text(
            text = if (mode == PreviewAppMode.CUSTOMER) "Admin View" else "Customer View",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      when (mode) {
        PreviewAppMode.CUSTOMER -> RajveerCustomerAppRoot(
          databaseId = databaseId,
          webClientId = webClientId,
          topOverlaySlot = switchChip,
        )
        PreviewAppMode.ADMIN -> RajveerAdminAppRoot(
          databaseId = databaseId,
          webClientId = webClientId,
          topOverlaySlot = switchChip,
        )
      }
    }
  }
}
