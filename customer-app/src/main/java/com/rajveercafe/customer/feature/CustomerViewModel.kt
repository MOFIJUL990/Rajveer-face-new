package com.rajveercafe.customer.feature

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rajveercafe.core.common.BillBreakdown
import com.rajveercafe.core.common.CafeBanner
import com.rajveercafe.core.common.CafeNotification
import com.rajveercafe.core.common.CafeOrder
import com.rajveercafe.core.common.CartItem
import com.rajveercafe.core.common.Coupon
import com.rajveercafe.core.common.CouponEvaluation
import com.rajveercafe.core.common.MenuCategory
import com.rajveercafe.core.common.MenuProduct
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.ProductAddOn
import com.rajveercafe.core.common.ProductVariant
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.common.UiState
import com.rajveercafe.core.common.UserProfile
import com.rajveercafe.core.common.VerificationGateResult
import com.rajveercafe.core.common.SequentialAuthFlow
import com.rajveercafe.core.database.ConnectivityMonitor
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.CafeFunctionsClient
import com.rajveercafe.core.firebase.CafeRepository
import com.rajveercafe.core.firebase.PhoneOtpEvent
import com.rajveercafe.core.firebase.ValidatedTableResult
import com.rajveercafe.core.firebase.unwrapFirestoreError
import com.rajveercafe.core.firebase.userFriendlyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerUiMessage(
  val text: String,
  val isError: Boolean = false,
)

