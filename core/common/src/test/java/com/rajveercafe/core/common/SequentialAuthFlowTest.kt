package com.rajveercafe.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated verification of the Phone OTP-only customer authentication flow:
 * 1. Phone unverified -> PHONE_VERIFICATION (Ordering BLOCKED)
 * 2. Phone verified (even with emailVerified = false) -> VERIFIED (Ordering ALLOWED)
 * 3. Full name & email profile field validators work accurately
 * 4. Invalid OTP / Indian +91 normalization rejected safely
 * 5. Cooldown and 5-per-15-min rolling rate limit enforced
 * 6. Disabled accounts are always blocked
 */
class SequentialAuthFlowTest {

  @Test
  fun case1_phoneNotVerified_blocksOrderingAndRoutesToPhoneStep() {
    val step = SequentialAuthFlow.nextRequiredStep(
      emailVerified = true,
      phoneVerified = false,
      phoneNumber = null,
    )
    assertEquals(AuthVerificationStep.PHONE_VERIFICATION, step)

    val gate = VerificationGate.evaluate(
      emailVerified = true,
      phoneVerified = false,
      phoneNumber = null,
    )
    assertTrue(gate is VerificationGateResult.Blocked)
    assertEquals("PHONE_UNVERIFIED", (gate as VerificationGateResult.Blocked).code)
  }

  @Test
  fun case2_phoneVerifiedWithoutEmailVerification_allowsOrdering() {
    val step = SequentialAuthFlow.nextRequiredStep(
      emailVerified = false,
      phoneVerified = true,
      phoneNumber = "+919876543210",
    )
    assertEquals(AuthVerificationStep.VERIFIED, step)

    val gate = VerificationGate.evaluate(
      emailVerified = false,
      phoneVerified = true,
      phoneNumber = "+919876543210",
    )
    assertEquals(VerificationGateResult.Verified, gate)
  }

  @Test
  fun profileFieldValidators_checkFullNameAndEmail() {
    assertTrue(SequentialAuthFlow.isValidFullName("Aarav Sharma"))
    assertFalse(SequentialAuthFlow.isValidFullName("A"))
    assertFalse(SequentialAuthFlow.isValidFullName("   "))

    assertTrue(SequentialAuthFlow.isValidEmail("aarav.sharma@example.com"))
    assertTrue(SequentialAuthFlow.isValidEmail("user+tag@rajveercafe.in"))
    assertFalse(SequentialAuthFlow.isValidEmail("not-an-email"))
    assertFalse(SequentialAuthFlow.isValidEmail("user@"))
    assertFalse(SequentialAuthFlow.isValidEmail(""))
  }

  @Test
  fun indianPhoneNormalization_defaultsToPlus91AndRejectsInvalid() {
    assertEquals("+919876543210", SequentialAuthFlow.normalizeIndianPhoneToE164("9876543210"))
    assertEquals("+919876543210", SequentialAuthFlow.normalizeIndianPhoneToE164("+91 98765-43210"))
    assertEquals("+919876543210", SequentialAuthFlow.normalizeIndianPhoneToE164("919876543210"))
    assertNull(SequentialAuthFlow.normalizeIndianPhoneToE164("12345"))
    assertNull(SequentialAuthFlow.normalizeIndianPhoneToE164("+911234567890"))
    assertNull(SequentialAuthFlow.normalizeIndianPhoneToE164("5555555555"))
  }

  @Test
  fun otpRateLimiter_enforcesCooldownAndRollingWindow() {
    var now = 1_000_000L
    var history = emptyList<Long>()
    var cooldownUntil = 0L

    assertEquals(OtpSendAllowance.Allowed, OtpRateLimiter.evaluate(now, history, cooldownUntil))

    repeat(OtpRateLimiter.MAX_SENDS_PER_WINDOW) {
      val (nextHistory, nextCooldown) = OtpRateLimiter.recordSend(now, history)
      history = nextHistory
      cooldownUntil = nextCooldown
      val duringCooldown = OtpRateLimiter.evaluate(now + 10_000L, history, cooldownUntil)
      assertTrue(duringCooldown is OtpSendAllowance.Cooldown)
      now += OtpRateLimiter.COOLDOWN_MILLIS + 1_000L
    }

    val limited = OtpRateLimiter.evaluate(now, history, cooldownUntil)
    assertTrue(limited is OtpSendAllowance.RateLimited)

    val afterWindow = OtpRateLimiter.evaluate(
      1_000_000L + OtpRateLimiter.WINDOW_MILLIS + 1_000L,
      history,
      cooldownUntil,
    )
    assertEquals(OtpSendAllowance.Allowed, afterWindow)
  }

  @Test
  fun disabledAccount_isAlwaysBlocked() {
    assertEquals(
      AuthVerificationStep.PHONE_VERIFICATION,
      SequentialAuthFlow.nextRequiredStep(
        emailVerified = true,
        phoneVerified = true,
        phoneNumber = "+919876543210",
        accountDisabled = true,
      ),
    )
    val gate = VerificationGate.evaluate(
      emailVerified = true,
      phoneVerified = true,
      phoneNumber = "+919876543210",
      accountDisabled = true,
    )
    assertEquals("ACCOUNT_DISABLED", (gate as VerificationGateResult.Blocked).code)
  }
}
