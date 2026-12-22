package com.rajveercafe.core.database

import android.content.Context
import android.content.SharedPreferences
import com.rajveercafe.core.common.CartItem
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.ProductAddOn
import com.rajveercafe.core.common.ProductVariant
import com.rajveercafe.core.common.TableTokenValidator
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists offline-only draft carts and pending checkout/payment idempotency keys.
 * Retries after network timeouts MUST reuse the exact same persisted idempotency key
 * until a definitive server confirmation or non-retryable rejection is received.
 */
class DraftStore(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun saveCartDraft(items: List<CartItem>, orderType: OrderType, tableId: String, tableNumber: String, couponCode: String) {
    val array = JSONArray()
    items.forEach { item ->
      val obj = JSONObject().apply {
        put("lineId", item.lineId)
        put("productId", item.productId)
        put("productName", item.productName)
        put("unitBasePricePaise", item.unitBasePricePaise)
        put("quantity", item.quantity)
        put("veg", item.veg)
        put("imageUrl", item.imageUrl)
        put("notes", item.notes)
        item.variant?.let { v ->
          put("variant", JSONObject().apply {
            put("id", v.id)
            put("name", v.name)
            put("priceDeltaPaise", v.priceDeltaPaise)
          })
        }
        val addOnsJson = JSONArray()
        item.selectedAddOns.forEach { a ->
          addOnsJson.put(JSONObject().apply {
            put("id", a.id)
            put("name", a.name)
            put("pricePaise", a.pricePaise)
            put("available", a.available)
          })
        }
        put("addOns", addOnsJson)
      }
      array.put(obj)
    }

    prefs.edit()
      .putString(KEY_CART_ITEMS, array.toString())
      .putString(KEY_ORDER_TYPE, orderType.name)
      .putString(KEY_TABLE_ID, tableId)
      .putString(KEY_TABLE_NUMBER, tableNumber)
      .putString(KEY_COUPON_CODE, couponCode)
      .putLong(KEY_DRAFT_SAVED_AT, System.currentTimeMillis())
      .apply()
  }

  fun loadCartDraft(): CartDraftSnapshot {
    val raw = prefs.getString(KEY_CART_ITEMS, null) ?: return CartDraftSnapshot()
    val items = try {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.getJSONObject(i)
          val variantObj = obj.optJSONObject("variant")
          val variant = variantObj?.let {
            ProductVariant(
              id = it.optString("id"),
              name = it.optString("name"),
              priceDeltaPaise = it.optLong("priceDeltaPaise"),
            )
          }
          val addOnsArray = obj.optJSONArray("addOns")
          val addOns = buildList {
            if (addOnsArray != null) {
              for (j in 0 until addOnsArray.length()) {
                val a = addOnsArray.getJSONObject(j)
                add(
                  ProductAddOn(
                    id = a.optString("id"),
                    name = a.optString("name"),
                    pricePaise = a.optLong("pricePaise"),
                    available = a.optBoolean("available", true),
                  )
                )
              }
            }
          }
          add(
            CartItem(
              lineId = obj.optString("lineId"),
              productId = obj.optString("productId"),
              productName = obj.optString("productName"),
              unitBasePricePaise = obj.optLong("unitBasePricePaise"),
              variant = variant,
              selectedAddOns = addOns,
              quantity = obj.optInt("quantity", 1),
              veg = obj.optBoolean("veg", true),
              imageUrl = obj.optString("imageUrl"),
              notes = obj.optString("notes"),
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
    return CartDraftSnapshot(
      items = items,
      orderType = OrderType.fromRaw(prefs.getString(KEY_ORDER_TYPE, OrderType.TAKEAWAY.name)),
      tableId = prefs.getString(KEY_TABLE_ID, "") ?: "",
      tableNumber = prefs.getString(KEY_TABLE_NUMBER, "") ?: "",
      couponCode = prefs.getString(KEY_COUPON_CODE, "") ?: "",
      savedAtMillis = prefs.getLong(KEY_DRAFT_SAVED_AT, 0L),
    )
  }

  fun clearCartDraft() {
    prefs.edit()
      .remove(KEY_CART_ITEMS)
      .remove(KEY_COUPON_CODE)
      .remove(KEY_DRAFT_SAVED_AT)
      .apply()
  }

  fun getOrCreateOrderIdempotencyKey(): String {
    val existing = prefs.getString(KEY_ORDER_IDEMPOTENCY, null)
    if (!existing.isNullOrBlank()) return existing
    val created = TableTokenValidator.newIdempotencyKey("ord")
    prefs.edit().putString(KEY_ORDER_IDEMPOTENCY, created).apply()
    return created
  }

  fun clearOrderIdempotencyKey() {
    prefs.edit().remove(KEY_ORDER_IDEMPOTENCY).apply()
  }

  fun getOrCreatePaymentIdempotencyKey(orderId: String): String {
    val key = "${KEY_PAYMENT_IDEMPOTENCY_PREFIX}$orderId"
    val existing = prefs.getString(key, null)
    if (!existing.isNullOrBlank()) return existing
    val created = TableTokenValidator.newIdempotencyKey("pay")
    prefs.edit().putString(key, created).apply()
    return created
  }

  fun clearPaymentIdempotencyKey(orderId: String) {
    prefs.edit().remove("${KEY_PAYMENT_IDEMPOTENCY_PREFIX}$orderId").apply()
  }

  fun savePendingVerification(state: PendingVerificationState) {
    val tsArray = JSONArray()
    state.otpSendTimestamps.forEach { tsArray.put(it) }
    prefs.edit()
      .putString(KEY_PENDING_UID, state.uid)
      .putString(KEY_PENDING_FULL_NAME, state.fullName)
      .putString(KEY_PENDING_EMAIL, state.email)
      .putString(KEY_PENDING_PHONE, state.pendingPhone)
      .putBoolean(KEY_PENDING_IS_REGISTRATION, state.isRegistration)
      .putString(KEY_PENDING_VERIFICATION_ID, state.verificationId)
      .putLong(KEY_PENDING_OTP_COOLDOWN_UNTIL, state.otpCooldownUntilMillis)
      .putString(KEY_PENDING_OTP_TIMESTAMPS, tsArray.toString())
      .apply()
  }

  fun loadPendingVerification(expectedUid: String? = null): PendingVerificationState? {
    val savedUid = prefs.getString(KEY_PENDING_UID, null)
    val savedPhone = prefs.getString(KEY_PENDING_PHONE, null)
    val savedVerId = prefs.getString(KEY_PENDING_VERIFICATION_ID, null)
    if (savedUid == null && savedPhone == null && savedVerId == null) return null
    if (expectedUid != null && !savedUid.isNullOrBlank() && savedUid != expectedUid) return null
    val rawTs = prefs.getString(KEY_PENDING_OTP_TIMESTAMPS, null)
    val timestamps = try {
      if (rawTs.isNullOrBlank()) emptyList()
      else {
        val arr = JSONArray(rawTs)
        buildList {
          for (i in 0 until arr.length()) add(arr.optLong(i))
        }.filter { it > 0L }
      }
    } catch (_: Exception) {
      emptyList()
    }
    return PendingVerificationState(
      uid = savedUid.orEmpty(),
      fullName = prefs.getString(KEY_PENDING_FULL_NAME, "").orEmpty(),
      email = prefs.getString(KEY_PENDING_EMAIL, "").orEmpty(),
      pendingPhone = savedPhone.orEmpty().ifBlank { "+91" },
      isRegistration = prefs.getBoolean(KEY_PENDING_IS_REGISTRATION, true),
      verificationId = savedVerId.orEmpty(),
      otpCooldownUntilMillis = prefs.getLong(KEY_PENDING_OTP_COOLDOWN_UNTIL, 0L),
      otpSendTimestamps = timestamps,
    )
  }

  fun clearPendingVerification() {
    prefs.edit()
      .remove(KEY_PENDING_UID)
      .remove(KEY_PENDING_FULL_NAME)
      .remove(KEY_PENDING_EMAIL)
      .remove(KEY_PENDING_PHONE)
      .remove(KEY_PENDING_IS_REGISTRATION)
      .remove(KEY_PENDING_VERIFICATION_ID)
      .remove(KEY_PENDING_OTP_COOLDOWN_UNTIL)
      .remove(KEY_PENDING_EMAIL_COOLDOWN_UNTIL)
      .remove(KEY_PENDING_OTP_TIMESTAMPS)
      .apply()
  }

  companion object {
    private const val PREFS_NAME = "rajveer_cafe_drafts"
    private const val KEY_CART_ITEMS = "cart_items"
    private const val KEY_ORDER_TYPE = "order_type"
    private const val KEY_TABLE_ID = "table_id"
    private const val KEY_TABLE_NUMBER = "table_number"
    private const val KEY_COUPON_CODE = "coupon_code"
    private const val KEY_DRAFT_SAVED_AT = "draft_saved_at"
    private const val KEY_ORDER_IDEMPOTENCY = "pending_order_idempotency"
    private const val KEY_PAYMENT_IDEMPOTENCY_PREFIX = "pending_pay_idempotency_"
    private const val KEY_PENDING_UID = "pending_auth_uid"
    private const val KEY_PENDING_FULL_NAME = "pending_auth_full_name"
    private const val KEY_PENDING_EMAIL = "pending_auth_email"
    private const val KEY_PENDING_PHONE = "pending_auth_phone"
    private const val KEY_PENDING_IS_REGISTRATION = "pending_auth_is_registration"
    private const val KEY_PENDING_VERIFICATION_ID = "pending_auth_verification_id"
    private const val KEY_PENDING_OTP_COOLDOWN_UNTIL = "pending_otp_cooldown_until"
    private const val KEY_PENDING_EMAIL_COOLDOWN_UNTIL = "pending_email_cooldown_until"
    private const val KEY_PENDING_OTP_TIMESTAMPS = "pending_otp_timestamps"
  }
}

data class PendingVerificationState(
  val uid: String = "",
  val fullName: String = "",
  val email: String = "",
  val pendingPhone: String = "+91",
  val isRegistration: Boolean = true,
  val verificationId: String = "",
  val otpCooldownUntilMillis: Long = 0L,
  val otpSendTimestamps: List<Long> = emptyList(),
)

data class CartDraftSnapshot(
  val items: List<CartItem> = emptyList(),
  val orderType: OrderType = OrderType.TAKEAWAY,
  val tableId: String = "",
  val tableNumber: String = "",
  val couponCode: String = "",
  val savedAtMillis: Long = 0L,
)
