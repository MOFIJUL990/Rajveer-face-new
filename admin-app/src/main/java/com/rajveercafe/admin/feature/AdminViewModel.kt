package com.rajveercafe.admin.feature

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rajveercafe.core.common.AuditLogEntry
import com.rajveercafe.core.common.CafeBanner
import com.rajveercafe.core.common.CafeOrder
import com.rajveercafe.core.common.Coupon
import com.rajveercafe.core.common.DiningTable
import com.rajveercafe.core.common.MenuCategory
import com.rajveercafe.core.common.MenuProduct
import com.rajveercafe.core.common.OrderStatus
import com.rajveercafe.core.common.PaymentMethod
import com.rajveercafe.core.common.PaymentRecord
import com.rajveercafe.core.common.PaymentStatus
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.StaffMember
import com.rajveercafe.core.common.StaffPermissions
import com.rajveercafe.core.common.StaffRole
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.common.UserProfile
import com.rajveercafe.core.database.ConnectivityMonitor
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.CafeFunctionsClient
import com.rajveercafe.core.firebase.CafeRepository
import com.rajveercafe.core.firebase.RotatedTableTokenResult
import com.rajveercafe.core.firebase.unwrapFirestoreError
import com.rajveercafe.core.firebase.userFriendlyMessage
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminDashboardStats(
  val todayOrders: Int = 0,
  val todaySalesPaise: Long = 0L,
  val todayGstPaise: Long = 0L,
  val pendingCount: Int = 0,
  val preparingCount: Int = 0,
  val readyCount: Int = 0,
  val completedCount: Int = 0,
  val cancelledCount: Int = 0,
  val unpaidCount: Int = 0,
)

data class AdminBannerMessage(val text: String, val isError: Boolean = false)

