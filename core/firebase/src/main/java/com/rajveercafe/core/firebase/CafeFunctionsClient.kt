package com.rajveercafe.core.firebase

import com.rajveercafe.core.common.CartItem
import com.rajveercafe.core.common.OrderStatus
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PaymentMethod
import com.rajveercafe.core.common.StaffPermissions
import com.rajveercafe.core.common.StaffRole
import com.rajveercafe.core.common.TaxSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class CreateOrderResult(
  val orderId: String,
  val orderCode: String,
  val pickupToken: String,
  val grandTotalPaise: Long,
  val idempotentReplay: Boolean,
)

data class ValidatedTableResult(
  val tableId: String,
  val tableNumber: String,
  val label: String,
  val tokenVersion: Int,
  val expiresAtMillis: Long,
)

data class RotatedTableTokenResult(
  val tableId: String,
  val tableNumber: String,
  val rawToken: String,
  val qrPayload: String,
  val tokenVersion: Int,
  val expiresAtMillis: Long,
)

data class RecordedPaymentResult(
  val paymentId: String,
  val orderId: String,
  val method: PaymentMethod,
  val amountPaise: Long,
  val idempotentReplay: Boolean,
)

/**
 * Typed client for Rajveer Cafe Cloud Functions.
 * All security-sensitive mutations (order creation, prices/GST, coupons, table tokens,
 * status transitions, counter payment capture/reversal, tax settings, staff RBAC)
 * execute strictly server-side with transactional guarantees.
 */
class CafeFunctionsClient(private val client: FirebaseClientProvider) {

  private val functions = client.functions

