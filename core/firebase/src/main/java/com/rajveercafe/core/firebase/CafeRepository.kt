package com.rajveercafe.core.firebase

import android.net.Uri
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.rajveercafe.core.common.AuditLogEntry
import com.rajveercafe.core.common.CafeBanner
import com.rajveercafe.core.common.CafeNotification
import com.rajveercafe.core.common.CafeOrder
import com.rajveercafe.core.common.Coupon
import com.rajveercafe.core.common.CouponType
import com.rajveercafe.core.common.DiningTable
import com.rajveercafe.core.common.MenuCategory
import com.rajveercafe.core.common.MenuProduct
import com.rajveercafe.core.common.OrderLineItem
import com.rajveercafe.core.common.OrderStatus
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PaymentEntryType
import com.rajveercafe.core.common.PaymentMethod
import com.rajveercafe.core.common.PaymentRecord
import com.rajveercafe.core.common.PaymentStatus
import com.rajveercafe.core.common.ProductAddOn
import com.rajveercafe.core.common.ProductVariant
import com.rajveercafe.core.common.StaffMember
import com.rajveercafe.core.common.StaffPermissions
import com.rajveercafe.core.common.StaffRole
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.common.UserProfile
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_ADMINS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_AUDIT_LOGS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_BANNERS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_CATEGORIES
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_COUPONS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_NOTIFICATIONS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_ORDERS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_PAYMENTS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_PRODUCTS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_SETTINGS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_STAFF
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_TABLES
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.COLLECTION_USERS
import com.rajveercafe.core.firebase.FirebaseClientProvider.Companion.DOC_TAX_SETTINGS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Real-time Firestore + Storage repository for Rajveer Cafe.
 * - Uses ServerTimestampBehavior.ESTIMATE on all snapshot reads.
 * - Writes FieldValue.serverTimestamp() on all timestamps.
 * - Strips nulls from write maps so Firestore CEL validation passes cleanly.
 * - NEVER bypasses server-owned collections (orders/payments/admins/staff/audit_logs/settings writes go via Cloud Functions).
 */
class CafeRepository(private val client: FirebaseClientProvider) {

  private val db = client.firestore
  private val auth = client.auth
  private val storage = client.storage

  private fun requireUserId(): String =
    auth.currentUser?.uid?.takeIf { it.isNotBlank() }
      ?: throw IllegalStateException("Authentication required before accessing Rajveer Cafe data.")

  private fun DocumentSnapshot.estimateLong(field: String): Long =
    getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
      ?: (get(field) as? Number)?.toLong() ?: 0L

