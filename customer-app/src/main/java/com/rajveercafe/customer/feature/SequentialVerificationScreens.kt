package com.rajveercafe.customer.feature

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.PhoneAuthProvider
import com.rajveercafe.core.common.OtpRateLimiter
import com.rajveercafe.core.common.OtpSendAllowance
import com.rajveercafe.core.common.SequentialAuthFlow
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.database.PendingVerificationState
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.CafeRepository
import com.rajveercafe.core.firebase.PhoneOtpEvent
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.SaffronGold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun OtpProgressHeader(isRegistration: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OtpStepBadge(
      label = if (isRegistration) "Details" else "Mobile",
      active = false,
      done = true,
      modifier = Modifier.weight(1f),
    )
    OtpStepBadge(
      label = "Verify OTP",
      active = true,
      done = false,
      modifier = Modifier.weight(1f),
    )
    OtpStepBadge(
      label = "Order",
      active = false,
      done = false,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun OtpStepBadge(
  label: String,
  active: Boolean,
  done: Boolean,
  modifier: Modifier = Modifier,
) {
  val bgColor = when {
    done -> CardamomSage.copy(alpha = 0.14f)
    active -> SaffronGold.copy(alpha = 0.2f)
    else -> MaterialTheme.colorScheme.surfaceContainerLow
  }
  val borderColor = when {
    done -> CardamomSage.copy(alpha = 0.55f)
    active -> SaffronGold
    else -> MaterialTheme.colorScheme.outlineVariant
  }
  val contentColor = when {
    done -> CardamomSage
    active -> MaterialTheme.colorScheme.onBackground
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  Surface(
    color = bgColor,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (done) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = CardamomSage,
          modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        color = contentColor,
        maxLines = 1,
      )
    }
  }
}

/**
 * Dedicated real Firebase Phone OTP verification screen.
 * Handles both pre-auth customer registration/login and post-auth safety gating
 * if a session ever lacks a verified E.164 phone credential.
 * Email verification is NOT required; email is saved as a profile field only.
 */
@Composable
fun PhoneOtpVerificationScreen(
  pendingState: PendingVerificationState,
  initialResendToken: PhoneAuthProvider.ForceResendingToken? = null,
  authManager: AuthManager,
  repository: CafeRepository,
  draftStore: DraftStore,
  onVerified: (AuthSnapshot) -> Unit,
  onChangeMobileNumber: (PendingVerificationState) -> Unit,
  topOverlaySlot: (@Composable () -> Unit)? = null,
) {
  BackHandler(enabled = true) { onChangeMobileNumber(pendingState) }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var verificationId by remember(pendingState.pendingPhone) {
    mutableStateOf(pendingState.verificationId.takeIf { it.isNotBlank() })
  }
  var phoneInput by remember(pendingState.pendingPhone) {
    mutableStateOf(pendingState.pendingPhone.ifBlank { "+91" })
  }
  var resendToken by remember { mutableStateOf(initialResendToken) }
  var otpCode by remember { mutableStateOf("") }
  var otpSendTimestamps by remember { mutableStateOf(pendingState.otpSendTimestamps) }
  var otpCooldownUntil by remember { mutableStateOf(pendingState.otpCooldownUntilMillis) }
  var cooldownSeconds by remember { mutableIntStateOf(0) }
  var rateLimitSeconds by remember { mutableIntStateOf(0) }
  var busy by remember { mutableStateOf(false) }
  var statusText by remember {
    mutableStateOf(
      if (pendingState.verificationId.isNotBlank()) {
        "Enter the 6-digit SMS OTP sent to ${pendingState.pendingPhone}."
      } else {
        null
      }
    )
  }
  var isError by remember { mutableStateOf(false) }
  var isCollision by remember { mutableStateOf(false) }

  fun currentState(
    phone: String = phoneInput,
    verId: String? = verificationId,
    timestamps: List<Long> = otpSendTimestamps,
    cooldownUntil: Long = otpCooldownUntil,
  ): PendingVerificationState = pendingState.copy(
    pendingPhone = phone,
    verificationId = verId.orEmpty(),
    otpSendTimestamps = timestamps,
    otpCooldownUntilMillis = cooldownUntil,
  )

  fun persist(
    phone: String = phoneInput,
    verId: String? = verificationId,
    timestamps: List<Long> = otpSendTimestamps,
    cooldownUntil: Long = otpCooldownUntil,
  ) {
    draftStore.savePendingVerification(currentState(phone, verId, timestamps, cooldownUntil))
  }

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

  suspend fun finalizeVerifiedUser(snapshot: AuthSnapshot) {
    var finalSnap = snapshot
    val desiredName = pendingState.fullName.trim()
    val desiredEmail = pendingState.email.trim().lowercase()

    if (desiredName.isNotBlank() && (pendingState.isRegistration || finalSnap.displayName.isBlank())) {
      authManager.updateDisplayName(desiredName).onSuccess { finalSnap = it }
    }

    repository.upsertCustomerProfile(
      displayName = finalSnap.displayName.ifBlank { desiredName.ifBlank { "Guest" } },
      email = desiredEmail.ifBlank { finalSnap.email.ifBlank { null } },
    )

    draftStore.clearPendingVerification()
    onVerified(finalSnap)
  }

  fun sendOrResendOtp() {
    val now = System.currentTimeMillis()
    when (val allowance = OtpRateLimiter.evaluate(now, otpSendTimestamps, otpCooldownUntil)) {
      is OtpSendAllowance.Cooldown -> {
        isError = true
        statusText = "Please wait ${allowance.remainingSeconds}s before requesting another OTP."
        return
      }
      is OtpSendAllowance.RateLimited -> {
        val mins = (allowance.remainingSeconds + 59) / 60
        isError = true
        statusText = "OTP limit reached (${OtpRateLimiter.MAX_SENDS_PER_WINDOW} per 15 min). Please wait about $mins minute(s)."
        return
      }
      OtpSendAllowance.Allowed -> Unit
    }

    val normalized = SequentialAuthFlow.normalizeIndianPhoneToE164(phoneInput)
    if (normalized == null) {
      isError = true
      statusText = "Enter a valid 10-digit Indian mobile number (e.g. +919876543210)."
      return
    }
    phoneInput = normalized
    busy = true
    statusText = null
    isCollision = false

    authManager.startPhoneOtpVerification(
      context = context,
      phoneE164 = normalized,
      scope = scope,
      resendToken = resendToken,
    ) { event ->
      when (event) {
        is PhoneOtpEvent.CodeSent -> {
          busy = false
          val (nextTimestamps, nextCooldown) = OtpRateLimiter.recordSend(System.currentTimeMillis(), otpSendTimestamps)
          otpSendTimestamps = nextTimestamps
          otpCooldownUntil = nextCooldown
          verificationId = event.verificationId
          resendToken = event.forceResendingToken
          otpCode = ""
          persist(normalized, event.verificationId, nextTimestamps, nextCooldown)
          isError = false
          statusText = "A fresh 6-digit SMS OTP was sent to $normalized."
        }
        is PhoneOtpEvent.Verified -> {
          scope.launch {
            finalizeVerifiedUser(event.snapshot)
            busy = false
          }
        }
        is PhoneOtpEvent.Error -> {
          busy = false
          isError = true
          isCollision = event.isCollision
          statusText = event.message
        }
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .statusBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = { onChangeMobileNumber(currentState()) },
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("otp_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = "Back",
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(if (pendingState.isRegistration) "Edit Details" else "Change Number")
      }
      topOverlaySlot?.invoke()
    }

    OtpProgressHeader(isRegistration = pendingState.isRegistration)

    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          color = SaffronGold.copy(alpha = 0.16f),
          shape = RoundedCornerShape(14.dp),
        ) {
          Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Sms,
              contentDescription = null,
              tint = SaffronGold,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = if (pendingState.isRegistration) "Verify your mobile number" else "Enter login OTP",
            style = MaterialTheme.typography.headlineMedium,
          )
          Text(
            text = if (verificationId != null) {
              "We sent a 6-digit SMS code to $phoneInput via Firebase Phone Authentication."
            } else {
              "Tap Send SMS OTP to verify your mobile number and unlock ordering."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        // Compact summary of submitted details
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = SaffronGold, modifier = Modifier.size(16.dp))
              Text(
                text = phoneInput,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            if (pendingState.isRegistration && pendingState.fullName.isNotBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(
                  text = pendingState.fullName,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (pendingState.isRegistration && pendingState.email.isNotBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(
                  text = "${pendingState.email} (saved to profile · no verification needed)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        if (verificationId == null) {
          OutlinedTextField(
            value = phoneInput,
            onValueChange = {
              phoneInput = it
              persist(phone = it)
            },
            label = { Text("Mobile Number (+91)") },
            leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("otp_phone_input"),
          )
          PrimaryCafeButton(
            text = when {
              rateLimitSeconds > 0 -> "Limit Reached (${(rateLimitSeconds + 59) / 60}m)"
              cooldownSeconds > 0 -> "Send OTP in ${cooldownSeconds}s"
              else -> "Send SMS OTP"
            },
            enabled = !busy && cooldownSeconds == 0 && rateLimitSeconds == 0,
            loading = busy,
            onClick = { sendOrResendOtp() },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("otp_send_button"),
          )
        } else {
          OutlinedTextField(
            value = otpCode,
            onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
            label = { Text("6-Digit OTP Code") },
            placeholder = { Text("• • • • • •") },
            textStyle = MaterialTheme.typography.headlineSmall.copy(
              fontFamily = JetBrainsMonoFamily,
              letterSpacing = 6.sp,
              textAlign = TextAlign.Center,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("otp_code_input"),
          )

          PrimaryCafeButton(
            text = if (pendingState.isRegistration) "Verify OTP & Create Account" else "Verify OTP & Sign In",
            enabled = otpCode.length == 6 && !busy,
            loading = busy,
            onClick = {
              val activeId = verificationId ?: return@PrimaryCafeButton
              scope.launch {
                busy = true
                statusText = null
                isCollision = false
                val res = authManager.confirmPhoneOtpCode(activeId, otpCode)
                res.fold(
                  onSuccess = { snap ->
                    finalizeVerifiedUser(snap)
                    busy = false
                  },
                  onFailure = { err ->
                    busy = false
                    isError = true
                    val msg = err.localizedMessage ?: "Incorrect or expired OTP. Please check the SMS and retry."
                    isCollision = msg.contains("already registered", ignoreCase = true) ||
                      msg.contains("already linked", ignoreCase = true)
                    statusText = msg
                  }
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("verify_otp_button"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { sendOrResendOtp() },
              enabled = !busy && cooldownSeconds == 0 && rateLimitSeconds == 0,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("resend_otp_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(5.dp))
              Text(
                text = when {
                  rateLimitSeconds > 0 -> "Wait ${(rateLimitSeconds + 59) / 60}m"
                  cooldownSeconds > 0 -> "Resend ${cooldownSeconds}s"
                  else -> "Resend OTP"
                },
                maxLines = 1,
              )
            }
            OutlinedButton(
              onClick = {
                val resetState = currentState(verId = "")
                draftStore.savePendingVerification(resetState)
                onChangeMobileNumber(resetState)
              },
              enabled = !busy,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("change_phone_button"),
            ) {
              Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(5.dp))
              Text("Change Number", maxLines = 1)
            }
          }
        }
      }
    }

    statusText?.let { msg ->
      Surface(
        color = when {
          isCollision -> SaffronGold.copy(alpha = 0.16f)
          isError -> MaterialTheme.colorScheme.errorContainer
          else -> MaterialTheme.colorScheme.secondaryContainer
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (isCollision) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = SaffronGold,
              modifier = Modifier.size(20.dp),
            )
          }
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = when {
              isCollision -> MaterialTheme.colorScheme.onSurface
              isError -> MaterialTheme.colorScheme.onErrorContainer
              else -> MaterialTheme.colorScheme.onSecondaryContainer
            },
          )
        }
      }
    }

    Text(
      text = "Protected by Firebase Phone Authentication · Max ${OtpRateLimiter.MAX_SENDS_PER_WINDOW} OTPs per 15 minutes.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
