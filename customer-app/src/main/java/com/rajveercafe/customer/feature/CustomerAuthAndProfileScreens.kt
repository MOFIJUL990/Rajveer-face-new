package com.rajveercafe.customer.feature

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.PhoneAuthProvider
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.OtpRateLimiter
import com.rajveercafe.core.common.OtpSendAllowance
import com.rajveercafe.core.common.SequentialAuthFlow
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.database.PendingVerificationState
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.PhoneOtpEvent
import com.rajveercafe.core.ui.R
import com.rajveercafe.core.ui.components.PhoneVerificationGateCard
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.SaffronGold
import kotlinx.coroutines.delay

@Composable
fun CustomerOnboardingAndSplash(
  onGetStarted: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    Image(
      painter = painterResource(id = R.drawable.img_onboarding_pour),
      contentDescription = "Rajveer Cafe artisan pour",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              Color(0x661A130F),
              Color(0x991A130F),
              Color(0xEE1A130F),
            )
          )
        )
    )
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(horizontal = 24.dp, vertical = 32.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Surface(
        color = SaffronGold.copy(alpha = 0.22f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, SaffronGold.copy(alpha = 0.65f)),
      ) {
        Text(
          text = "CRAFTED IN INDIA · EST. RAJVEER",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFFF7E7C6),
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
          text = "Rajveer Cafe",
          style = MaterialTheme.typography.displayLarge,
          color = Color(0xFFFAF4EC),
        )
        Text(
          text = "Small-batch saffron brews, roasted espresso, and warm bites—ordered right from your table or packed fresh for takeaway.",
          style = MaterialTheme.typography.bodyLarge,
          color = Color(0xFFE9DCC9),
        )
        Spacer(Modifier.height(6.dp))
        Button(
          onClick = onGetStarted,
          shape = RoundedCornerShape(16.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = SaffronGold,
            contentColor = Color(0xFF281904),
          ),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .testTag("onboarding_get_started_button"),
        ) {
          Text("Enter the Cafe", style = MaterialTheme.typography.titleMedium)
        }
      }
    }
  }
}

/**
 * Single Unified Customer Registration & Phone OTP Login Screen.
 * - Register mode (default): ONE form containing Full Name, Mobile Number (+91), Email Address, and Send OTP.
 * - Existing Login mode: Mobile Number (+91) and Send OTP only.
 * No Google Sign-In button, no password field, and NO email verification requirement.
 */