  private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String? = null): Flow<T> =
    catch { error ->
      val fsError = error.unwrapFirestoreError()
      if (fsError == null && error is CancellationException) throw error
      if (expectedUid == null || auth.currentUser?.uid == expectedUid) {
        handleFirestoreError(fsError ?: error, op, path)
      }
      throw error
    }

  // ------------------------- PUBLIC CATALOG (Real-time sync) -------------------------

  fun observeCategories(activeOnly: Boolean = true): Flow<List<MenuCategory>> {
    val query: Query = if (activeOnly) {
      db.collection(COLLECTION_CATEGORIES).whereEqualTo("active", true)
    } else {
      db.collection(COLLECTION_CATEGORIES)
    }
    return query.snapshots()
      .map { snap ->
        snap.documents.map { doc ->
          MenuCategory(
            id = doc.id,
            name = doc.getString("name").orEmpty(),
            subtitle = doc.getString("subtitle").orEmpty(),
            sortOrder = (doc.get("sortOrder") as? Number)?.toInt() ?: 0,
            active = doc.getBoolean("active") ?: true,
            imageUrl = doc.getString("imageUrl").orEmpty(),
          )
        }.sortedBy { it.sortOrder }
      }
      .logAndRethrow(OperationType.LIST, COLLECTION_CATEGORIES)
  }

  fun observeProducts(availableOnly: Boolean = false): Flow<List<MenuProduct>> {
    val query: Query = if (availableOnly) {
      db.collection(COLLECTION_PRODUCTS).whereEqualTo("available", true)
    } else {
      db.collection(COLLECTION_PRODUCTS)
    }
    return query.snapshots()
      .map { snap -> snap.documents.map(::parseProduct).sortedBy { it.name } }
      .logAndRethrow(OperationType.LIST, COLLECTION_PRODUCTS)
  }

  fun observeBanners(activeOnly: Boolean = true): Flow<List<CafeBanner>> {
    val query: Query = if (activeOnly) {
      db.collection(COLLECTION_BANNERS).whereEqualTo("active", true)
    } else {
      db.collection(COLLECTION_BANNERS)
    }
    return query.snapshots()
      .map { snap ->
        snap.documents.map { doc ->
          CafeBanner(
            id = doc.id,
            title = doc.getString("title").orEmpty(),
            subtitle = doc.getString("subtitle").orEmpty(),
            couponCode = doc.getString("couponCode").orEmpty(),
            imageUrl = doc.getString("imageUrl").orEmpty(),
            active = doc.getBoolean("active") ?: true,
            sortOrder = (doc.get("sortOrder") as? Number)?.toInt() ?: 0,
          )
        }.sortedBy { it.sortOrder }
      }
      .logAndRethrow(OperationType.LIST, COLLECTION_BANNERS)
  }

  fun observeTaxSettings(): Flow<TaxSettings> =
    db.collection(COLLECTION_SETTINGS).document(DOC_TAX_SETTINGS)
      .snapshots()
      .map { doc ->
        if (!doc.exists()) TaxSettings()
        else TaxSettings(
          gstEnabled = doc.getBoolean("gstEnabled") ?: true,
          cgstBps = (doc.get("cgstBps") as? Number)?.toInt() ?: 250,
          sgstBps = (doc.get("sgstBps") as? Number)?.toInt() ?: 250,
          taxInclusive = doc.getBoolean("taxInclusive") ?: false,
          gstin = doc.getString("gstin").orEmpty(),
          takeawayPackagingPaise = (doc.get("takeawayPackagingPaise") as? Number)?.toLong() ?: 1500L,
          qrDefaultTtlHours = (doc.get("qrDefaultTtlHours") as? Number)?.toInt() ?: 24,
          cafeName = doc.getString("cafeName").orEmpty().ifBlank { "Rajveer Cafe" },
          supportPhone = doc.getString("supportPhone").orEmpty(),
          supportEmail = doc.getString("supportEmail").orEmpty(),
          openingHours = doc.getString("openingHours").orEmpty().ifBlank { "08:00 AM – 10:30 PM" },
        )
      }
      .logAndRethrow(OperationType.GET, "$COLLECTION_SETTINGS/$DOC_TAX_SETTINGS")

  fun observeActiveCoupons(): Flow<List<Coupon>> =
    db.collection(COLLECTION_COUPONS).whereEqualTo("active", true)
      .snapshots()
      .map { snap -> snap.documents.map(::parseCoupon) }
      .logAndRethrow(OperationType.LIST, COLLECTION_COUPONS)

  // ------------------------- CUSTOMER PROFILE & ORDERS -------------------------

  fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
    require(uid.isNotBlank()) { "UID required" }
    emitAll(
      db.collection(COLLECTION_USERS).document(uid)
        .snapshots()
        .map { doc -> if (!doc.exists()) null else parseUserProfile(doc) }
        .logAndRethrow(OperationType.GET, "$COLLECTION_USERS/$uid", expectedUid = uid)
    )
  }

  /**
   * Saves only permitted non-privileged customer profile fields.
   * Email is saved strictly as a profile field; verification flags (emailVerified/phoneVerified/phoneNumber)
   * are NEVER writable by clients.
   */
  suspend fun upsertCustomerProfile(
    displayName: String,
    preferredOrderType: OrderType = OrderType.TAKEAWAY,
    email: String? = null,
    fcmToken: String? = null,
  ): Result<Unit> {
    var path = "$COLLECTION_USERS/unauthenticated"
    return try {
      val uid = requireUserId()
      path = "$COLLECTION_USERS/$uid"
      val docRef = db.collection(COLLECTION_USERS).document(uid)
      val exists = docRef.get().await().exists()
      val cleanEmail = email?.trim()?.lowercase()?.take(100)
      val base = mutableMapOf<String, Any?>(
        "userId" to uid,
        "displayName" to displayName.trim().take(60),
        "preferredOrderType" to preferredOrderType.name,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (!cleanEmail.isNullOrBlank()) {
        base["email"] = cleanEmail
      }
      if (!exists) {
        base["createdAt"] = FieldValue.serverTimestamp()
      }
      if (!fcmToken.isNullOrBlank()) {
        base["fcmTokens"] = FieldValue.arrayUnion(fcmToken)
      }
      val payload = base.filterValues { it != null }
      if (exists) {
        docRef.update(payload).await()
      } else {
        docRef.set(payload, SetOptions.merge()).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeCustomerOrders(uid: String): Flow<List<CafeOrder>> = flow {
    require(uid.isNotBlank()) { "UID required" }
    emitAll(
      db.collection(COLLECTION_ORDERS)
        .whereEqualTo("customerUid", uid)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snap -> snap.documents.map(::parseOrder) }
        .logAndRethrow(OperationType.LIST, COLLECTION_ORDERS, expectedUid = uid)
    )
  }

  fun observeCustomerNotifications(uid: String): Flow<List<CafeNotification>> = flow {
    require(uid.isNotBlank()) { "UID required" }
    emitAll(
      db.collection(COLLECTION_NOTIFICATIONS)
        .whereEqualTo("recipientUid", uid)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(40)
        .snapshots()
        .map { snap -> snap.documents.map(::parseNotification) }
        .logAndRethrow(OperationType.LIST, COLLECTION_NOTIFICATIONS, expectedUid = uid)
    )
  }

  // ------------------------- ADMIN & STAFF REAL-TIME FEEDS -------------------------

  suspend fun fetchStaffAuthorization(uid: String): Result<StaffMember?> = try {
    require(uid.isNotBlank()) { "UID required" }
    val adminDoc = db.collection(COLLECTION_ADMINS).document(uid).get().await()
    if (adminDoc.exists() && (adminDoc.getBoolean("active") ?: true)) {
      return Result.success(parseStaffMember(adminDoc))
    }
    val staffDoc = db.collection(COLLECTION_STAFF).document(uid).get().await()
    if (staffDoc.exists() && (staffDoc.getBoolean("active") ?: false)) {
      return Result.success(parseStaffMember(staffDoc))
    }
    Result.success(null)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.GET, "$COLLECTION_ADMINS/$uid")
    Result.failure(e)
  }

  fun observeAllOrders(): Flow<List<CafeOrder>> =
    db.collection(COLLECTION_ORDERS)
      .orderBy("createdAt", Query.Direction.DESCENDING)
      .limit(200)
      .snapshots()
      .map { snap -> snap.documents.map(::parseOrder) }
      .logAndRethrow(OperationType.LIST, COLLECTION_ORDERS)

  fun observeAllPayments(): Flow<List<PaymentRecord>> =
    db.collection(COLLECTION_PAYMENTS)
      .orderBy("createdAt", Query.Direction.DESCENDING)
      .limit(200)
      .snapshots()
      .map { snap -> snap.documents.map(::parsePayment) }
      .logAndRethrow(OperationType.LIST, COLLECTION_PAYMENTS)

  fun observeTables(): Flow<List<DiningTable>> =
    db.collection(COLLECTION_TABLES)
      .snapshots()
      .map { snap -> snap.documents.map(::parseTable).sortedBy { it.tableNumber } }
      .logAndRethrow(OperationType.LIST, COLLECTION_TABLES)

  fun observeAllCoupons(): Flow<List<Coupon>> =
    db.collection(COLLECTION_COUPONS)
      .snapshots()
      .map { snap -> snap.documents.map(::parseCoupon).sortedBy { it.code } }
      .logAndRethrow(OperationType.LIST, COLLECTION_COUPONS)

  fun observeAllCustomers(): Flow<List<UserProfile>> =
    db.collection(COLLECTION_USERS)
      .limit(200)
      .snapshots()
      .map { snap -> snap.documents.map(::parseUserProfile) }
      .logAndRethrow(OperationType.LIST, COLLECTION_USERS)

  fun observeAllStaff(): Flow<List<StaffMember>> =
    db.collection(COLLECTION_STAFF)
      .snapshots()
      .map { snap -> snap.documents.map(::parseStaffMember).sortedBy { it.displayName } }
      .logAndRethrow(OperationType.LIST, COLLECTION_STAFF)

  fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
    db.collection(COLLECTION_AUDIT_LOGS)
      .orderBy("createdAt", Query.Direction.DESCENDING)
      .limit(150)
      .snapshots()
      .map { snap ->
        snap.documents.map { doc ->
          AuditLogEntry(
            id = doc.id,
            actorUid = doc.getString("actorUid").orEmpty(),
            actorName = doc.getString("actorName").orEmpty(),
            actorRole = doc.getString("actorRole").orEmpty(),
            action = doc.getString("action").orEmpty(),
            targetPath = doc.getString("targetPath").orEmpty(),
            summary = doc.getString("summary").orEmpty(),
            createdAtMillis = doc.estimateLong("createdAt"),
          )
        }
      }
      .logAndRethrow(OperationType.LIST, COLLECTION_AUDIT_LOGS)

  // ------------------------- ADMIN CATALOG CRUD -------------------------

  suspend fun saveCategory(category: MenuCategory): Result<String> = try {
    requireUserId()
    val col = db.collection(COLLECTION_CATEGORIES)
    val docRef = if (category.id.isBlank()) col.document() else col.document(category.id)
    val payload = mapOf(
      "name" to category.name.trim(),
      "subtitle" to category.subtitle.trim(),
      "sortOrder" to category.sortOrder,
      "active" to category.active,
      "imageUrl" to category.imageUrl.trim(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (category.id.isBlank()) {
      docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
    } else {
      docRef.set(payload, SetOptions.merge()).await()
    }
    Result.success(docRef.id)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_CATEGORIES/${category.id}")
    Result.failure(e)
  }

  suspend fun saveProduct(product: MenuProduct): Result<String> = try {
    requireUserId()
    val col = db.collection(COLLECTION_PRODUCTS)
    val docRef = if (product.id.isBlank()) col.document() else col.document(product.id)
    val payload = mapOf(
      "categoryId" to product.categoryId,
      "name" to product.name.trim(),
      "description" to product.description.trim(),
      "basePricePaise" to product.basePricePaise.coerceAtLeast(0L),
      "veg" to product.veg,
      "featured" to product.featured,
      "available" to product.available,
      "imageUrl" to product.imageUrl.trim(),
      "prepMinutes" to product.prepMinutes.coerceIn(1, 120),
      "variants" to product.variants.map {
        mapOf("id" to it.id, "name" to it.name, "priceDeltaPaise" to it.priceDeltaPaise)
      },
      "addOns" to product.addOns.map {
        mapOf("id" to it.id, "name" to it.name, "pricePaise" to it.pricePaise, "available" to it.available)
      },
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (product.id.isBlank()) {
      docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
    } else {
      docRef.set(payload, SetOptions.merge()).await()
    }
    Result.success(docRef.id)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_PRODUCTS/${product.id}")
    Result.failure(e)
  }

  suspend fun deleteProduct(productId: String): Result<Unit> = try {
    requireUserId()
    db.collection(COLLECTION_PRODUCTS).document(productId).delete().await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_PRODUCTS/$productId")
    Result.failure(e)
  }

  suspend fun toggleProductAvailability(productId: String, available: Boolean): Result<Unit> = try {
    requireUserId()
    db.collection(COLLECTION_PRODUCTS).document(productId)
      .update(mapOf("available" to available, "updatedAt" to FieldValue.serverTimestamp()))
      .await()
    Result.success(Unit)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.UPDATE, "$COLLECTION_PRODUCTS/$productId")
    Result.failure(e)
  }

  suspend fun saveCoupon(coupon: Coupon): Result<String> = try {
    requireUserId()
    val col = db.collection(COLLECTION_COUPONS)
    val docRef = if (coupon.id.isBlank()) col.document(coupon.code.uppercase().trim()) else col.document(coupon.id)
    val payload = mapOf(
      "code" to coupon.code.uppercase().trim(),
      "description" to coupon.description.trim(),
      "type" to coupon.type.name,
      "value" to coupon.value.coerceAtLeast(0L),
      "minOrderPaise" to coupon.minOrderPaise.coerceAtLeast(0L),
      "maxDiscountPaise" to coupon.maxDiscountPaise.coerceAtLeast(0L),
      "validFromMillis" to coupon.validFromMillis,
      "validUntilMillis" to coupon.validUntilMillis,
      "maxUses" to coupon.maxUses.coerceAtLeast(1),
      "usedCount" to coupon.usedCount.coerceAtLeast(0),
      "active" to coupon.active,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (coupon.id.isBlank()) {
      docRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
    } else {
      docRef.set(payload, SetOptions.merge()).await()
    }
    Result.success(docRef.id)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_COUPONS/${coupon.id}")
    Result.failure(e)
  }

  suspend fun saveBanner(banner: CafeBanner): Result<String> = try {
    requireUserId()
    val col = db.collection(COLLECTION_BANNERS)
    val docRef = if (banner.id.isBlank()) col.document() else col.document(banner.id)
    val payload = mapOf(
      "title" to banner.title.trim(),
      "subtitle" to banner.subtitle.trim(),
      "couponCode" to banner.couponCode.uppercase().trim(),
      "imageUrl" to banner.imageUrl.trim(),
      "active" to banner.active,
      "sortOrder" to banner.sortOrder,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    docRef.set(payload, SetOptions.merge()).await()
    Result.success(docRef.id)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_BANNERS/${banner.id}")
    Result.failure(e)
  }

  /**
   * Uploads a product/banner image selected via zero-permission Android Photo Picker
   * to Firebase Storage under menu_images/.
   */
  suspend fun uploadMenuImage(localUri: Uri, filePrefix: String = "product"): Result<String> = try {
    requireUserId()
    val ref = storage.reference.child("menu_images/${filePrefix}_${System.currentTimeMillis()}.jpg")
    ref.putFile(localUri).await()
    val downloadUrl = ref.downloadUrl.await().toString()
    Result.success(downloadUrl)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  // ------------------------- PARSERS -------------------------

  private fun parseUserProfile(doc: DocumentSnapshot): UserProfile {
    @Suppress("UNCHECKED_CAST")
    val tokens = (doc.get("fcmTokens") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
    return UserProfile(
      uid = doc.id,
      displayName = doc.getString("displayName").orEmpty(),
      email = doc.getString("email").orEmpty(),
      phoneNumber = doc.getString("phoneNumber").orEmpty(),
      emailVerified = doc.getBoolean("emailVerified") ?: false,
      phoneVerified = doc.getBoolean("phoneVerified") ?: false,
      accountDisabled = doc.getBoolean("accountDisabled") ?: false,
      preferredOrderType = OrderType.fromRaw(doc.getString("preferredOrderType")),
      fcmTokens = tokens,
      createdAtMillis = doc.estimateLong("createdAt"),
      updatedAtMillis = doc.estimateLong("updatedAt"),
    )
  }

  private fun parseStaffMember(doc: DocumentSnapshot): StaffMember {
    val role = StaffRole.fromRaw(doc.getString("role")) ?: StaffRole.STAFF
    val defaults = StaffPermissions.forRole(role)
    val permsMap = doc.get("permissions") as? Map<*, *>
    val permissions = if (permsMap == null) defaults else StaffPermissions(
      manageOrders = permsMap["manageOrders"] as? Boolean ?: defaults.manageOrders,
      confirmPayments = permsMap["confirmPayments"] as? Boolean ?: defaults.confirmPayments,
      manageMenu = permsMap["manageMenu"] as? Boolean ?: defaults.manageMenu,
      manageTables = permsMap["manageTables"] as? Boolean ?: defaults.manageTables,
      manageCoupons = permsMap["manageCoupons"] as? Boolean ?: defaults.manageCoupons,
      manageBanners = permsMap["manageBanners"] as? Boolean ?: defaults.manageBanners,
      viewReports = permsMap["viewReports"] as? Boolean ?: defaults.viewReports,
      manageTaxSettings = permsMap["manageTaxSettings"] as? Boolean ?: defaults.manageTaxSettings,
      manageCustomers = permsMap["manageCustomers"] as? Boolean ?: defaults.manageCustomers,
      manageStaff = permsMap["manageStaff"] as? Boolean ?: defaults.manageStaff,
      voidPaidOrder = permsMap["voidPaidOrder"] as? Boolean ?: defaults.voidPaidOrder,
      viewAuditLogs = permsMap["viewAuditLogs"] as? Boolean ?: defaults.viewAuditLogs,
    )
    return StaffMember(
      uid = doc.id,
      displayName = doc.getString("displayName").orEmpty(),
      email = doc.getString("email").orEmpty(),
      role = role,
      active = doc.getBoolean("active") ?: true,
      permissions = permissions,
      updatedAtMillis = doc.estimateLong("updatedAt"),
    )
  }

  private fun parseProduct(doc: DocumentSnapshot): MenuProduct {
    val variantsRaw = doc.get("variants") as? List<*> ?: emptyList<Any>()
    val variants = variantsRaw.mapNotNull { entry ->
      val map = entry as? Map<*, *> ?: return@mapNotNull null
      ProductVariant(
        id = map["id"] as? String ?: "",
        name = map["name"] as? String ?: "",
        priceDeltaPaise = (map["priceDeltaPaise"] as? Number)?.toLong() ?: 0L,
      )
    }
    val addOnsRaw = doc.get("addOns") as? List<*> ?: emptyList<Any>()
    val addOns = addOnsRaw.mapNotNull { entry ->
      val map = entry as? Map<*, *> ?: return@mapNotNull null
      ProductAddOn(
        id = map["id"] as? String ?: "",
        name = map["name"] as? String ?: "",
        pricePaise = (map["pricePaise"] as? Number)?.toLong() ?: 0L,
        available = map["available"] as? Boolean ?: true,
      )
    }
    return MenuProduct(
      id = doc.id,
      categoryId = doc.getString("categoryId").orEmpty(),
      name = doc.getString("name").orEmpty(),
      description = doc.getString("description").orEmpty(),
      basePricePaise = (doc.get("basePricePaise") as? Number)?.toLong() ?: 0L,
      veg = doc.getBoolean("veg") ?: true,
      featured = doc.getBoolean("featured") ?: false,
      available = doc.getBoolean("available") ?: true,
      imageUrl = doc.getString("imageUrl").orEmpty(),
      prepMinutes = (doc.get("prepMinutes") as? Number)?.toInt() ?: 8,
      variants = variants,
      addOns = addOns,
    )
  }

  private fun parseTable(doc: DocumentSnapshot): DiningTable = DiningTable(
    id = doc.id,
    tableNumber = doc.getString("tableNumber").orEmpty(),
    label = doc.getString("label").orEmpty(),
    capacity = (doc.get("capacity") as? Number)?.toInt() ?: 4,
    active = doc.getBoolean("active") ?: true,
    tokenHash = doc.getString("tokenHash").orEmpty(),
    tokenVersion = (doc.get("tokenVersion") as? Number)?.toInt() ?: 1,
    tokenExpiresAtMillis = doc.estimateLong("tokenExpiresAt"),
    rotatedBy = doc.getString("rotatedBy").orEmpty(),
  )

  private fun parseCoupon(doc: DocumentSnapshot): Coupon = Coupon(
    id = doc.id,
    code = doc.getString("code").orEmpty(),
    description = doc.getString("description").orEmpty(),
    type = CouponType.fromRaw(doc.getString("type")),
    value = (doc.get("value") as? Number)?.toLong() ?: 0L,
    minOrderPaise = (doc.get("minOrderPaise") as? Number)?.toLong() ?: 0L,
    maxDiscountPaise = (doc.get("maxDiscountPaise") as? Number)?.toLong() ?: 0L,
    validFromMillis = (doc.get("validFromMillis") as? Number)?.toLong() ?: 0L,
    validUntilMillis = (doc.get("validUntilMillis") as? Number)?.toLong() ?: 0L,
    maxUses = (doc.get("maxUses") as? Number)?.toInt() ?: 100,
    usedCount = (doc.get("usedCount") as? Number)?.toInt() ?: 0,
    active = doc.getBoolean("active") ?: true,
  )

  private fun parseOrder(doc: DocumentSnapshot): CafeOrder {
    val itemsRaw = doc.get("items") as? List<*> ?: emptyList<Any>()
    val items = itemsRaw.mapNotNull { entry ->
      val m = entry as? Map<*, *> ?: return@mapNotNull null
      val addOns = (m["addOnNames"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
      OrderLineItem(
        productId = m["productId"] as? String ?: "",
        productName = m["productName"] as? String ?: "",
        variantName = m["variantName"] as? String ?: "",
        addOnNames = addOns,
        quantity = (m["quantity"] as? Number)?.toInt() ?: 1,
        unitPricePaise = (m["unitPricePaise"] as? Number)?.toLong() ?: 0L,
        lineTotalPaise = (m["lineTotalPaise"] as? Number)?.toLong() ?: 0L,
        notes = m["notes"] as? String ?: "",
      )
    }
    return CafeOrder(
      id = doc.id,
      orderCode = doc.getString("orderCode").orEmpty(),
      customerUid = doc.getString("customerUid").orEmpty(),
      customerName = doc.getString("customerName").orEmpty(),
      customerPhone = doc.getString("customerPhone").orEmpty(),
      orderType = OrderType.fromRaw(doc.getString("orderType")),
      tableId = doc.getString("tableId").orEmpty(),
      tableNumber = doc.getString("tableNumber").orEmpty(),
      pickupToken = doc.getString("pickupToken").orEmpty(),
      items = items,
      couponCode = doc.getString("couponCode").orEmpty(),
      subtotalPaise = (doc.get("subtotalPaise") as? Number)?.toLong() ?: 0L,
      discountPaise = (doc.get("discountPaise") as? Number)?.toLong() ?: 0L,
      taxablePaise = (doc.get("taxablePaise") as? Number)?.toLong() ?: 0L,
      cgstPaise = (doc.get("cgstPaise") as? Number)?.toLong() ?: 0L,
      sgstPaise = (doc.get("sgstPaise") as? Number)?.toLong() ?: 0L,
      packagingFeePaise = (doc.get("packagingFeePaise") as? Number)?.toLong() ?: 0L,
      grandTotalPaise = (doc.get("grandTotalPaise") as? Number)?.toLong() ?: 0L,
      taxInclusive = doc.getBoolean("taxInclusive") ?: false,
      status = OrderStatus.fromRaw(doc.getString("status")),
      version = (doc.get("version") as? Number)?.toInt() ?: 1,
      paymentStatus = PaymentStatus.fromRaw(doc.getString("paymentStatus")),
      paymentMethod = doc.getString("paymentMethod").orEmpty(),
      paymentId = doc.getString("paymentId").orEmpty(),
      paidBy = doc.getString("paidBy").orEmpty(),
      cancelReason = doc.getString("cancelReason").orEmpty(),
      idempotencyKey = doc.getString("idempotencyKey").orEmpty(),
      createdAtMillis = doc.estimateLong("createdAt"),
      updatedAtMillis = doc.estimateLong("updatedAt"),
      paidAtMillis = doc.estimateLong("paidAt"),
    )
  }

  private fun parsePayment(doc: DocumentSnapshot): PaymentRecord = PaymentRecord(
    id = doc.id,
    orderId = doc.getString("orderId").orEmpty(),
    orderCode = doc.getString("orderCode").orEmpty(),
    entryType = PaymentEntryType.fromRaw(doc.getString("entryType")),
    method = PaymentMethod.fromRaw(doc.getString("method")),
    amountPaise = (doc.get("amountPaise") as? Number)?.toLong() ?: 0L,
    status = PaymentStatus.fromRaw(doc.getString("status")),
    recordedByUid = doc.getString("recordedByUid").orEmpty(),
    recordedByName = doc.getString("recordedByName").orEmpty(),
    actorRole = doc.getString("actorRole").orEmpty(),
    idempotencyKey = doc.getString("idempotencyKey").orEmpty(),
    reason = doc.getString("reason").orEmpty(),
    createdAtMillis = doc.estimateLong("createdAt"),
  )

  private fun parseNotification(doc: DocumentSnapshot): CafeNotification = CafeNotification(
    id = doc.id,
    recipientUid = doc.getString("recipientUid").orEmpty(),
    title = doc.getString("title").orEmpty(),
    body = doc.getString("body").orEmpty(),
    orderId = doc.getString("orderId").orEmpty(),
    type = doc.getString("type").orEmpty(),
    read = doc.getBoolean("read") ?: false,
    createdAtMillis = doc.estimateLong("createdAt"),
  )
}
