package com.rajveercafe.core.common

/**
 * Shared immutable UI state contract for every Customer and Admin screen.
 */
sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Empty(val message: String) : UiState<Nothing>
  data class Error(val message: String, val code: String? = null) : UiState<Nothing>
}

enum class OrderType {
  DINE_IN,
  TAKEAWAY;

  companion object {
    fun fromRaw(raw: String?): OrderType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TAKEAWAY
  }
}

enum class OrderStatus {
  PLACED,
  ACCEPTED,
  PREPARING,
  READY,
  COMPLETED,
  CANCELLED;

  val isTerminal: Boolean get() = this == COMPLETED || this == CANCELLED

  companion object {
    fun fromRaw(raw: String?): OrderStatus =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PLACED
  }
}

enum class PaymentStatus {
  PENDING,
  PAID,
  VOIDED,
  REFUND_DUE;

  companion object {
    fun fromRaw(raw: String?): PaymentStatus =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
  }
}

enum class PaymentMethod {
  CASH,
  UPI;

  companion object {
    fun fromRaw(raw: String?): PaymentMethod =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
  }
}

enum class PaymentEntryType {
  CAPTURE,
  REVERSAL,
  ADJUSTMENT;

  companion object {
    fun fromRaw(raw: String?): PaymentEntryType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CAPTURE
  }
}

enum class StaffRole {
  OWNER,
  MANAGER,
  STAFF;

  companion object {
    fun fromRaw(raw: String?): StaffRole? =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
  }
}

enum class CouponType {
  FLAT_PAISE,
  PERCENT_BPS;

  companion object {
    fun fromRaw(raw: String?): CouponType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLAT_PAISE
  }
}

enum class StaffCapability(val key: String, val label: String) {
  MANAGE_ORDERS("manageOrders", "Update order status"),
  CONFIRM_PAYMENTS("confirmPayments", "Confirm Cash/UPI counter payments"),
  MANAGE_MENU("manageMenu", "Manage menu & categories"),
  MANAGE_TABLES("manageTables", "Manage tables & rotate QR tokens"),
  MANAGE_COUPONS("manageCoupons", "Manage coupons"),
  MANAGE_BANNERS("manageBanners", "Manage banners & offers"),
  VIEW_REPORTS("viewReports", "View sales & GST reports"),
  MANAGE_TAX_SETTINGS("manageTaxSettings", "Configure GST & tax settings"),
  MANAGE_CUSTOMERS("manageCustomers", "Manage customers & broadcasts"),
  MANAGE_STAFF("manageStaff", "Manage staff & permissions"),
  VOID_PAID_ORDER("voidPaidOrder", "Void/adjust paid orders"),
  VIEW_AUDIT_LOGS("viewAuditLogs", "View audit logs"),
}

