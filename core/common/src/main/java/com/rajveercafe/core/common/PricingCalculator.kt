package com.rajveercafe.core.common

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToLong

sealed interface CouponEvaluation {
  data class Applied(val coupon: Coupon, val discountPaise: Long) : CouponEvaluation
  data class Rejected(val reason: String) : CouponEvaluation
}

/**
 * Pure integer-paise pricing & GST engine matching Firebase Cloud Functions logic 1:1.
 * No floating-point currency storage is ever used.
 */
object PricingCalculator {

  private const val BPS_DENOMINATOR = 10_000.0

  fun calculateCouponDiscount(
    coupon: Coupon?,
    subtotalPaise: Long,
    nowMillis: Long,
  ): CouponEvaluation {
    if (coupon == null) return CouponEvaluation.Rejected("No coupon applied")
    if (!coupon.active) return CouponEvaluation.Rejected("This coupon is no longer active")
    if (coupon.validFromMillis > 0L && nowMillis < coupon.validFromMillis) {
      return CouponEvaluation.Rejected("This coupon is not active yet")
    }
    if (coupon.validUntilMillis > 0L && nowMillis > coupon.validUntilMillis) {
      return CouponEvaluation.Rejected("This coupon has expired")
    }
    if (coupon.maxUses > 0 && coupon.usedCount >= coupon.maxUses) {
      return CouponEvaluation.Rejected("This coupon has reached its usage limit")
    }
    if (subtotalPaise < coupon.minOrderPaise) {
      return CouponEvaluation.Rejected(
        "Minimum order of ${formatInr(coupon.minOrderPaise)} required for ${coupon.code}"
      )
    }

    val rawDiscount = when (coupon.type) {
      CouponType.FLAT_PAISE -> coupon.value.coerceAtLeast(0L)
      CouponType.PERCENT_BPS -> ((subtotalPaise * coupon.value.coerceAtLeast(0L)) / BPS_DENOMINATOR)
        .roundToLong()
    }
    val capped = if (coupon.maxDiscountPaise > 0L) {
      minOf(rawDiscount, coupon.maxDiscountPaise)
    } else {
      rawDiscount
    }
    val finalDiscount = minOf(capped, subtotalPaise).coerceAtLeast(0L)
    return CouponEvaluation.Applied(coupon = coupon, discountPaise = finalDiscount)
  }

  fun calculateBill(
    items: List<CartItem>,
    orderType: OrderType,
    taxSettings: TaxSettings,
    appliedCoupon: Coupon? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): BillBreakdown {
    val subtotalPaise = items.sumOf { it.lineTotalPaise }.coerceAtLeast(0L)
    val discountPaise = when (val eval = calculateCouponDiscount(appliedCoupon, subtotalPaise, nowMillis)) {
      is CouponEvaluation.Applied -> eval.discountPaise
      is CouponEvaluation.Rejected -> 0L
    }
    val discountedSubtotal = (subtotalPaise - discountPaise).coerceAtLeast(0L)
    val packagingFeePaise = if (orderType == OrderType.TAKEAWAY && subtotalPaise > 0L) {
      taxSettings.takeawayPackagingPaise.coerceAtLeast(0L)
    } else {
      0L
    }

    if (!taxSettings.gstEnabled || (taxSettings.cgstBps <= 0 && taxSettings.sgstBps <= 0)) {
      return BillBreakdown(
        subtotalPaise = subtotalPaise,
        discountPaise = discountPaise,
        taxablePaise = discountedSubtotal,
        cgstPaise = 0L,
        sgstPaise = 0L,
        packagingFeePaise = packagingFeePaise,
        grandTotalPaise = discountedSubtotal + packagingFeePaise,
        taxInclusive = taxSettings.taxInclusive,
        gstEnabled = false,
      )
    }

    val totalTaxBps = (taxSettings.cgstBps.coerceAtLeast(0) + taxSettings.sgstBps.coerceAtLeast(0))
    return if (taxSettings.taxInclusive) {
      val taxablePaise = (discountedSubtotal * BPS_DENOMINATOR / (BPS_DENOMINATOR + totalTaxBps))
        .roundToLong()
      val totalTaxPaise = (discountedSubtotal - taxablePaise).coerceAtLeast(0L)
      val cgstPaise = if (totalTaxBps > 0) {
        (totalTaxPaise * taxSettings.cgstBps.toDouble() / totalTaxBps.toDouble()).roundToLong()
      } else 0L
      val sgstPaise = (totalTaxPaise - cgstPaise).coerceAtLeast(0L)
      BillBreakdown(
        subtotalPaise = subtotalPaise,
        discountPaise = discountPaise,
        taxablePaise = taxablePaise,
        cgstPaise = cgstPaise,
        sgstPaise = sgstPaise,
        packagingFeePaise = packagingFeePaise,
        grandTotalPaise = discountedSubtotal + packagingFeePaise,
        taxInclusive = true,
        gstEnabled = true,
      )
    } else {
      val cgstPaise = (discountedSubtotal * taxSettings.cgstBps / BPS_DENOMINATOR).roundToLong()
      val sgstPaise = (discountedSubtotal * taxSettings.sgstBps / BPS_DENOMINATOR).roundToLong()
      BillBreakdown(
        subtotalPaise = subtotalPaise,
        discountPaise = discountPaise,
        taxablePaise = discountedSubtotal,
        cgstPaise = cgstPaise,
        sgstPaise = sgstPaise,
        packagingFeePaise = packagingFeePaise,
        grandTotalPaise = discountedSubtotal + cgstPaise + sgstPaise + packagingFeePaise,
        taxInclusive = false,
        gstEnabled = true,
      )
    }
  }

  fun formatInr(paise: Long, showZeroDecimals: Boolean = false): String {
    val rupees = paise / 100.0
    val pattern = if (!showZeroDecimals && paise % 100L == 0L) "₹#,##0" else "₹#,##0.00"
    val formatter = DecimalFormat(pattern, DecimalFormatSymbols(Locale.forLanguageTag("en-IN")))
    return formatter.format(rupees)
  }

  fun formatPercentFromBps(bps: Int): String {
    val pct = bps / 100.0
    return if (bps % 100 == 0) "${bps / 100}%" else String.format(Locale.US, "%.2f%%", pct)
  }
}
