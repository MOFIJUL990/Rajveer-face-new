/**
 * Pure integer-paise pricing & GST engine matching Android PricingCalculator.kt 1:1.
 * All monetary amounts are stored and computed in integer paise (INR * 100).
 */

export type OrderType = "DINE_IN" | "TAKEAWAY";
export type CouponType = "FLAT_PAISE" | "PERCENT_BPS";

export interface CouponData {
  code: string;
  type: CouponType;
  value: number;
  minOrderPaise: number;
  maxDiscountPaise: number;
  validFromMillis: number;
  validUntilMillis: number;
  maxUses: number;
  usedCount: number;
  active: boolean;
}

export interface TaxSettingsData {
  gstEnabled: boolean;
  cgstBps: number;
  sgstBps: number;
  taxInclusive: boolean;
  takeawayPackagingPaise: number;
  qrDefaultTtlHours: number;
}

export interface BillBreakdown {
  subtotalPaise: number;
  discountPaise: number;
  taxablePaise: number;
  cgstPaise: number;
  sgstPaise: number;
  packagingFeePaise: number;
  grandTotalPaise: number;
  taxInclusive: boolean;
  gstEnabled: boolean;
}

const BPS_DENOMINATOR = 10_000;

export const DEFAULT_TAX_SETTINGS: TaxSettingsData = {
  gstEnabled: true,
  cgstBps: 250,
  sgstBps: 250,
  taxInclusive: false,
  takeawayPackagingPaise: 1500,
  qrDefaultTtlHours: 24,
};

export function evaluateCouponDiscount(
  coupon: CouponData | null,
  subtotalPaise: number,
  nowMillis: number,
): { valid: boolean; discountPaise: number; reason?: string } {
  if (!coupon) {
    return { valid: false, discountPaise: 0, reason: "Coupon not found." };
  }
  if (!coupon.active) {
    return { valid: false, discountPaise: 0, reason: "This coupon is no longer active." };
  }
  if (coupon.validFromMillis > 0 && nowMillis < coupon.validFromMillis) {
    return { valid: false, discountPaise: 0, reason: "This coupon is not active yet." };
  }
  if (coupon.validUntilMillis > 0 && nowMillis > coupon.validUntilMillis) {
    return { valid: false, discountPaise: 0, reason: "This coupon has expired." };
  }
  if (coupon.maxUses > 0 && coupon.usedCount >= coupon.maxUses) {
    return { valid: false, discountPaise: 0, reason: "This coupon has reached its usage limit." };
  }
  if (subtotalPaise < coupon.minOrderPaise) {
    return {
      valid: false,
      discountPaise: 0,
      reason: `Minimum order of ₹${(coupon.minOrderPaise / 100).toFixed(2)} required for ${coupon.code}.`,
    };
  }

  const safeValue = Math.max(0, Math.round(coupon.value));
  const rawDiscount =
    coupon.type === "FLAT_PAISE"
      ? safeValue
      : Math.round((subtotalPaise * safeValue) / BPS_DENOMINATOR);

  const capped =
    coupon.maxDiscountPaise > 0
      ? Math.min(rawDiscount, Math.round(coupon.maxDiscountPaise))
      : rawDiscount;

  return {
    valid: true,
    discountPaise: Math.max(0, Math.min(capped, subtotalPaise)),
  };
}

export function calculateBill(
  subtotalPaise: number,
  discountPaise: number,
  orderType: OrderType,
  tax: TaxSettingsData,
): BillBreakdown {
  const safeSubtotal = Math.max(0, Math.round(subtotalPaise));
  const safeDiscount = Math.max(0, Math.min(Math.round(discountPaise), safeSubtotal));
  const discountedSubtotal = safeSubtotal - safeDiscount;
  const packagingFeePaise =
    orderType === "TAKEAWAY" && safeSubtotal > 0
      ? Math.max(0, Math.round(tax.takeawayPackagingPaise))
      : 0;

  const cgstBps = Math.max(0, Math.round(tax.cgstBps));
  const sgstBps = Math.max(0, Math.round(tax.sgstBps));

  if (!tax.gstEnabled || (cgstBps <= 0 && sgstBps <= 0)) {
    return {
      subtotalPaise: safeSubtotal,
      discountPaise: safeDiscount,
      taxablePaise: discountedSubtotal,
      cgstPaise: 0,
      sgstPaise: 0,
      packagingFeePaise,
      grandTotalPaise: discountedSubtotal + packagingFeePaise,
      taxInclusive: tax.taxInclusive,
      gstEnabled: false,
    };
  }

  const totalTaxBps = cgstBps + sgstBps;
  if (tax.taxInclusive) {
    const taxablePaise = Math.round((discountedSubtotal * BPS_DENOMINATOR) / (BPS_DENOMINATOR + totalTaxBps));
    const totalTaxPaise = Math.max(0, discountedSubtotal - taxablePaise);
    const cgstPaise = totalTaxBps > 0 ? Math.round((totalTaxPaise * cgstBps) / totalTaxBps) : 0;
    const sgstPaise = Math.max(0, totalTaxPaise - cgstPaise);
    return {
      subtotalPaise: safeSubtotal,
      discountPaise: safeDiscount,
      taxablePaise,
      cgstPaise,
      sgstPaise,
      packagingFeePaise,
      grandTotalPaise: discountedSubtotal + packagingFeePaise,
      taxInclusive: true,
      gstEnabled: true,
    };
  }

  const cgstPaise = Math.round((discountedSubtotal * cgstBps) / BPS_DENOMINATOR);
  const sgstPaise = Math.round((discountedSubtotal * sgstBps) / BPS_DENOMINATOR);
  return {
    subtotalPaise: safeSubtotal,
    discountPaise: safeDiscount,
    taxablePaise: discountedSubtotal,
    cgstPaise,
    sgstPaise,
    packagingFeePaise,
    grandTotalPaise: discountedSubtotal + cgstPaise + sgstPaise + packagingFeePaise,
    taxInclusive: false,
    gstEnabled: true,
  };
}