class CustomerViewModel(
  val authManager: AuthManager,
  private val repository: CafeRepository,
  private val functionsClient: CafeFunctionsClient,
  private val draftStore: DraftStore,
  connectivityMonitor: ConnectivityMonitor,
  private val currentUid: String?,
) : ViewModel() {

  val isOnline: StateFlow<Boolean> = connectivityMonitor.isOnline
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), connectivityMonitor.isCurrentlyOnline())

  private val _authSnapshot = MutableStateFlow(authManager.currentSnapshot())
  val authSnapshot: StateFlow<AuthSnapshot?> = _authSnapshot.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategoryId = MutableStateFlow<String?>(null)
  val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

  private val draft = draftStore.loadCartDraft()

  private val _cartItems = MutableStateFlow(draft.items)
  val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

  private val _orderType = MutableStateFlow(draft.orderType)
  val orderType: StateFlow<OrderType> = _orderType.asStateFlow()

  private val _verifiedTable = MutableStateFlow<ValidatedTableResult?>(null)
  val verifiedTable: StateFlow<ValidatedTableResult?> = _verifiedTable.asStateFlow()

  private val _tableQrInput = MutableStateFlow("")
  val tableQrInput: StateFlow<String> = _tableQrInput.asStateFlow()

  private val _couponInput = MutableStateFlow(draft.couponCode)
  val couponInput: StateFlow<String> = _couponInput.asStateFlow()

  private val _appliedCoupon = MutableStateFlow<Coupon?>(null)
  val appliedCoupon: StateFlow<Coupon?> = _appliedCoupon.asStateFlow()

  private val _couponMessage = MutableStateFlow<String?>(null)
  val couponMessage: StateFlow<String?> = _couponMessage.asStateFlow()

  private val _busy = MutableStateFlow(false)
  val busy: StateFlow<Boolean> = _busy.asStateFlow()

  private val _message = MutableStateFlow<CustomerUiMessage?>(null)
  val message: StateFlow<CustomerUiMessage?> = _message.asStateFlow()

  private val _lastCreatedOrderId = MutableStateFlow<String?>(null)
  val lastCreatedOrderId: StateFlow<String?> = _lastCreatedOrderId.asStateFlow()

  // Phone OTP linking state
  private val _otpVerificationId = MutableStateFlow<String?>(null)
  val otpVerificationId: StateFlow<String?> = _otpVerificationId.asStateFlow()

  private val _otpCooldownSeconds = MutableStateFlow(0)
  val otpCooldownSeconds: StateFlow<Int> = _otpCooldownSeconds.asStateFlow()
  private var cooldownJob: Job? = null

  private var resendToken: com.google.firebase.auth.PhoneAuthProvider.ForceResendingToken? = null

  // Real-time catalog streams (only subscribed while authenticated when rules require auth)
  val categoriesState: StateFlow<UiState<List<MenuCategory>>> = repository.observeCategories(activeOnly = true)
    .map<List<MenuCategory>, UiState<List<MenuCategory>>> {
      if (it.isEmpty()) UiState.Empty("No menu categories published yet.") else UiState.Success(it)
    }
    .catch { err ->
      val fsErr = err.unwrapFirestoreError()
      if (fsErr == null && err is CancellationException) throw err
      emit(UiState.Error((fsErr ?: err).userFriendlyMessage("Unable to load categories.")))
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val productsState: StateFlow<UiState<List<MenuProduct>>> = repository.observeProducts(availableOnly = false)
    .map<List<MenuProduct>, UiState<List<MenuProduct>>> {
      if (it.isEmpty()) UiState.Empty("Rajveer Cafe menu is being prepared by the team.") else UiState.Success(it)
    }
    .catch { err ->
      val fsErr = err.unwrapFirestoreError()
      if (fsErr == null && err is CancellationException) throw err
      emit(UiState.Error((fsErr ?: err).userFriendlyMessage("Unable to load menu.")))
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

  val bannersState: StateFlow<List<CafeBanner>> = repository.observeBanners(activeOnly = true)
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

  val activeCoupons: StateFlow<List<Coupon>> = repository.observeActiveCoupons()
    .catch { err ->
      if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
      emit(emptyList())
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

  val ordersState: StateFlow<UiState<List<CafeOrder>>> =
    if (currentUid.isNullOrBlank()) {
      MutableStateFlow(UiState.Empty("Sign in to view your orders."))
    } else {
      repository.observeCustomerOrders(currentUid)
        .map<List<CafeOrder>, UiState<List<CafeOrder>>> {
          if (it.isEmpty()) UiState.Empty("You haven't placed an order yet.") else UiState.Success(it)
        }
        .catch { err ->
          val fsErr = err.unwrapFirestoreError()
          if (fsErr == null && err is CancellationException) throw err
          emit(UiState.Error((fsErr ?: err).userFriendlyMessage("Unable to load your orders.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

  val notificationsState: StateFlow<List<CafeNotification>> =
    if (currentUid.isNullOrBlank()) {
      MutableStateFlow(emptyList())
    } else {
      repository.observeCustomerNotifications(currentUid)
        .catch { err ->
          if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
          emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    }

  val userProfile: StateFlow<UserProfile?> =
    if (currentUid.isNullOrBlank()) {
      MutableStateFlow(null)
    } else {
      repository.observeUserProfile(currentUid)
        .catch { err ->
          if (err.unwrapFirestoreError() == null && err is CancellationException) throw err
          emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)
    }

  val billBreakdown: StateFlow<BillBreakdown> = combine(
    _cartItems,
    _orderType,
    taxSettings,
    _appliedCoupon,
  ) { items, type, tax, coupon ->
    PricingCalculator.calculateBill(
      items = items,
      orderType = type,
      taxSettings = tax,
      appliedCoupon = coupon,
    )
  }.stateIn(
    viewModelScope,
    SharingStarted.WhileSubscribed(5000L),
    PricingCalculator.calculateBill(emptyList(), OrderType.TAKEAWAY, TaxSettings()),
  )

  fun clearMessage() { _message.value = null }
  fun clearLastCreatedOrder() { _lastCreatedOrderId.value = null }

  fun setSearchQuery(q: String) { _searchQuery.value = q }
  fun selectCategory(id: String?) { _selectedCategoryId.value = id }

  fun setOrderType(type: OrderType) {
    _orderType.value = type
    persistDraft()
  }

  fun addToCart(
    product: MenuProduct,
    variant: ProductVariant?,
    addOns: List<ProductAddOn>,
    quantity: Int,
    notes: String,
  ) {
    if (!product.available) {
      _message.value = CustomerUiMessage("${product.name} is currently unavailable.", isError = true)
      return
    }
    val addOnKey = addOns.map { it.id }.sorted().joinToString(",")
    val lineKey = "${product.id}|${variant?.id.orEmpty()}|$addOnKey|${notes.trim()}"
    _cartItems.update { current ->
      val idx = current.indexOfFirst { it.lineId == lineKey }
      if (idx >= 0) {
        current.toMutableList().apply {
          this[idx] = this[idx].copy(quantity = (this[idx].quantity + quantity).coerceAtMost(20))
        }
      } else {
        current + CartItem(
          lineId = lineKey,
          productId = product.id,
          productName = product.name,
          unitBasePricePaise = product.basePricePaise,
          variant = variant,
          selectedAddOns = addOns,
          quantity = quantity.coerceIn(1, 20),
          veg = product.veg,
          imageUrl = product.imageUrl,
          notes = notes.trim(),
        )
      }
    }
    persistDraft()
    _message.value = CustomerUiMessage("${product.name} added to cart.")
  }

  fun updateCartQuantity(lineId: String, delta: Int) {
    _cartItems.update { list ->
      list.mapNotNull { item ->
        if (item.lineId != lineId) item
        else {
          val next = item.quantity + delta
          if (next <= 0) null else item.copy(quantity = next.coerceAtMost(20))
        }
      }
    }
    persistDraft()
  }

  fun reorderFromPastOrder(order: CafeOrder, catalog: List<MenuProduct>) {
    var addedCount = 0
    order.items.forEach { past ->
      val live = catalog.firstOrNull { it.id == past.productId && it.available }
      if (live != null) {
        val variant = live.variants.firstOrNull { it.name == past.variantName }
        val addOns = live.addOns.filter { past.addOnNames.contains(it.name) && it.available }
        addToCart(live, variant, addOns, past.quantity, past.notes)
        addedCount++
      }
    }
    if (addedCount == 0) {
      _message.value = CustomerUiMessage("Items from ${order.orderCode} are currently unavailable.", isError = true)
    } else {
      _message.value = CustomerUiMessage("Added $addedCount available item(s) to your cart draft.")
    }
  }

  fun updateCouponInput(value: String) {
    _couponInput.value = value.uppercase().trim()
    _couponMessage.value = null
  }

  fun applyCoupon() {
    val code = _couponInput.value.trim().uppercase()
    if (code.isBlank()) {
      _appliedCoupon.value = null
      _couponMessage.value = "Enter a coupon code."
      return
    }
    val found = activeCoupons.value.firstOrNull { it.code.equals(code, ignoreCase = true) }
    val subtotal = _cartItems.value.sumOf { it.lineTotalPaise }
    when (val eval = PricingCalculator.calculateCouponDiscount(found, subtotal, System.currentTimeMillis())) {
      is CouponEvaluation.Applied -> {
        _appliedCoupon.value = eval.coupon
        _couponMessage.value = "${eval.coupon.code} applied (saves ${PricingCalculator.formatInr(eval.discountPaise)} — re-verified by server)."
        persistDraft()
      }
      is CouponEvaluation.Rejected -> {
        _appliedCoupon.value = null
        _couponMessage.value = if (found == null) "Coupon '$code' not found or inactive." else eval.reason
      }
    }
  }

  fun removeCoupon() {
    _appliedCoupon.value = null
    _couponInput.value = ""
    _couponMessage.value = null
    persistDraft()
  }

  fun verifyTableQrToken(rawQrInput: String) {
    val trimmed = rawQrInput.trim()
    if (trimmed.isBlank()) {
      _message.value = CustomerUiMessage("Scan a table QR code or enter the table token.", isError = true)
      return
    }
    if (!isOnline.value) {
      _message.value = CustomerUiMessage("Internet connection is required to verify your table QR token.", isError = true)
      return
    }
    _tableQrInput.value = trimmed
    viewModelScope.launch {
      _busy.value = true
      val res = functionsClient.validateTableToken(trimmed)
      _busy.value = false
      res.fold(
        onSuccess = { table ->
          _verifiedTable.value = table
          _orderType.value = OrderType.DINE_IN
          persistDraft()
          _message.value = CustomerUiMessage("Table ${table.tableNumber} verified!")
        },
        onFailure = { err ->
          _verifiedTable.value = null
          _message.value = CustomerUiMessage(err.userFriendlyMessage("Invalid or expired table QR token."), isError = true)
        }
      )
    }
  }

  fun clearVerifiedTable() {
    _verifiedTable.value = null
    _tableQrInput.value = ""
  }

  fun placeOrder() {
    val items = _cartItems.value
    if (items.isEmpty()) {
      _message.value = CustomerUiMessage("Your cart is empty.", isError = true)
      return
    }
    if (!isOnline.value) {
      persistDraft()
      _message.value = CustomerUiMessage(
        "Offline mode saves drafts only. Reconnect to the internet to confirm your order with the server.",
        isError = true,
      )
      return
    }

    viewModelScope.launch {
      _busy.value = true
      // Force live auth reload before checking dual verification gate
      val refreshed = authManager.refreshCurrentUser().getOrNull() ?: authManager.currentSnapshot()
      _authSnapshot.value = refreshed

      val gate = refreshed?.verificationStatus
      if (gate == null || gate !is VerificationGateResult.Verified) {
        _busy.value = false
        val reason = (gate as? VerificationGateResult.Blocked)?.message
          ?: "Please verify your mobile number via SMS OTP before ordering."
        _message.value = CustomerUiMessage(reason, isError = true)
        return@launch
      }

      if (_orderType.value == OrderType.DINE_IN && _verifiedTable.value == null) {
        _busy.value = false
        _message.value = CustomerUiMessage("Scan and verify your Dine-In table QR token first.", isError = true)
        return@launch
      }

      // Persisted idempotency key ensures retries reuse the EXACT same key across timeouts.
      val idempotencyKey = draftStore.getOrCreateOrderIdempotencyKey()
      val result = functionsClient.createOrder(
        items = items,
        orderType = _orderType.value,
        tableQrInput = if (_orderType.value == OrderType.DINE_IN) _tableQrInput.value else null,
        couponCode = _appliedCoupon.value?.code,
        idempotencyKey = idempotencyKey,
      )
      _busy.value = false

      result.fold(
        onSuccess = { created ->
          // Definitive server success: clear draft & idempotency key.
          draftStore.clearOrderIdempotencyKey()
          draftStore.clearCartDraft()
          _cartItems.value = emptyList()
          _appliedCoupon.value = null
          _couponInput.value = ""
          _lastCreatedOrderId.value = created.orderId
          val tokenHint = if (created.pickupToken.isNotBlank()) " Pickup token: ${created.pickupToken}" else ""
          _message.value = CustomerUiMessage(
            "Order ${created.orderCode} confirmed (${PricingCalculator.formatInr(created.grandTotalPaise)}). Pay Cash/UPI at counter.$tokenHint"
          )
        },
        onFailure = { err ->
          val msg = err.userFriendlyMessage("Could not submit order.")
          // Clear idempotency key only on non-retryable validation errors
          val isTransient = msg.contains("offline", ignoreCase = true) ||
            msg.contains("UNAVAILABLE", ignoreCase = true) ||
            msg.contains("DEADLINE_EXCEEDED", ignoreCase = true)
          if (!isTransient && !msg.contains("Cloud service endpoint", ignoreCase = true)) {
            draftStore.clearOrderIdempotencyKey()
          }
          _message.value = CustomerUiMessage(msg, isError = true)
        }
      )
    }
  }

  // ------------------------- VERIFICATION & PROFILE ACTIONS -------------------------

  fun refreshAuthSnapshot(showFeedback: Boolean = false) {
    viewModelScope.launch {
      _busy.value = true
      val res = authManager.refreshCurrentUser()
      _busy.value = false
      res.fold(
        onSuccess = { snap ->
          _authSnapshot.value = snap
          if (showFeedback) {
            val statusText = when (val g = snap.verificationStatus) {
              VerificationGateResult.Verified -> "Mobile number verified via SMS OTP! Ordering unlocked."
              is VerificationGateResult.Blocked -> g.message
            }
            _message.value = CustomerUiMessage(statusText, isError = snap.verificationStatus !is VerificationGateResult.Verified)
          }
        },
        onFailure = { err ->
          if (showFeedback) _message.value = CustomerUiMessage(err.userFriendlyMessage(), isError = true)
        }
      )
    }
  }

  fun startPhoneOtp(context: Context, phoneE164: String) {
    if (_otpCooldownSeconds.value > 0) {
      _message.value = CustomerUiMessage("Please wait ${_otpCooldownSeconds.value}s before requesting another OTP.", isError = true)
      return
    }
    _busy.value = true
    authManager.startPhoneOtpVerification(
      context = context,
      phoneE164 = phoneE164,
      scope = viewModelScope,
      resendToken = resendToken,
    ) { event ->
      _busy.value = false
      when (event) {
        is PhoneOtpEvent.CodeSent -> {
          _otpVerificationId.value = event.verificationId
          resendToken = event.forceResendingToken
          startOtpCooldown(60)
          _message.value = CustomerUiMessage("OTP sent to $phoneE164.")
        }
        is PhoneOtpEvent.Verified -> {
          _otpVerificationId.value = null
          _authSnapshot.value = event.snapshot
          _message.value = CustomerUiMessage("Mobile number ${event.snapshot.phoneNumber} verified!")
        }
        is PhoneOtpEvent.Error -> {
          _message.value = CustomerUiMessage(event.message, isError = true)
        }
      }
    }
  }

  fun confirmPhoneOtp(code: String) {
    val verificationId = _otpVerificationId.value
    if (verificationId.isNullOrBlank()) {
      _message.value = CustomerUiMessage("Request an OTP code first.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      val res = authManager.confirmPhoneOtpCode(verificationId, code)
      _busy.value = false
      res.fold(
        onSuccess = { snap ->
          _otpVerificationId.value = null
          _authSnapshot.value = snap
          repository.upsertCustomerProfile(
            displayName = snap.displayName.ifBlank { "Guest" },
            preferredOrderType = _orderType.value,
            email = userProfile.value?.email?.takeIf { it.isNotBlank() } ?: snap.email.takeIf { it.isNotBlank() },
          )
          _message.value = CustomerUiMessage("Mobile number verified!")
        },
        onFailure = { err ->
          _message.value = CustomerUiMessage(err.userFriendlyMessage("Invalid OTP or account conflict."), isError = true)
        }
      )
    }
  }

  fun updateProfile(displayName: String, preferredOrderType: OrderType, email: String? = null) {
    val cleanName = displayName.trim()
    val cleanEmail = email?.trim()?.lowercase().orEmpty()
    if (!SequentialAuthFlow.isValidFullName(cleanName)) {
      _message.value = CustomerUiMessage("Enter your full name (at least 2 characters).", isError = true)
      return
    }
    if (cleanEmail.isNotBlank() && !SequentialAuthFlow.isValidEmail(cleanEmail)) {
      _message.value = CustomerUiMessage("Enter a valid email address.", isError = true)
      return
    }
    viewModelScope.launch {
      _busy.value = true
      authManager.updateDisplayName(cleanName).onSuccess { _authSnapshot.value = it }
      val res = repository.upsertCustomerProfile(
        displayName = cleanName,
        preferredOrderType = preferredOrderType,
        email = cleanEmail.ifBlank { null },
      )
      _busy.value = false
      res.fold(
        onSuccess = { _message.value = CustomerUiMessage("Profile saved.") },
        onFailure = { err -> _message.value = CustomerUiMessage(err.userFriendlyMessage("Failed to save profile."), isError = true) }
      )
    }
  }

  private fun startOtpCooldown(seconds: Int) {
    cooldownJob?.cancel()
    cooldownJob = viewModelScope.launch {
      for (sec in seconds downTo 0) {
        _otpCooldownSeconds.value = sec
        if (sec > 0) delay(1000L)
      }
    }
  }

  private fun persistDraft() {
    draftStore.saveCartDraft(
      items = _cartItems.value,
      orderType = _orderType.value,
      tableId = _verifiedTable.value?.tableId.orEmpty(),
      tableNumber = _verifiedTable.value?.tableNumber.orEmpty(),
      couponCode = _couponInput.value,
    )
  }
}
