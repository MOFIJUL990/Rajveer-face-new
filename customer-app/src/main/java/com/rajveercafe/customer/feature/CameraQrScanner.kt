package com.rajveercafe.customer.feature

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rajveercafe.core.firebase.ValidatedTableResult
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.CardamomTint
import com.rajveercafe.core.ui.theme.SaffronGold

/**
 * Dine-in table verification sheet combining a live CameraX preview (runtime CAMERA permission)
 * with an always-available manual QR token fallback verified strictly server-side.
 */
@Composable
fun TableQrVerificationPanel(
  verifiedTable: ValidatedTableResult?,
  initialCode: String,
  busy: Boolean,
  isOnline: Boolean,
  onVerifyToken: (String) -> Unit,
  onClearTable: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var manualCode by remember(initialCode) { mutableStateOf(initialCode) }
  var showCamera by remember { mutableStateOf(false) }
  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasCameraPermission = granted
    if (granted) showCamera = true
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(
      1.dp,
      if (verifiedTable != null) CardamomSage.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (verifiedTable != null) Icons.Rounded.CheckCircle else Icons.Rounded.QrCodeScanner,
          contentDescription = null,
          tint = if (verifiedTable != null) CardamomSage else SaffronGold,
          modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (verifiedTable != null) {
              "Table ${verifiedTable.tableNumber} Verified"
            } else {
              "Verify Dine-In Table QR"
            },
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = if (verifiedTable != null) {
              "Version v${verifiedTable.tokenVersion} · Token verified on backend"
            } else {
              "Scan the rotating QR code on your table or enter the table token below."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (verifiedTable != null) {
        Surface(
          color = CardamomTint,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "${verifiedTable.label.ifBlank { "Dining Area" }} · Table ${verifiedTable.tableNumber}",
              style = MaterialTheme.typography.labelLarge,
              color = Color(0xFF13301E),
            )
            OutlinedButton(
              onClick = onClearTable,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Change")
            }
          }
        }
      } else {
        if (showCamera && hasCameraPermission) {
          CameraPreviewFrame(
            modifier = Modifier
              .fillMaxWidth()
              .height(210.dp)
              .clip(RoundedCornerShape(16.dp))
          )
          Text(
            text = "Point camera at the Rajveer Cafe table QR card. If your device has no barcode decoder active, copy the printed token below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = {
              if (hasCameraPermission) {
                showCamera = !showCamera
              } else {
                permissionLauncher.launch(Manifest.permission.CAMERA)
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("open_qr_camera_button"),
          ) {
            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(if (showCamera) "Hide Camera" else "Camera Scan")
          }
        }

        OutlinedTextField(
          value = manualCode,
          onValueChange = { manualCode = it },
          label = { Text("Table QR token (RAJVEER:...)") },
          placeholder = { Text("RAJVEER:tableId:1:token") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_table_token_input"),
        )

        PrimaryCafeButton(
          text = if (isOnline) "Verify Table Token" else "Internet Required to Verify",
          enabled = isOnline && manualCode.isNotBlank(),
          loading = busy,
          onClick = { onVerifyToken(manualCode) },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("verify_table_token_button"),
        )
      }
    }
  }
}

@Composable
private fun CameraPreviewFrame(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember {
    PreviewView(context).apply {
      scaleType = PreviewView.ScaleType.FILL_CENTER
    }
  }

  DisposableEffect(lifecycleOwner) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val executor = ContextCompat.getMainExecutor(context)
    cameraProviderFuture.addListener({
      runCatching {
        val provider = cameraProviderFuture.get()
        val preview = Preview.Builder().build().also {
          it.surfaceProvider = previewView.surfaceProvider
        }
        provider.unbindAll()
        provider.bindToLifecycle(
          lifecycleOwner,
          CameraSelector.DEFAULT_BACK_CAMERA,
          preview,
        )
      }
    }, executor)

    onDispose {
      runCatching {
        cameraProviderFuture.get().unbindAll()
      }
    }
  }

  Box(modifier = modifier.background(Color.Black)) {
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    Box(
      modifier = Modifier
        .size(148.dp)
        .align(Alignment.Center)
        .border(2.5.dp, SaffronGold, RoundedCornerShape(18.dp))
    )
  }
}