class AdminViewModel(
  val authManager: AuthManager,
  private val repository: CafeRepository,
  private val functionsClient: CafeFunctionsClient,
  private val draftStore: DraftStore,
  connectivityMonitor: ConnectivityMonitor,
  private val uid: String,
) : ViewModel() {

  val isOnline: StateFlow<Boolean> = connectivityMonitor.isOnline
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), connectivityMonitor.isCurrentlyOnline())

  private val _staffAuth = MutableStateFlow<StaffMember?>(null)
  val staffAuth: StateFlow<StaffMember?> = _staffAuth.asStateFlow()

  private val _authChecking = MutableStateFlow(true)
  val authChecking: StateFlow<Boolean> = _authChecking.asStateFlow()

  private val _busy = MutableStateFlow(false)
  val busy: StateFlow<Boolean> = _busy.asStateFlow()

  private val _message = MutableStateFlow<AdminBannerMessage?>(null)
  val message: StateFlow<AdminBannerMessage?> = _message.asStateFlow()

  private val _lastRotatedToken = MutableStateFlow<RotatedTableTokenResult?>(null)
  val lastRotatedToken: StateFlow<RotatedTableTokenResult?> = _lastRotatedToken.asStateFlow()

  val orders: StateFlow<List<CafeOrder>> = repository.observeAllOrders()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      _message.value = AdminBannerMessage(err.userFriendlyMessage("Unable to stream orders."), isError = true)
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val payments: StateFlow<List<PaymentRecord>> = repository.observeAllPayments()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val categories: StateFlow<List<MenuCategory>> = repository.observeCategories(activeOnly = false)
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val products: StateFlow<List<MenuProduct>> = repository.observeProducts(availableOnly = false)
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val tables: StateFlow<List<DiningTable>> = repository.observeTables()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val coupons: StateFlow<List<Coupon>> = repository.observeAllCoupons()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val banners: StateFlow<List<CafeBanner>> = repository.observeBanners(activeOnly = false)
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val taxSettings: StateFlow<TaxSettings> = repository.observeTaxSettings()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(TaxSettings())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TaxSettings())

  val customers: StateFlow<List<UserProfile>> = repository.observeAllCustomers()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val staffList: StateFlow<List<StaffMember>> = repository.observeAllStaff()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val auditLogs: StateFlow<List<AuditLogEntry>> = repository.observeAuditLogs()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  init {
    verifyAuthorization()
  }

  fun verifyAuthorization() {
    viewModelScope.launch {
      _authChecking.value = true
      val res = repository.fetchStaffAuthorization(uid)
      _authChecking.value = false
      res.fold(
        onSuccess = { _staffAuth.value = it },
        onFailure = { err ->
          _staffAuth.value = null
          _message.value = AdminBannerMessage(err.userFriendlyMessage("Authorization check failed."), isError = true)
        }
      )
    }
  }

  fun clearMessage() { _message.value = null }
  fun clearLastRotatedToken() { _lastRotatedToken.value = null }

  fun computeDashboardStats(orderList: List<CafeOrder>): AdminDashboardStats {
    val startOfDay = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val today = orderList.filter { it.createdAtMillis == 0L || it.createdAtMillis >= startOfDay }
    val paidToday = today.filter { it.paymentStatus == PaymentStatus.PAID && it.status != OrderStatus.CANCELLED }
    return AdminDashboardStats(
      todayOrders = today.size,
      todaySalesPaise = paidToday.sumOf { it.grandTotalPaise },
      todayGstPaise = paidToday.sumOf { it.cgstPaise + it.sgstPaise },
      pendingCount = orderList.count { it.status == OrderStatus.PLACED || it.status == OrderStatus.ACCEPTED },
      preparingCount = orderList.count { it.status == OrderStatus.PREPARING },
      readyCount = orderList.count { it.status == OrderStatus.READY },
      completedCount = today.count { it.status == OrderStatus.COMPLETED },
      cancelledCount = today.count { it.status == OrderStatus.CANCELLED },
      unpaidCount = orderList.count { it.status != OrderStatus.CANCELLED && it.paymentStatus == PaymentStatus.PENDING },
    )
  }

  fun transitionOrder(order: CafeOrder, target: OrderStatus, cancelReason: String = "") {
    if (!isOnline.value) {
      _message.value = AdminBannerMessage("Reconnect to the internet to update order status.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.transitionOrderStatus(
        orderId = order.id,
        expectedStatus = order.status,
        expectedVersion = order.version,
        targetStatus = target,
        cancelReason = cancelReason,
      )
      _busy.value = false
      res.fold(
        onSuccess = {
          _message.value = AdminBannerMessage("Order ${order.orderCode} moved to ${target.name}.")
        },
        onFailure = { err ->
          _message.value = AdminBannerMessage(err.userFriendlyMessage("Could not update order status."), isError = true)
        }
      )
    }
  }

  fun confirmCounterPayment(order: CafeOrder, method: PaymentMethod) {
    if (!isOnline.value) {
      _message.value = AdminBannerMessage("Reconnect to confirm counter payment with the server.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      // Persisted paymentIdempotencyKey protects against double-taps and flaky Wi-Fi retries.
      val idempotencyKey = draftStore.getOrCreatePaymentIdempotencyKey(order.id)
      val res = functionsClient.recordCounterPayment(
        orderId = order.id,
        method = method,
        amountPaise = order.grandTotalPaise,
        idempotencyKey = idempotencyKey,
      )
      _busy.value = false
      res.fold(
        onSuccess = { receipt ->
          draftStore.clearPaymentIdempotencyKey(order.id)
          val replayNote = if (receipt.idempotentReplay) " (idempotent replay)" else ""
          _message.value = AdminBannerMessage(
            "Confirmed ${receipt.method.name} payment of ${PricingCalculator.formatInr(receipt.amountPaise)} for ${order.orderCode}$replayNote."
          )
        },
        onFailure = { err ->
          val msg = err.userFriendlyMessage("Payment recording failed.")
          val transient = msg.contains("offline", ignoreCase = true) ||
            msg.contains("UNAVAILABLE", ignoreCase = true) ||
            msg.contains("DEADLINE_EXCEEDED", ignoreCase = true)
          if (!transient && !msg.contains("Cloud service endpoint", ignoreCase = true)) {
            draftStore.clearPaymentIdempotencyKey(order.id)
          }
          _message.value = AdminBannerMessage(msg, isError = true)
        }
      )
    }
  }

  fun reversePayment(order: CafeOrder, reason: String) {
    if (reason.isBlank()) {
      _message.value = AdminBannerMessage("A reason is required to void or reverse a payment.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.reversePayment(order.id, reason)
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Payment reversal recorded for ${order.orderCode}.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Reversal failed."), isError = true) }
      )
    }
  }

  fun saveCategory(category: MenuCategory) {
    viewModelScope.launch {
      _busy.value = true
      val res = repository.saveCategory(category)
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Category '${category.name}' saved.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Category save failed."), isError = true) }
      )
    }
  }

  fun saveProduct(product: MenuProduct, pickedImageUri: Uri? = null) {
    viewModelScope.launch {
      _busy.value = true
      val finalImageUrl = if (pickedImageUri != null) {
        val upload = repository.uploadMenuImage(pickedImageUri, "item")
        if (upload.isFailure) {
          _busy.value = false
          _message.value = AdminBannerMessage(
            upload.exceptionOrNull()?.userFriendlyMessage("Image upload failed — ensure Firebase Storage is enabled.")
              ?: "Image upload failed.",
            isError = true,
          )
          return@launch
        }
        upload.getOrThrow()
      } else {
        product.imageUrl
      }

      val res = repository.saveProduct(product.copy(imageUrl = finalImageUrl))
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Menu item '${product.name}' synced to customers.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Product save failed."), isError = true) }
      )
    }
  }

  fun deleteProduct(productId: String) {
    viewModelScope.launch {
      val res = repository.deleteProduct(productId)
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Product removed.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Delete failed."), isError = true) }
      )
    }
  }

  fun toggleAvailability(product: MenuProduct) {
    viewModelScope.launch {
      val res = repository.toggleProductAvailability(product.id, !product.available)
      res.onFailure { _message.value = AdminBannerMessage(it.userFriendlyMessage(), isError = true) }
    }
  }

  fun rotateTableQr(tableId: String?, tableNumber: String, label: String, capacity: Int, active: Boolean, ttlHours: Int) {
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.upsertTableAndRotateToken(tableId, tableNumber, label, capacity, active, ttlHours)
      _busy.value = false
      res.fold(
        onSuccess = { rotated ->
          _lastRotatedToken.value = rotated
          _message.value = AdminBannerMessage("Table ${rotated.tableNumber} QR rotated to v${rotated.tokenVersion}. Previous QR invalidated.")
        },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("QR rotation failed."), isError = true) }
      )
    }
  }

  fun saveTaxSettings(settings: TaxSettings) {
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.updateTaxSettings(settings)
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("GST & cafe settings updated and audit-logged.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Failed to update tax settings."), isError = true) }
      )
    }
  }

  fun saveCoupon(coupon: Coupon) {
    viewModelScope.launch {
      val res = repository.saveCoupon(coupon)
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Coupon ${coupon.code.uppercase()} saved.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Coupon save failed."), isError = true) }
      )
    }
  }

  fun saveBanner(banner: CafeBanner) {
    viewModelScope.launch {
      val res = repository.saveBanner(banner)
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Banner saved.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Banner save failed."), isError = true) }
      )
    }
  }

  fun manageStaff(email: String, name: String, role: StaffRole, active: Boolean, perms: StaffPermissions) {
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.manageStaffAccount(email, name, role, active, perms)
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Staff permissions updated for $email.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Staff update failed."), isError = true) }
      )
    }
  }

  fun sendBroadcast(title: String, body: String) {
    if (title.isBlank() || body.isBlank()) {
      _message.value = AdminBannerMessage("Enter both a title and message.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.sendBroadcastNotification(title, body)
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = AdminBannerMessage("Broadcast notification queued for customers.") },
        onFailure = { _message.value = AdminBannerMessage(it.userFriendlyMessage("Broadcast failed."), isError = true) }
      )
    }
  }
}
