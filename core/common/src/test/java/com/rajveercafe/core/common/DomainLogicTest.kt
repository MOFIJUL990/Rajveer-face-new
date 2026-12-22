package com.rajveercafe.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {

  private val masalaChai = CartItem(
    lineId = "l1",
    productId = "p1",
    productName = "Royal Masala Chai",
    unitBasePricePaise = 12000L, // ₹120
    variant = ProductVariant("v_lg", "Large", 3000L), // +₹30
    selectedAddOns = listOf(ProductAddOn("a_ginger", "Extra Ginger", 2000L)), // +₹20
    quantity = 2, // 2 * ₹170 = ₹340
  )

  private val defaultGst = TaxSettings(
    gstEnabled = true,
    cgstBps = 250, // 2.5%
    sgstBps = 250, // 2.5%
    taxInclusive = false,
    takeawayPackagingPaise = 1500L, // ₹15
  )

  @Test
  fun pricing_exclusiveGst_andTakeawayPackaging() {
    val bill = PricingCalculator.calculateBill(
      items = listOf(masalaChai),
      orderType = OrderType.TAKEAWAY,
      taxSettings = defaultGst,
    )
    assertEquals(34000L, bill.subtotalPaise)
    assertEquals(0L, bill.discountPaise)
    assertEquals(34000L, bill.taxablePaise)
    assertEquals(850L, bill.cgstPaise) // 2.5% of 340
    assertEquals(850L, bill.sgstPaise)
    assertEquals(1500L, bill.packagingFeePaise)
    assertEquals(37200L, bill.grandTotalPaise) // 340 + 17 + 15 = 372
  }

  @Test
  fun pricing_inclusiveGst_andDineInNoPackaging() {
    val inclusive = defaultGst.copy(taxInclusive = true)
    val item = masalaChai.copy(variant = null, selectedAddOns = emptyList(), unitBasePricePaise = 10500L, quantity = 1)
    val bill = PricingCalculator.calculateBill(
      items = listOf(item),
      orderType = OrderType.DINE_IN,
      taxSettings = inclusive,
    )
    assertEquals(10500L, bill.subtotalPaise)
    assertEquals(10000L, bill.taxablePaise)
    assertEquals(250L, bill.cgstPaise)
    assertEquals(250L, bill.sgstPaise)
    assertEquals(0L, bill.packagingFeePaise)
    assertEquals(10500L, bill.grandTotalPaise)
  }

  @Test
  fun coupon_percentWithCap_andMinOrder() {
    val now = 1_700_000_000_000L
    val coupon = Coupon(
      id = "c1",
      code = "RAJVEER20",
      type = CouponType.PERCENT_BPS,
      value = 2000L, // 20%
      minOrderPaise = 20000L,
      maxDiscountPaise = 5000L, // cap ₹50
      validFromMillis = now - 1000L,
      validUntilMillis = now + 60_000L,
      maxUses = 10,
      usedCount = 2,
      active = true,
    )
    val bill = PricingCalculator.calculateBill(
      items = listOf(masalaChai), // ₹340 -> 20% = ₹68, capped to ₹50
      orderType = OrderType.DINE_IN,
      taxSettings = defaultGst,
      appliedCoupon = coupon,
      nowMillis = now,
    )
    assertEquals(5000L, bill.discountPaise)
    assertEquals(29000L, bill.taxablePaise)
    assertEquals(725L, bill.cgstPaise)
    assertEquals(725L, bill.sgstPaise)
    assertEquals(30450L, bill.grandTotalPaise)

    val expired = PricingCalculator.calculateCouponDiscount(
      coupon.copy(validUntilMillis = now - 1L),
      subtotalPaise = 34000L,
      nowMillis = now,
    )
    assertTrue(expired is CouponEvaluation.Rejected)

    val maxed = PricingCalculator.calculateCouponDiscount(
      coupon.copy(usedCount = 10),
      subtotalPaise = 34000L,
      nowMillis = now,
    )
    assertTrue(maxed is CouponEvaluation.Rejected)
  }

  @Test
  fun verificationGate_requiresPhoneOtpAndDoesNotRequireEmailVerification() {
    val unverifiedPhone = VerificationGate.evaluate(
      emailVerified = true,
      phoneVerified = false,
      phoneNumber = null,
    )
    assertTrue(unverifiedPhone is VerificationGateResult.Blocked)
    assertEquals("PHONE_UNVERIFIED", (unverifiedPhone as VerificationGateResult.Blocked).code)

    val phoneOnlyNoEmail = VerificationGate.evaluate(
      emailVerified = false,
      phoneVerified = true,
      phoneNumber = "+919876543210",
    )
    assertEquals(VerificationGateResult.Verified, phoneOnlyNoEmail)

    val malformedPhone = VerificationGate.evaluate(
      emailVerified = false,
      phoneVerified = true,
      phoneNumber = "9876543210",
    )
    assertTrue(malformedPhone is VerificationGateResult.Blocked)
    assertEquals("PHONE_UNVERIFIED", (malformedPhone as VerificationGateResult.Blocked).code)
  }

  @Test
  fun orderStateMachine_blocksUnpaidCompletionAndVersionConflicts() {
    val ownerPerms = StaffPermissions.forRole(StaffRole.OWNER)
    val staffPerms = StaffPermissions.forRole(StaffRole.STAFF)

    val unpaidReadyComplete = OrderStateMachine.validateTransition(
      currentStatus = OrderStatus.READY,
      currentVersion = 4,
      expectedVersion = 4,
      paymentStatus = PaymentStatus.PENDING,
      targetStatus = OrderStatus.COMPLETED,
      actorRole = StaffRole.OWNER,
      actorPermissions = ownerPerms,
    )
    assertTrue(unpaidReadyComplete is TransitionCheck.Denied)
    assertEquals("PAYMENT_REQUIRED", (unpaidReadyComplete as TransitionCheck.Denied).code)

    val conflict = OrderStateMachine.validateTransition(
      currentStatus = OrderStatus.ACCEPTED,
      currentVersion = 3,
      expectedVersion = 2,
      paymentStatus = PaymentStatus.PENDING,
      targetStatus = OrderStatus.PREPARING,
      actorRole = StaffRole.STAFF,
      actorPermissions = staffPerms,
    )
    assertEquals("CONFLICT_REFRESH_REQUIRED", (conflict as TransitionCheck.Denied).code)

    val staffCancelPaid = OrderStateMachine.validateTransition(
      currentStatus = OrderStatus.PREPARING,
      currentVersion = 3,
      expectedVersion = 3,
      paymentStatus = PaymentStatus.PAID,
      targetStatus = OrderStatus.CANCELLED,
      cancelReason = "Out of milk",
      actorRole = StaffRole.STAFF,
      actorPermissions = staffPerms,
    )
    assertEquals("REVERSAL_PRIVILEGE_REQUIRED", (staffCancelPaid as TransitionCheck.Denied).code)

    val paidComplete = OrderStateMachine.validateTransition(
      currentStatus = OrderStatus.READY,
      currentVersion = 4,
      expectedVersion = 4,
      paymentStatus = PaymentStatus.PAID,
      targetStatus = OrderStatus.COMPLETED,
      actorRole = StaffRole.STAFF,
      actorPermissions = staffPerms,
    )
    assertEquals(TransitionCheck.Allowed, paidComplete)
  }

  @Test
  fun paymentGuard_idempotentReplay_amountMismatch_andCancelledOrder() {
    val baseOrder = CafeOrder(
      id = "ord1",
      grandTotalPaise = 25000L,
      status = OrderStatus.READY,
      paymentStatus = PaymentStatus.PENDING,
    )
    val cashierPerms = StaffPermissions(manageOrders = true, confirmPayments = true)

    val mismatch = PaymentGuard.validateCapture(
      order = baseOrder,
      method = PaymentMethod.UPI,
      amountPaise = 24900L,
      idempotencyKey = "pay_1",
      existingPaymentIdempotencyKey = null,
      actorActive = true,
      actorRole = StaffRole.STAFF,
      actorPermissions = cashierPerms,
    )
    assertEquals("AMOUNT_MISMATCH", (mismatch as PaymentValidationResult.Denied).code)

    val replay = PaymentGuard.validateCapture(
      order = baseOrder.copy(paymentStatus = PaymentStatus.PAID, paymentId = "pmt_123"),
      method = PaymentMethod.CASH,
      amountPaise = 25000L,
      idempotencyKey = "pay_1",
      existingPaymentIdempotencyKey = "pay_1",
      actorActive = true,
      actorRole = StaffRole.STAFF,
      actorPermissions = cashierPerms,
    )
    assertTrue(replay is PaymentValidationResult.IdempotentReplay)
    assertEquals("pmt_123", (replay as PaymentValidationResult.IdempotentReplay).existingPaymentId)

    val cancelled = PaymentGuard.validateCapture(
      order = baseOrder.copy(status = OrderStatus.CANCELLED),
      method = PaymentMethod.CASH,
      amountPaise = 25000L,
      idempotencyKey = "pay_2",
      existingPaymentIdempotencyKey = null,
      actorActive = true,
      actorRole = StaffRole.OWNER,
      actorPermissions = StaffPermissions.forRole(StaffRole.OWNER),
    )
    assertEquals("ORDER_CANCELLED", (cancelled as PaymentValidationResult.Denied).code)

    val unauthorized = PaymentGuard.validateCapture(
      order = baseOrder,
      method = PaymentMethod.CASH,
      amountPaise = 25000L,
      idempotencyKey = "pay_3",
      existingPaymentIdempotencyKey = null,
      actorActive = true,
      actorRole = StaffRole.STAFF,
      actorPermissions = StaffPermissions(manageOrders = true, confirmPayments = false),
    )
    assertEquals("PERMISSION_DENIED", (unauthorized as PaymentValidationResult.Denied).code)
  }

  @Test
  fun tableToken_hashExpiryRotationAndParsing() {
    val now = 1_700_000_000_000L
    val raw = TableTokenValidator.generateRawToken()
    val table = DiningTable(
      id = "tbl_01",
      tableNumber = "T1",
      active = true,
      tokenHash = TableTokenValidator.sha256Hex(raw),
      tokenVersion = 2,
      tokenExpiresAtMillis = now + 3_600_000L,
    )
    val encoded = TableTokenValidator.encodeQrPayload(table.id, table.tokenVersion, raw)
    val parsed = TableTokenValidator.parseQrPayload(encoded)
    assertNotNull(parsed)
    assertEquals("tbl_01", parsed!!.first)
    assertEquals(2, parsed.second)
    assertEquals(raw, parsed.third)

    assertTrue(TableTokenValidator.validate(table, raw, expectedVersion = 2, nowMillis = now) is TableTokenCheck.Valid)

    val expired = TableTokenValidator.validate(table, raw, expectedVersion = 2, nowMillis = now + 4_000_000L)
    assertEquals("TOKEN_EXPIRED", (expired as TableTokenCheck.Invalid).code)

    val rotated = TableTokenValidator.validate(table, raw, expectedVersion = 1, nowMillis = now)
    assertEquals("TOKEN_ROTATED", (rotated as TableTokenCheck.Invalid).code)

    val testVectors = listOf(
      byteArrayOf(),
      byteArrayOf(0x66),
      byteArrayOf(0x66, 0x6F),
      byteArrayOf(0x66, 0x6F, 0x6F),
      byteArrayOf(0xFB.toByte(), 0xFF.toByte(), 0xFE.toByte()),
      ByteArray(18) { (it * 13 + 7).toByte() },
    )
    for (vec in testVectors) {
      val expected = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(vec)
      val actual = TableTokenValidator.encodeBase64UrlNoPadding(vec)
      assertEquals("Base64URL mismatch for length ${vec.size}", expected, actual)
    }
  }

  @Test
  fun rbac_protectsLastActiveOwner() {
    val owner = StaffMember(
      uid = "u_owner",
      role = StaffRole.OWNER,
      active = true,
      permissions = StaffPermissions.forRole(StaffRole.OWNER),
    )
    val selfDemote = RbacPolicy.canDemoteOrDeactivate(
      actor = owner,
      target = owner,
      newRole = StaffRole.MANAGER,
      newActive = true,
      activeOwnerCount = 1,
    )
    assertEquals("LAST_OWNER_PROTECTED", (selfDemote as TransitionCheck.Denied).code)

    val allowedWithTwoOwners = RbacPolicy.canDemoteOrDeactivate(
      actor = owner,
      target = owner,
      newRole = StaffRole.MANAGER,
      newActive = true,
      activeOwnerCount = 2,
    )
    assertEquals(TransitionCheck.Allowed, allowedWithTwoOwners)
    assertFalse(RbacPolicy.canManageStaff(owner.copy(role = StaffRole.MANAGER)))
  }
}