data class StaffPermissions(
  val manageOrders: Boolean = true,
  val confirmPayments: Boolean = false,
  val manageMenu: Boolean = false,
  val manageTables: Boolean = false,
  val manageCoupons: Boolean = false,
  val manageBanners: Boolean = false,
  val viewReports: Boolean = false,
  val manageTaxSettings: Boolean = false,
  val manageCustomers: Boolean = false,
  val manageStaff: Boolean = false,
  val voidPaidOrder: Boolean = false,
  val viewAuditLogs: Boolean = false,
) {
  fun has(capability: StaffCapability): Boolean = when (capability) {
    StaffCapability.MANAGE_ORDERS -> manageOrders
    StaffCapability.CONFIRM_PAYMENTS -> confirmPayments
    StaffCapability.MANAGE_MENU -> manageMenu
    StaffCapability.MANAGE_TABLES -> manageTables
    StaffCapability.MANAGE_COUPONS -> manageCoupons
    StaffCapability.MANAGE_BANNERS -> manageBanners
    StaffCapability.VIEW_REPORTS -> viewReports
    StaffCapability.MANAGE_TAX_SETTINGS -> manageTaxSettings
    StaffCapability.MANAGE_CUSTOMERS -> manageCustomers
    StaffCapability.MANAGE_STAFF -> manageStaff
    StaffCapability.VOID_PAID_ORDER -> voidPaidOrder
    StaffCapability.VIEW_AUDIT_LOGS -> viewAuditLogs
  }

  fun toMap(): Map<String, Boolean> = mapOf(
    "manageOrders" to manageOrders,
    "confirmPayments" to confirmPayments,
    "manageMenu" to manageMenu,
    "manageTables" to manageTables,
    "manageCoupons" to manageCoupons,
    "manageBanners" to manageBanners,
    "viewReports" to viewReports,
    "manageTaxSettings" to manageTaxSettings,
    "manageCustomers" to manageCustomers,
    "manageStaff" to manageStaff,
    "voidPaidOrder" to voidPaidOrder,
    "viewAuditLogs" to viewAuditLogs,
  )

  companion object {
    fun forRole(role: StaffRole): StaffPermissions = when (role) {
      StaffRole.OWNER -> StaffPermissions(
        manageOrders = true,
        confirmPayments = true,
        manageMenu = true,
        manageTables = true,
        manageCoupons = true,
        manageBanners = true,
        viewReports = true,
        manageTaxSettings = true,
        manageCustomers = true,
        manageStaff = true,
        voidPaidOrder = true,
        viewAuditLogs = true,
      )
      StaffRole.MANAGER -> StaffPermissions(
        manageOrders = true,
        confirmPayments = true,
        manageMenu = true,
        manageTables = true,
        manageCoupons = true,
        manageBanners = true,
        viewReports = true,
        manageTaxSettings = false,
        manageCustomers = true,
        manageStaff = false,
        voidPaidOrder = true,
        viewAuditLogs = true,
      )
      StaffRole.STAFF -> StaffPermissions(manageOrders = true)
    }
  }
}

data class UserProfile(
  val uid: String = "",
  val displayName: String = "",
  val email: String = "",
  val phoneNumber: String = "",
  val emailVerified: Boolean = false,
  val phoneVerified: Boolean = false,
  val accountDisabled: Boolean = false,
  val preferredOrderType: OrderType = OrderType.TAKEAWAY,
  val fcmTokens: List<String> = emptyList(),
  val createdAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
)

data class StaffMember(
  val uid: String = "",
  val displayName: String = "",
  val email: String = "",
  val role: StaffRole = StaffRole.STAFF,
  val active: Boolean = true,
  val permissions: StaffPermissions = StaffPermissions.forRole(StaffRole.STAFF),
  val updatedAtMillis: Long = 0L,
)

data class MenuCategory(
  val id: String = "",
  val name: String = "",
  val subtitle: String = "",
  val sortOrder: Int = 0,
  val active: Boolean = true,
  val imageUrl: String = "",
)

data class ProductVariant(
  val id: String = "",
  val name: String = "",
  val priceDeltaPaise: Long = 0L,
)

data class ProductAddOn(
  val id: String = "",
  val name: String = "",
  val pricePaise: Long = 0L,
  val available: Boolean = true,
)

data class MenuProduct(
  val id: String = "",
  val categoryId: String = "",
  val name: String = "",
  val description: String = "",
  val basePricePaise: Long = 0L,
  val veg: Boolean = true,
  val featured: Boolean = false,
  val available: Boolean = true,
  val imageUrl: String = "",
  val prepMinutes: Int = 8,
  val variants: List<ProductVariant> = emptyList(),
  val addOns: List<ProductAddOn> = emptyList(),
)

data class CafeBanner(
  val id: String = "",
  val title: String = "",
  val subtitle: String = "",
  val couponCode: String = "",
  val imageUrl: String = "",
  val active: Boolean = true,
  val sortOrder: Int = 0,
)

data class DiningTable(
  val id: String = "",
  val tableNumber: String = "",
  val label: String = "",
  val capacity: Int = 4,
  val active: Boolean = true,
  val tokenHash: String = "",
  val tokenVersion: Int = 1,
  val tokenExpiresAtMillis: Long = 0L,
  val rotatedBy: String = "",
)

data class Coupon(
  val id: String = "",
  val code: String = "",
  val description: String = "",
  val type: CouponType = CouponType.PERCENT_BPS,
  val value: Long = 0L, // flat paise OR basis points (1000 = 10%)
  val minOrderPaise: Long = 0L,
  val maxDiscountPaise: Long = 0L,
  val validFromMillis: Long = 0L,
  val validUntilMillis: Long = 0L,
  val maxUses: Int = 100,
  val usedCount: Int = 0,
  val active: Boolean = true,
)