@Composable
fun CustomerAuthScreen(
  authManager: AuthManager,
  draftStore: DraftStore,
  initialPendingState: PendingVerificationState? = null,
  onOtpCodeSent: (PendingVerificationState, PhoneAuthProvider.ForceResendingToken) -> Unit,
  onInstantVerified: (AuthSnapshot, PendingVerificationState) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var isRegistration by remember(initialPendingState) {
    mutableStateOf(initialPendingState?.isRegistration ?: true)
  }
  var fullName by remember(initialPendingState) {
    mutableStateOf(initialPendingState?.fullName.orEmpty())
  }
  var phoneInput by remember(initialPendingState) {
    mutableStateOf(
      initialPendingState?.pendingPhone?.removePrefix("+91")?.takeIf { it.isNotBlank() }
        ?: ""
    )
  }
  var email by remember(initialPendingState) {
    mutableStateOf(initialPendingState?.email.orEmpty())
  }
  var otpSendTimestamps by remember {
    mutableStateOf(initialPendingState?.otpSendTimestamps ?: emptyList())
  }
  var otpCooldownUntil by remember {
    mutableStateOf(initialPendingState?.otpCooldownUntilMillis ?: 0L)
  }
  var cooldownSeconds by remember { mutableIntStateOf(0) }
  var rateLimitSeconds by remember { mutableIntStateOf(0) }
  var loading by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var isError by remember { mutableStateOf(false) }

  LaunchedEffect(otpCooldownUntil, otpSendTimestamps) {
    while (true) {
      val now = System.currentTimeMillis()
      when (val allowance = OtpRateLimiter.evaluate(now, otpSendTimestamps, otpCooldownUntil)) {
        is OtpSendAllowance.Cooldown -> {
          cooldownSeconds = allowance.remainingSeconds
          rateLimitSeconds = 0
        }
        is OtpSendAllowance.RateLimited -> {
          cooldownSeconds = 0
          rateLimitSeconds = allowance.remainingSeconds
        }
        OtpSendAllowance.Allowed -> {
          cooldownSeconds = 0
          rateLimitSeconds = 0
          break
        }
      }
      delay(1000L)
    }
  }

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
      contentDescription = "Rajveer Cafe artisan coffee table",
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .fillMaxWidth()
        .height(168.dp)
        .clip(RoundedCornerShape(22.dp)),
    )

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = "Welcome to Rajveer Cafe",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = if (isRegistration) {
          "Create your account in one step using your mobile number and SMS OTP."
        } else {
          "Welcome back! Sign in with your registered mobile number and SMS OTP."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Clean segmented mode toggle: Register / Existing Login
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(16.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AuthModeChip(
          label = "New Customer",
          selected = isRegistration,
          onClick = {
            isRegistration = true
            statusMessage = null
          },
          modifier = Modifier
            .weight(1f)
            .testTag("auth_mode_register"),
        )
        AuthModeChip(
          label = "Existing Login",
          selected = !isRegistration,
          onClick = {
            isRegistration = false
            statusMessage = null
          },
          modifier = Modifier
            .weight(1f)
            .testTag("auth_mode_login"),
        )
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (isRegistration) {
          OutlinedTextField(
            value = fullName,
            onValueChange = {
              fullName = it
              statusMessage = null
            },
            label = { Text("Full Name *") },
            placeholder = { Text("Aarav Sharma") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("auth_name_input"),
          )
        }

        OutlinedTextField(
          value = phoneInput,
          onValueChange = { raw ->
            val cleaned = raw.filter { it.isDigit() || it == '+' }.take(13)
            phoneInput = cleaned
            statusMessage = null
          },
          label = { Text("Mobile Number *") },
          placeholder = { Text("98765 43210") },
          prefix = {
            Text(
              text = if (phoneInput.startsWith("+")) "" else "+91 ",
              style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
              ),
              color = SaffronGold,
            )
          },
          leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_phone_input"),
        )

        if (isRegistration) {
          OutlinedTextField(
            value = email,
            onValueChange = {
              email = it
              statusMessage = null
            },
            label = { Text("Email Address *") },
            placeholder = { Text("aarav@example.com") },
            supportingText = { Text("Saved to your profile for order receipts. No email verification required.") },
            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("auth_email_input"),
          )
        }

        Button(
          onClick = {
            val now = System.currentTimeMillis()
            when (val allowance = OtpRateLimiter.evaluate(now, otpSendTimestamps, otpCooldownUntil)) {
              is OtpSendAllowance.Cooldown -> {
                isError = true
                statusMessage = "Please wait ${allowance.remainingSeconds}s before requesting another OTP."
                return@Button
              }
              is OtpSendAllowance.RateLimited -> {
                val mins = (allowance.remainingSeconds + 59) / 60
                isError = true
                statusMessage = "Too many OTP requests (${OtpRateLimiter.MAX_SENDS_PER_WINDOW} per 15 min). Wait about $mins minute(s)."
                return@Button
              }
              OtpSendAllowance.Allowed -> Unit
            }

            if (isRegistration && !SequentialAuthFlow.isValidFullName(fullName)) {
              isError = true
              statusMessage = "Enter your full name (at least 2 characters)."
              return@Button
            }
            val rawForNorm = if (phoneInput.startsWith("+")) phoneInput else "+91$phoneInput"
            val normalizedPhone = SequentialAuthFlow.normalizeIndianPhoneToE164(rawForNorm)
            if (normalizedPhone == null) {
              isError = true
              statusMessage = "Enter a valid 10-digit Indian mobile number (starts with 6–9)."
              return@Button
            }
            if (isRegistration && !SequentialAuthFlow.isValidEmail(email)) {
              isError = true
              statusMessage = "Enter a valid email address."
              return@Button
            }

            val draftState = PendingVerificationState(
              fullName = if (isRegistration) fullName.trim() else "",
              email = if (isRegistration) email.trim().lowercase() else "",
              pendingPhone = normalizedPhone,
              isRegistration = isRegistration,
              otpSendTimestamps = otpSendTimestamps,
              otpCooldownUntilMillis = otpCooldownUntil,
            )

            loading = true
            statusMessage = null

            authManager.startPhoneOtpVerification(
              context = context,
              phoneE164 = normalizedPhone,
              scope = scope,
            ) { event ->
              loading = false
              when (event) {
                is PhoneOtpEvent.CodeSent -> {
                  val (nextTimestamps, nextCooldown) = OtpRateLimiter.recordSend(
                    System.currentTimeMillis(),
                    otpSendTimestamps,
                  )
                  otpSendTimestamps = nextTimestamps
                  otpCooldownUntil = nextCooldown
                  val updated = draftState.copy(
                    verificationId = event.verificationId,
                    otpSendTimestamps = nextTimestamps,
                    otpCooldownUntilMillis = nextCooldown,
                  )
                  draftStore.savePendingVerification(updated)
                  onOtpCodeSent(updated, event.forceResendingToken)
                }
                is PhoneOtpEvent.Verified -> {
                  onInstantVerified(event.snapshot, draftState)
                }
                is PhoneOtpEvent.Error -> {
                  isError = true
                  statusMessage = event.message
                }
              }
            }
          },
          enabled = !loading && cooldownSeconds == 0 && rateLimitSeconds == 0,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = SaffronGold,
            contentColor = Color(0xFF281904),
          ),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("customer_send_otp_button"),
        ) {
          Text(
            text = when {
              loading -> "Sending OTP…"
              rateLimitSeconds > 0 -> "Limit Reached (${(rateLimitSeconds + 59) / 60}m)"
              cooldownSeconds > 0 -> "Wait ${cooldownSeconds}s to Send OTP"
              else -> "Send OTP"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }

    statusMessage?.let { msg ->
      Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = msg,
          style = MaterialTheme.typography.bodySmall,
          color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(14.dp),
        )
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.VerifiedUser,
          contentDescription = null,
          tint = CardamomSage,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "Real SMS OTP via Firebase Authentication. Pay Cash or UPI at the Rajveer Cafe counter only.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun AuthModeChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    color = if (selected) SaffronGold else Color.Transparent,
    shape = RoundedCornerShape(12.dp),
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) Color(0xFF281904) else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun CustomerProfileAndVerificationScreen(
  viewModel: CustomerViewModel,
  authSnapshot: AuthSnapshot,
  taxSettings: TaxSettings,
  onSignOut: () -> Unit,
) {
  val busy by viewModel.busy.collectAsStateWithLifecycle()
  val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()

  var displayName by remember(authSnapshot.displayName, userProfile?.displayName) {
    mutableStateOf(
      userProfile?.displayName?.takeIf { it.isNotBlank() } ?: authSnapshot.displayName
    )
  }
  var emailInput by remember(authSnapshot.email, userProfile?.email) {
    mutableStateOf(
      userProfile?.email?.takeIf { it.isNotBlank() } ?: authSnapshot.email
    )
  }
  var preferredType by remember(userProfile?.preferredOrderType) {
    mutableStateOf(userProfile?.preferredOrderType ?: OrderType.TAKEAWAY)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Account & Profile", style = MaterialTheme.typography.headlineMedium)

    Text(
      text = "UID ${authSnapshot.uid.take(8)}… · Phone OTP Verified",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    PhoneVerificationGateCard(
      phoneNumber = authSnapshot.phoneNumber,
      phoneVerified = authSnapshot.phoneVerified,
      onVerifyPhoneClick = { viewModel.refreshAuthSnapshot(showFeedback = true) },
      onRefreshStatus = { viewModel.refreshAuthSnapshot(showFeedback = true) },
    )

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profile Details", style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
          value = authSnapshot.phoneNumber.ifBlank { "Not verified" },
          onValueChange = {},
          readOnly = true,
          label = { Text("Verified Mobile Number") },
          leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = CardamomSage) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = displayName,
          onValueChange = { displayName = it },
          label = { Text("Full Name") },
          leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_name_input"),
        )

        OutlinedTextField(
          value = emailInput,
          onValueChange = { emailInput = it },
          label = { Text("Email Address") },
          supportingText = { Text("Stored on your profile for receipts. No verification needed.") },
          leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_email_input"),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OrderType.entries.forEach { type ->
            val selected = preferredType == type
            OutlinedButton(
              onClick = { preferredType = type },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, if (selected) SaffronGold else MaterialTheme.colorScheme.outline),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            ) {
              Text(if (type == OrderType.DINE_IN) "Dine-In" else "Takeaway")
            }
          }
        }
        PrimaryCafeButton(
          text = "Save Profile",
          loading = busy,
          onClick = { viewModel.updateProfile(displayName, preferredType, emailInput) },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_save_button"),
        )
      }
    }

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = SaffronGold)
          Text("Customer Support", style = MaterialTheme.typography.titleMedium)
        }
        Text("Hours: ${taxSettings.openingHours}", style = MaterialTheme.typography.bodyMedium)
        if (taxSettings.supportPhone.isNotBlank()) {
          Text("Phone: ${taxSettings.supportPhone}", style = MaterialTheme.typography.bodyMedium)
        }
        if (taxSettings.supportEmail.isNotBlank()) {
          Text("Email: ${taxSettings.supportEmail}", style = MaterialTheme.typography.bodyMedium)
        }
        Text(
          "Payment Policy: Cash or UPI at the Rajveer Cafe counter only. No online payment gateway.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    OutlinedButton(
      onClick = onSignOut,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 50.dp)
        .testTag("sign_out_button"),
    ) {
      Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
      Spacer(Modifier.width(8.dp))
      Text("Sign Out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
    }

    Spacer(Modifier.height(24.dp))
  }
}
