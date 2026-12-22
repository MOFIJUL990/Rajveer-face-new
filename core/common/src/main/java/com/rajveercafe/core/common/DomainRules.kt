package com.rajveercafe.core.common

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Result of verifying whether a customer is permitted to place an order.
 * Customer ordering requires a Firebase Phone OTP-verified E.164 mobile number.
 * Email is collected as a profile field only and does not block ordering.
 */
sealed interface VerificationGateResult {
  data object Verified : VerificationGateResult
  data class Blocked(
    val emailVerified: Boolean,
    val phoneVerified: Boolean,
    val accountDisabled: Boolean,
    val code: String,
    val message: String,
  ) : VerificationGateResult
}

object VerificationGate {
  private val E164_REGEX = Regex("^\\+[1-9]\\d{7,14}$")

  fun evaluate(
    emailVerified: Boolean = false,
    phoneVerified: Boolean,
    phoneNumber: String?,
    accountDisabled: Boolean = false,
  ): VerificationGateResult {
    val cleanPhone = phoneNumber?.trim().orEmpty()
    val hasValidPhone = phoneVerified && E164_REGEX.matches(cleanPhone)
    return when {
      accountDisabled -> VerificationGateResult.Blocked(
        emailVerified = emailVerified,
        phoneVerified = hasValidPhone,
        accountDisabled = true,
        code = "ACCOUNT_DISABLED",
        message = "This account has been disabled. Please contact Rajveer Cafe support.",
      )
      !hasValidPhone -> VerificationGateResult.Blocked(
        emailVerified = emailVerified,
        phoneVerified = false,
        accountDisabled = false,
        code = "PHONE_UNVERIFIED",
        message = "Verify your mobile number via SMS OTP before placing an order.",
      )
      else -> VerificationGateResult.Verified
    }
  }
}

/**
 * Customer authentication verification state machine.
 * Customers must verify their mobile number via Firebase Phone OTP before accessing ordering.
 * Email verification is NOT required.
 */
enum class AuthVerificationStep {
  PHONE_VERIFICATION,
  VERIFIED,
}

object SequentialAuthFlow {
  private val E164_REGEX = Regex("^\\+[1-9]\\d{7,14}$")
  private val INDIAN_TEN_DIGIT_REGEX = Regex("^[6-9]\\d{9}$")
  private val INDIAN_TWELVE_DIGIT_REGEX = Regex("^91[6-9]\\d{9}$")
  private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

  fun nextRequiredStep(
    emailVerified: Boolean = false,
    phoneVerified: Boolean,
    phoneNumber: String?,
    accountDisabled: Boolean = false,
  ): AuthVerificationStep {
    if (accountDisabled) return AuthVerificationStep.PHONE_VERIFICATION
    val cleanPhone = phoneNumber?.trim().orEmpty()
    val hasValidPhone = phoneVerified && E164_REGEX.matches(cleanPhone)
    return if (!hasValidPhone) AuthVerificationStep.PHONE_VERIFICATION else AuthVerificationStep.VERIFIED
  }

  /**
   * Validates a customer's full name for registration/profile storage.
   */
  fun isValidFullName(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.length in 2..60
  }

  /**
   * Validates an email address stored as a customer profile field.
   */
  fun isValidEmail(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.length in 5..100 && EMAIL_REGEX.matches(trimmed)
  }

  /**
   * Normalizes user input (defaulting to India +91 for 10-digit numbers) to E.164.
   * Returns null if the number is not a valid Indian mobile number or valid E.164 number.
   */
  fun normalizeIndianPhoneToE164(raw: String): String? {
    val compact = raw.replace(Regex("[\\s\\-()]"), "")
    return when {
      INDIAN_TEN_DIGIT_REGEX.matches(compact) -> "+91$compact"
      INDIAN_TWELVE_DIGIT_REGEX.matches(compact) -> "+$compact"
      compact.startsWith("+91") -> {
        val rest = compact.removePrefix("+91")
        if (INDIAN_TEN_DIGIT_REGEX.matches(rest)) "+91$rest" else null
      }
      E164_REGEX.matches(compact) -> compact
      else -> null
    }
  }
}

sealed interface OtpSendAllowance {
  data object Allowed : OtpSendAllowance
  data class Cooldown(val remainingSeconds: Int) : OtpSendAllowance
  data class RateLimited(val remainingSeconds: Int) : OtpSendAllowance
}