data class TaxSettings(
  val gstEnabled: Boolean = true,
  val cgstBps: Int = 250, // 2.50%
  val sgstBps: Int = 250, // 2.50%
  val taxInclusive: Boolean = false,
  val gstin: String = "",
  val takeawayPackagingPaise: Long = 1500L, // ₹15.00
  val qrDefaultTtlHours: Int = 24,
  val cafeName: String = "Rajveer Cafe",
  val supportPhone: String = "",
  val supportEmail: String = "",
  val openingHours: String = "08:00 AM – 10:30 PM",
)

data class CartItem(
  val lineId: String,
  val productId: String,
  val productName: String,
  val unitBasePricePaise: Long,
  val variant: ProductVariant? = null,
  val selectedAddOns: List<ProductAddOn> = emptyList(),
  val quantity: Int = 1,
  val veg: Boolean = true,
  val imageUrl: String = "",
  val notes: String = "",
) {
  val unitTotalPaise: Long
    get() = (unitBasePricePaise + (variant?.priceDeltaPaise ?: 0L) +
      selectedAddOns.sumOf { it.pricePaise }).coerceAtLeast(0L)

  val lineTotalPaise: Long
    get() = unitTotalPaise * quantity.coerceAtLeast(0)
}

data class BillBreakdown(
  val subtotalPaise: Long,
  val discountPaise: Long,
  val taxablePaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val packagingFeePaise: Long,
  val grandTotalPaise: Long,
  val taxInclusive: Boolean,
  val gstEnabled: Boolean,
)

data class OrderLineItem(
  val productId: String = "",
  val productName: String = "",
  val variantName: String = "",
  val addOnNames: List<String> = emptyList(),
  val quantity: Int = 1,
  val unitPricePaise: Long = 0L,
  val lineTotalPaise: Long = 0L,
  val notes: String = "",
)

data class CafeOrder(
  val id: String = "",
  val orderCode: String = "",
  val customerUid: String = "",
  val customerName: String = "",
  val customerPhone: String = "",
  val orderType: OrderType = OrderType.TAKEAWAY,
  val tableId: String = "",
  val tableNumber: String = "",
  val pickupToken: String = "",
  val items: List<OrderLineItem> = emptyList(),
  val couponCode: String = "",
  val subtotalPaise: Long = 0L,
  val discountPaise: Long = 0L,
  val taxablePaise: Long = 0L,
  val cgstPaise: Long = 0L,
  val sgstPaise: Long = 0L,
  val packagingFeePaise: Long = 0L,
  val grandTotalPaise: Long = 0L,
  val taxInclusive: Boolean = false,
  val status: OrderStatus = OrderStatus.PLACED,
  val version: Int = 1,
  val paymentStatus: PaymentStatus = PaymentStatus.PENDING,
  val paymentMethod: String = "",
  val paymentId: String = "",
  val paidBy: String = "",
  val cancelReason: String = "",
  val idempotencyKey: String = "",
  val createdAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
  val paidAtMillis: Long = 0L,
)

data class PaymentRecord(
  val id: String = "",
  val orderId: String = "",
  val orderCode: String = "",
  val entryType: PaymentEntryType = PaymentEntryType.CAPTURE,
  val method: PaymentMethod = PaymentMethod.CASH,
  val amountPaise: Long = 0L,
  val status: PaymentStatus = PaymentStatus.PAID,
  val recordedByUid: String = "",
  val recordedByName: String = "",
  val actorRole: String = "",
  val idempotencyKey: String = "",
  val reason: String = "",
  val createdAtMillis: Long = 0L,
)

data class AuditLogEntry(
  val id: String = "",
  val actorUid: String = "",
  val actorName: String = "",
  val actorRole: String = "",
  val action: String = "",
  val targetPath: String = "",
  val summary: String = "",
  val createdAtMillis: Long = 0L,
)

data class CafeNotification(
  val id: String = "",
  val recipientUid: String = "", // empty or "ALL" for broadcast
  val title: String = "",
  val body: String = "",
  val orderId: String = "",
  val type: String = "ORDER_STATUS",
  val read: Boolean = false,
  val createdAtMillis: Long = 0L,
)