  suspend fun validateTableToken(rawInput: String): Result<ValidatedTableResult> = try {
    val payload = hashMapOf("qrInput" to rawInput.trim())
    val response = functions.getHttpsCallable("validateTableToken").call(payload).await()
    val data = response.data as? Map<*, *> ?: throw IllegalStateException("Empty table validation response.")
    Result.success(
      ValidatedTableResult(
        tableId = data["tableId"] as? String ?: "",
        tableNumber = data["tableNumber"] as? String ?: "",
        label = data["label"] as? String ?: "",
        tokenVersion = (data["tokenVersion"] as? Number)?.toInt() ?: 1,
        expiresAtMillis = (data["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
      )
    )
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun createOrder(
    items: List<CartItem>,
    orderType: OrderType,
    tableQrInput: String?,
    couponCode: String?,
    idempotencyKey: String,
  ): Result<CreateOrderResult> = try {
    // Only send item IDs, variant/add-on IDs, quantities & notes — NEVER client prices or totals.
    val payload = hashMapOf(
      "orderType" to orderType.name,
      "tableQrInput" to tableQrInput?.trim().orEmpty(),
      "couponCode" to couponCode?.trim()?.uppercase().orEmpty(),
      "idempotencyKey" to idempotencyKey,
      "items" to items.map { item ->
        hashMapOf(
          "productId" to item.productId,
          "variantId" to item.variant?.id.orEmpty(),
          "addOnIds" to item.selectedAddOns.map { it.id },
          "quantity" to item.quantity,
          "notes" to item.notes.trim(),
        )
      },
    )
    val response = functions.getHttpsCallable("createOrder").call(payload).await()
    val data = response.data as? Map<*, *> ?: throw IllegalStateException("Empty order response.")
    Result.success(
      CreateOrderResult(
        orderId = data["orderId"] as? String ?: "",
        orderCode = data["orderCode"] as? String ?: "",
        pickupToken = data["pickupToken"] as? String ?: "",
        grandTotalPaise = (data["grandTotalPaise"] as? Number)?.toLong() ?: 0L,
        idempotentReplay = data["idempotentReplay"] as? Boolean ?: false,
      )
    )
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun transitionOrderStatus(
    orderId: String,
    expectedStatus: OrderStatus,
    expectedVersion: Int,
    targetStatus: OrderStatus,
    cancelReason: String = "",
  ): Result<Unit> = try {
    val payload = hashMapOf(
      "orderId" to orderId,
      "expectedStatus" to expectedStatus.name,
      "expectedVersion" to expectedVersion,
      "targetStatus" to targetStatus.name,
      "cancelReason" to cancelReason.trim(),
    )
    functions.getHttpsCallable("transitionOrderStatus").call(payload).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun recordCounterPayment(
    orderId: String,
    method: PaymentMethod,
    amountPaise: Long,
    idempotencyKey: String,
  ): Result<RecordedPaymentResult> = try {
    val payload = hashMapOf(
      "orderId" to orderId,
      "method" to method.name,
      "amountPaise" to amountPaise,
      "idempotencyKey" to idempotencyKey,
    )
    val response = functions.getHttpsCallable("recordCounterPayment").call(payload).await()
    val data = response.data as? Map<*, *> ?: throw IllegalStateException("Empty payment response.")
    Result.success(
      RecordedPaymentResult(
        paymentId = data["paymentId"] as? String ?: "",
        orderId = data["orderId"] as? String ?: orderId,
        method = PaymentMethod.fromRaw(data["method"] as? String),
        amountPaise = (data["amountPaise"] as? Number)?.toLong() ?: amountPaise,
        idempotentReplay = data["idempotentReplay"] as? Boolean ?: false,
      )
    )
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun reversePayment(
    orderId: String,
    reason: String,
    entryType: String = "REVERSAL",
  ): Result<Unit> = try {
    val payload = hashMapOf(
      "orderId" to orderId,
      "reason" to reason.trim(),
      "entryType" to entryType,
    )
    functions.getHttpsCallable("reversePayment").call(payload).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun upsertTableAndRotateToken(
    tableId: String?,
    tableNumber: String,
    label: String,
    capacity: Int,
    active: Boolean,
    ttlHours: Int,
  ): Result<RotatedTableTokenResult> = try {
    val payload = hashMapOf(
      "tableId" to tableId.orEmpty(),
      "tableNumber" to tableNumber.trim().uppercase(),
      "label" to label.trim(),
      "capacity" to capacity.coerceIn(1, 24),
      "active" to active,
      "ttlHours" to ttlHours.coerceIn(1, 720),
    )
    val response = functions.getHttpsCallable("rotateTableToken").call(payload).await()
    val data = response.data as? Map<*, *> ?: throw IllegalStateException("Empty table token response.")
    Result.success(
      RotatedTableTokenResult(
        tableId = data["tableId"] as? String ?: "",
        tableNumber = data["tableNumber"] as? String ?: tableNumber,
        rawToken = data["rawToken"] as? String ?: "",
        qrPayload = data["qrPayload"] as? String ?: "",
        tokenVersion = (data["tokenVersion"] as? Number)?.toInt() ?: 1,
        expiresAtMillis = (data["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
      )
    )
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun updateTaxSettings(settings: TaxSettings): Result<Unit> = try {
    val payload = hashMapOf(
      "gstEnabled" to settings.gstEnabled,
      "cgstBps" to settings.cgstBps.coerceIn(0, 2800),
      "sgstBps" to settings.sgstBps.coerceIn(0, 2800),
      "taxInclusive" to settings.taxInclusive,
      "gstin" to settings.gstin.trim().uppercase(),
      "takeawayPackagingPaise" to settings.takeawayPackagingPaise.coerceIn(0L, 50000L),
      "qrDefaultTtlHours" to settings.qrDefaultTtlHours.coerceIn(1, 720),
      "cafeName" to settings.cafeName.trim(),
      "supportPhone" to settings.supportPhone.trim(),
      "supportEmail" to settings.supportEmail.trim(),
      "openingHours" to settings.openingHours.trim(),
    )
    functions.getHttpsCallable("updateTaxSettings").call(payload).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun manageStaffAccount(
    targetEmail: String,
    displayName: String,
    role: StaffRole,
    active: Boolean,
    permissions: StaffPermissions,
  ): Result<Unit> = try {
    val payload = hashMapOf(
      "email" to targetEmail.trim().lowercase(),
      "displayName" to displayName.trim(),
      "role" to role.name,
      "active" to active,
      "permissions" to permissions.toMap(),
    )
    functions.getHttpsCallable("manageStaffAccount").call(payload).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  suspend fun sendBroadcastNotification(title: String, body: String): Result<Unit> = try {
    val payload = hashMapOf("title" to title.trim(), "body" to body.trim())
    functions.getHttpsCallable("sendBroadcastNotification").call(payload).await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }
}