object OtpRateLimiter {
  const val COOLDOWN_MILLIS = 60_000L
  const val WINDOW_MILLIS = 15 * 60_000L
  const val MAX_SENDS_PER_WINDOW = 5

  fun evaluate(
    nowMillis: Long,
    sendTimestamps: List<Long>,
    cooldownUntilMillis: Long,
  ): OtpSendAllowance {
    if (cooldownUntilMillis > nowMillis) {
      val sec = ((cooldownUntilMillis - nowMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
      return OtpSendAllowance.Cooldown(sec)
    }
    val recent = sendTimestamps.filter { nowMillis - it < WINDOW_MILLIS }.sorted()
    if (recent.size >= MAX_SENDS_PER_WINDOW) {
      val oldestInWindow = recent.first()
      val waitMs = (oldestInWindow + WINDOW_MILLIS - nowMillis).coerceAtLeast(1000L)
      val sec = ((waitMs + 999L) / 1000L).toInt().coerceAtLeast(1)
      return OtpSendAllowance.RateLimited(sec)
    }
    return OtpSendAllowance.Allowed
  }

  fun recordSend(
    nowMillis: Long,
    sendTimestamps: List<Long>,
  ): Pair<List<Long>, Long> {
    val pruned = sendTimestamps.filter { nowMillis - it < WINDOW_MILLIS } + nowMillis
    return pruned to (nowMillis + COOLDOWN_MILLIS)
  }
}

sealed interface TransitionCheck {
  data object Allowed : TransitionCheck
  data class Denied(val code: String, val reason: String) : TransitionCheck
}

/**
 * Deterministic order state machine mirroring Cloud Functions transactional guards.
 */
object OrderStateMachine {

  fun allowedNextStatuses(order: CafeOrder, role: StaffRole?, permissions: StaffPermissions?): List<OrderStatus> {
    if (order.status.isTerminal) return emptyList()
    val candidates = when (order.status) {
      OrderStatus.PLACED -> listOf(OrderStatus.ACCEPTED, OrderStatus.CANCELLED)
      OrderStatus.ACCEPTED -> listOf(OrderStatus.PREPARING, OrderStatus.CANCELLED)
      OrderStatus.PREPARING -> listOf(OrderStatus.READY, OrderStatus.CANCELLED)
      OrderStatus.READY -> listOf(OrderStatus.COMPLETED, OrderStatus.CANCELLED)
      OrderStatus.COMPLETED, OrderStatus.CANCELLED -> emptyList()
    }
    return candidates.filter { target ->
      validateTransition(
        currentStatus = order.status,
        currentVersion = order.version,
        expectedVersion = order.version,
        paymentStatus = order.paymentStatus,
        targetStatus = target,
        cancelReason = if (target == OrderStatus.CANCELLED) "preview" else "",
        actorRole = role,
        actorPermissions = permissions,
      ) is TransitionCheck.Allowed
    }
  }

  fun validateTransition(
    currentStatus: OrderStatus,
    currentVersion: Int,
    expectedVersion: Int,
    paymentStatus: PaymentStatus,
    targetStatus: OrderStatus,
    cancelReason: String = "",
    actorRole: StaffRole?,
    actorPermissions: StaffPermissions?,
  ): TransitionCheck {
    if (actorRole == null || actorPermissions == null) {
      return TransitionCheck.Denied("UNAUTHORIZED", "Valid admin or staff role required.")
    }
    if (!actorPermissions.has(StaffCapability.MANAGE_ORDERS)) {
      return TransitionCheck.Denied("PERMISSION_DENIED", "You do not have permission to update orders.")
    }
    if (currentVersion != expectedVersion) {
      return TransitionCheck.Denied(
        "CONFLICT_REFRESH_REQUIRED",
        "This order was updated by another device. Refresh and try again."
      )
    }
    if (currentStatus.isTerminal) {
      return TransitionCheck.Denied("TERMINAL_STATE", "Order is already ${currentStatus.name}.")
    }

    val validEdge = when (currentStatus) {
      OrderStatus.PLACED -> targetStatus == OrderStatus.ACCEPTED || targetStatus == OrderStatus.CANCELLED
      OrderStatus.ACCEPTED -> targetStatus == OrderStatus.PREPARING || targetStatus == OrderStatus.CANCELLED
      OrderStatus.PREPARING -> targetStatus == OrderStatus.READY || targetStatus == OrderStatus.CANCELLED
      OrderStatus.READY -> targetStatus == OrderStatus.COMPLETED || targetStatus == OrderStatus.CANCELLED
      OrderStatus.COMPLETED, OrderStatus.CANCELLED -> false
    }
    if (!validEdge) {
      return TransitionCheck.Denied(
        "INVALID_TRANSITION",
        "Cannot move order directly from ${currentStatus.name} to ${targetStatus.name}."
      )
    }

    if (targetStatus == OrderStatus.COMPLETED && paymentStatus != PaymentStatus.PAID) {
      return TransitionCheck.Denied(
        "PAYMENT_REQUIRED",
        "Record counter Cash or UPI payment before marking this order COMPLETED."
      )
    }

    if (targetStatus == OrderStatus.CANCELLED) {
      if ((currentStatus == OrderStatus.PREPARING || currentStatus == OrderStatus.READY) && cancelReason.isBlank()) {
        return TransitionCheck.Denied("REASON_REQUIRED", "Cancellation reason is required once preparation starts.")
      }
      if (paymentStatus == PaymentStatus.PAID && !actorPermissions.has(StaffCapability.VOID_PAID_ORDER)) {
        return TransitionCheck.Denied(
          "REVERSAL_PRIVILEGE_REQUIRED",
          "Cancelling a PAID order requires Owner or Manager reversal authorization."
        )
      }
    }

    return TransitionCheck.Allowed
  }
}

sealed interface PaymentValidationResult {
  data object Allowed : PaymentValidationResult
  data class IdempotentReplay(val existingPaymentId: String) : PaymentValidationResult
  data class Denied(val code: String, val reason: String) : PaymentValidationResult
}

object PaymentGuard {
  fun validateCapture(
    order: CafeOrder,
    method: PaymentMethod,
    amountPaise: Long,
    idempotencyKey: String,
    existingPaymentIdempotencyKey: String?,
    actorActive: Boolean,
    actorRole: StaffRole?,
    actorPermissions: StaffPermissions?,
  ): PaymentValidationResult {
    if (!actorActive || actorRole == null || actorPermissions == null) {
      return PaymentValidationResult.Denied("UNAUTHORIZED", "Active admin or staff account required.")
    }
    if (!actorPermissions.has(StaffCapability.CONFIRM_PAYMENTS)) {
      return PaymentValidationResult.Denied(
        "PERMISSION_DENIED",
        "You do not have permission to confirm counter payments."
      )
    }
    if (idempotencyKey.isBlank()) {
      return PaymentValidationResult.Denied("INVALID_IDEMPOTENCY_KEY", "Missing payment idempotency key.")
    }
    if (order.status == OrderStatus.CANCELLED) {
      return PaymentValidationResult.Denied("ORDER_CANCELLED", "Cannot record payment for a cancelled order.")
    }
    if (order.paymentStatus == PaymentStatus.PAID) {
      return if (existingPaymentIdempotencyKey == idempotencyKey && order.paymentId.isNotBlank()) {
        PaymentValidationResult.IdempotentReplay(order.paymentId)
      } else {
        PaymentValidationResult.Denied("ALREADY_PAID", "Payment has already been confirmed for this order.")
      }
    }
    if (method != PaymentMethod.CASH && method != PaymentMethod.UPI) {
      return PaymentValidationResult.Denied("INVALID_METHOD", "Only Cash or UPI counter payments are accepted.")
    }
    if (amountPaise != order.grandTotalPaise || amountPaise <= 0L) {
      return PaymentValidationResult.Denied(
        "AMOUNT_MISMATCH",
        "Payment amount must exactly match server total ${PricingCalculator.formatInr(order.grandTotalPaise)}."
      )
    }
    return PaymentValidationResult.Allowed
  }
}

object RbacPolicy {
  fun canManageStaff(actor: StaffMember): Boolean =
    actor.active && actor.role == StaffRole.OWNER && actor.permissions.manageStaff

  fun canDemoteOrDeactivate(
    actor: StaffMember,
    target: StaffMember,
    newRole: StaffRole,
    newActive: Boolean,
    activeOwnerCount: Int,
  ): TransitionCheck {
    if (!canManageStaff(actor)) {
      return TransitionCheck.Denied("OWNER_ONLY", "Only an active Owner can modify staff roles or permissions.")
    }
    val removingOwner = target.role == StaffRole.OWNER && target.active &&
      (newRole != StaffRole.OWNER || !newActive)
    if (removingOwner && activeOwnerCount <= 1) {
      return TransitionCheck.Denied(
        "LAST_OWNER_PROTECTED",
        "Cannot remove or demote the last active Owner account."
      )
    }
    return TransitionCheck.Allowed
  }
}

sealed interface TableTokenCheck {
  data class Valid(val table: DiningTable) : TableTokenCheck
  data class Invalid(val code: String, val reason: String) : TableTokenCheck
}

object TableTokenValidator {
  private val secureRandom = SecureRandom()

  private const val BASE64_URL_ALPHABET =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

  fun generateRawToken(byteLength: Int = 18): String {
    val bytes = ByteArray(byteLength)
    secureRandom.nextBytes(bytes)
    return encodeBase64UrlNoPadding(bytes)
  }

  /**
   * Pure-Kotlin RFC 4648 URL-safe Base64 encoder (no padding).
   * Avoids java.util.Base64 (API 26+), preventing NoClassDefFoundError on Android 7.0/7.1 (API 24–25).
   */
  internal fun encodeBase64UrlNoPadding(input: ByteArray): String {
    if (input.isEmpty()) return ""
    val out = StringBuilder((input.size * 4 + 2) / 3)
    var i = 0
    while (i < input.size) {
      val b0 = input[i].toInt() and 0xFF
      val hasB1 = i + 1 < input.size
      val hasB2 = i + 2 < input.size
      val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
      val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

      val triple = (b0 shl 16) or (b1 shl 8) or b2
      out.append(BASE64_URL_ALPHABET[(triple shr 18) and 0x3F])
      out.append(BASE64_URL_ALPHABET[(triple shr 12) and 0x3F])
      if (hasB1) out.append(BASE64_URL_ALPHABET[(triple shr 6) and 0x3F])
      if (hasB2) out.append(BASE64_URL_ALPHABET[triple and 0x3F])
      i += 3
    }
    return out.toString()
  }

  fun sha256Hex(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.trim().toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  /**
   * Formats a compact QR payload containing table ID, token version, and raw secret token.
   */
  fun encodeQrPayload(tableId: String, version: Int, rawToken: String): String =
    "RAJVEER:$tableId:$version:$rawToken"

  fun parseQrPayload(payload: String): Triple<String, Int, String>? {
    val clean = payload.trim()
    val parts = clean.split(":")
    return if (parts.size == 4 && parts[0] == "RAJVEER") {
      val ver = parts[2].toIntOrNull() ?: return null
      if (parts[1].isBlank() || parts[3].isBlank()) null else Triple(parts[1], ver, parts[3])
    } else null
  }

  fun validate(
    table: DiningTable,
    rawToken: String,
    expectedVersion: Int? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): TableTokenCheck {
    if (!table.active) {
      return TableTokenCheck.Invalid("TABLE_INACTIVE", "Table ${table.tableNumber} is currently unavailable.")
    }
    if (table.tokenHash.isBlank()) {
      return TableTokenCheck.Invalid("TOKEN_MISSING", "No active QR token exists for this table.")
    }
    if (expectedVersion != null && expectedVersion != table.tokenVersion) {
      return TableTokenCheck.Invalid(
        "TOKEN_ROTATED",
        "This table QR code was rotated and is no longer valid. Please scan the latest QR on your table."
      )
    }
    if (table.tokenExpiresAtMillis in 1..nowMillis) {
      return TableTokenCheck.Invalid(
        "TOKEN_EXPIRED",
        "This table QR code has expired. Please ask staff for the refreshed QR code."
      )
    }
    val incomingHash = sha256Hex(rawToken)
    if (!constantTimeEquals(incomingHash, table.tokenHash)) {
      return TableTokenCheck.Invalid("TOKEN_MISMATCH", "Invalid table QR token.")
    }
    return TableTokenCheck.Valid(table)
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var result = 0
    for (i in a.indices) {
      result = result or (a[i].code xor b[i].code)
    }
    return result == 0
  }

  fun newIdempotencyKey(prefix: String = "ord"): String =
    "${prefix}_${UUID.randomUUID().toString().replace("-", "")}"
}
