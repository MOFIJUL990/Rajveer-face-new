package com.rajveercafe.admin.feature

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.ui.R
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.theme.EspressoPrimary
import com.rajveercafe.core.ui.theme.SaffronGold
import kotlinx.coroutines.launch

/**
 * Dedicated Admin sign-in screen (NO public admin registration).
 * Access is granted exclusively through server-verified Owner/Manager/Staff roles.
 */
@Composable
fun AdminAuthScreen(
  authManager: AuthManager,
  webClientId: String,
  onAuthenticated: (AuthSnapshot) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }

  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var loading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_hero_cafe),
      contentDescription = "Rajveer Cafe counter",
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .fillMaxWidth()
        .height(150.dp)
        .clip(RoundedCornerShape(22.dp)),
    )

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = SaffronGold, modifier = Modifier.size(30.dp))
      Column {
        Text("Rajveer Cafe Admin", style = MaterialTheme.typography.headlineLarge)
        Text("Authorized staff sign-in only · No public registration", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }

    OutlinedButton(
      onClick = {
        loading = true
        errorMessage = null
        authManager.onGoogleSignInClicked(
          context = context,
          credentialManager = credentialManager,
          webClientId = webClientId,
          scope = scope,
          onSuccess = {
            loading = false
            onAuthenticated(it)
          },
          onError = {
            loading = false
            errorMessage = it
          },
          onCancelled = { loading = false },
        )
      },
      enabled = !loading,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.2.dp, EspressoPrimary.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .testTag("admin_google_sign_in_button"),
    ) {
      Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(10.dp))
      Text("Sign in with Google")
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(modifier = Modifier.weight(1f))
      Text("  OR AUTHORIZED EMAIL  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      HorizontalDivider(modifier = Modifier.weight(1f))
    }

    OutlinedTextField(
      value = email,
      onValueChange = { email = it },
      label = { Text("Staff Email") },
      leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    OutlinedTextField(
      value = password,
      onValueChange = { password = it },
      label = { Text("Password") },
      leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
      trailingIcon = {
        IconButton(onClick = { showPassword = !showPassword }) {
          Icon(
            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (showPassword) "Hide password" else "Show password",
          )
        }
      },
      visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    PrimaryCafeButton(
      text = "Verify Role & Enter Admin",
      loading = loading,
      onClick = {
        if (email.isBlank() || password.isBlank()) {
          errorMessage = "Enter your authorized email and password."
          return@PrimaryCafeButton
        }
        scope.launch {
          loading = true
          errorMessage = null
          val res = authManager.loginWithEmail(email, password)
          loading = false
          res.fold(
            onSuccess = { onAuthenticated(it) },
            onFailure = { errorMessage = it.localizedMessage ?: "Admin sign-in failed." }
          )
        }
      },
      modifier = Modifier.fillMaxWidth().testTag("admin_email_sign_in_button"),
    )

    errorMessage?.let {
      Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
      }
    }
  }
}
