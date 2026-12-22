package com.rajveercafe.customer.feature

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthProvider
import com.rajveercafe.core.common.AuthVerificationStep
import com.rajveercafe.core.common.SequentialAuthFlow
import com.rajveercafe.core.database.ConnectivityMonitor
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.database.PendingVerificationState
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.CafeFunctionsClient
import com.rajveercafe.core.firebase.CafeMessagingService
import com.rajveercafe.core.firebase.CafeRepository
import com.rajveercafe.core.firebase.FirebaseClientProvider
import com.rajveercafe.core.firebase.FirebaseInitStatus
import com.rajveercafe.core.ui.components.FirebaseConfigErrorScreen
import com.rajveercafe.core.ui.components.OfflineBanner
import com.rajveercafe.core.ui.theme.RajveerCafeTheme
import kotlinx.coroutines.launch

enum class CustomerTab(val label: String) {
  HOME("Menu"),
  CART("Cart"),
  ORDERS("Orders"),
  ACCOUNT("Account"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RajveerCustomerAppRoot(
  databaseId: String,
  webClientId: String,
  topOverlaySlot: (@Composable () -> Unit)? = null,
) {
  val context = LocalContext.current
  var retryAttempt by remember { mutableIntStateOf(0) }
  val initStatus = remember(context, databaseId, retryAttempt) {
    FirebaseClientProvider.checkFirebaseAvailability(context, databaseId)
  }

  when (initStatus) {
    is FirebaseInitStatus.MissingConfig -> {
      RajveerCafeTheme {
        Box(Modifier.fillMaxSize()) {
          FirebaseConfigErrorScreen(
            appLabel = "Rajveer Cafe Customer",
            packageName = initStatus.packageName,
            expectedConfigPath = "customer-app/google-services.json",
            missingResources = initStatus.missingResources,
            detailMessage = initStatus.detailMessage,
            onRetry = { retryAttempt++ },
          )
          topOverlaySlot?.let {
            Box(Modifier.align(Alignment.TopEnd)) { it() }
          }
        }
      }
    }
    is FirebaseInitStatus.Ready -> {
      RajveerCustomerInitializedRoot(
        databaseId = databaseId,
        topOverlaySlot = topOverlaySlot,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RajveerCustomerInitializedRoot(
  databaseId: String,
  topOverlaySlot: (@Composable () -> Unit)?,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val clientProvider = remember(databaseId) { FirebaseClientProvider(context, databaseId) }
  val authManager = remember(clientProvider) { AuthManager(clientProvider.auth) }
  val repository = remember(clientProvider) { CafeRepository(clientProvider) }
  val functionsClient = remember(clientProvider) { CafeFunctionsClient(clientProvider) }
  val draftStore = remember { DraftStore(context) }
  val connectivityMonitor = remember { ConnectivityMonitor(context) }
  val credentialManager = remember { CredentialManager.create(context) }

  var currentSnapshot by remember { mutableStateOf(authManager.currentSnapshot()) }
  var pendingOtpState by remember { mutableStateOf(draftStore.loadPendingVerification()) }
  var activeResendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
  var showOnboarding by rememberSaveable {
    mutableStateOf(currentSnapshot == null && pendingOtpState?.verificationId.isNullOrBlank())
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { /* gracefully ignored if denied */ },
  )

  DisposableEffect(clientProvider.auth) {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      currentSnapshot = AuthSnapshot.fromUser(firebaseAuth.currentUser)
    }
    clientProvider.auth.addAuthStateListener(listener)
    onDispose { clientProvider.auth.removeAuthStateListener(listener) }
  }

  LaunchedEffect(Unit) {
    CafeMessagingService.ensureNotificationChannels(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  RajveerCafeTheme {
    val snapshot = currentSnapshot
    val pending = pendingOtpState
    when {
      showOnboarding && snapshot == null && pending?.verificationId.isNullOrBlank() -> {
        Box(Modifier.fillMaxSize()) {
          CustomerOnboardingAndSplash(onGetStarted = { showOnboarding = false })
          topOverlaySlot?.let {
            Box(Modifier.align(Alignment.TopEnd)) { it() }
          }
        }
      }
      snapshot == null && pending != null && pending.verificationId.isNotBlank() -> {
        PhoneOtpVerificationScreen(
          pendingState = pending,
          initialResendToken = activeResendToken,
          authManager = authManager,
          repository = repository,
          draftStore = draftStore,
          onVerified = { verifiedSnap ->
            pendingOtpState = null
            activeResendToken = null
            currentSnapshot = verifiedSnap
            showOnboarding = false
          },
          onChangeMobileNumber = { updatedDraft ->
            activeResendToken = null
            pendingOtpState = updatedDraft.copy(verificationId = "")
          },
          topOverlaySlot = topOverlaySlot,
        )
      }
      snapshot == null -> {
        Box(Modifier.fillMaxSize()) {
          CustomerAuthScreen(
            authManager = authManager,
            draftStore = draftStore,
            initialPendingState = pending,
            onOtpCodeSent = { sentPending, token ->
              pendingOtpState = sentPending
              activeResendToken = token
              showOnboarding = false
            },
            onInstantVerified = { snap, details ->
              scope.launch {
                var finalSnap = snap
                val desiredName = details.fullName.trim()
                val desiredEmail = details.email.trim().lowercase()
                if (desiredName.isNotBlank() && (details.isRegistration || finalSnap.displayName.isBlank())) {
                  authManager.updateDisplayName(desiredName).onSuccess { finalSnap = it }
                }
                repository.upsertCustomerProfile(
                  displayName = finalSnap.displayName.ifBlank { desiredName.ifBlank { "Guest" } },
                  email = desiredEmail.ifBlank { finalSnap.email.ifBlank { null } },
                )
                draftStore.clearPendingVerification()
                pendingOtpState = null
                activeResendToken = null
                currentSnapshot = finalSnap
                showOnboarding = false
              }
            },
          )
          topOverlaySlot?.let {
            Box(Modifier.align(Alignment.TopEnd)) { it() }
          }
        }
      }
      else -> {
        val nextStep = SequentialAuthFlow.nextRequiredStep(
          phoneVerified = snapshot.phoneVerified,
          phoneNumber = snapshot.phoneNumber,
        )
        when (nextStep) {
          AuthVerificationStep.PHONE_VERIFICATION -> {
            val fallbackPending = pending?.takeIf { it.pendingPhone.isNotBlank() }
              ?: PendingVerificationState(
                uid = snapshot.uid,
                fullName = snapshot.displayName,
                email = snapshot.email,
                pendingPhone = snapshot.phoneNumber.ifBlank { "+91" },
                isRegistration = false,
              )
            PhoneOtpVerificationScreen(
              pendingState = fallbackPending,
              initialResendToken = activeResendToken,
              authManager = authManager,
              repository = repository,
              draftStore = draftStore,
              onVerified = { updated ->
                pendingOtpState = null
                activeResendToken = null
                currentSnapshot = updated
              },
              onChangeMobileNumber = {
                draftStore.clearPendingVerification()
                pendingOtpState = null
                activeResendToken = null
                authManager.signOut(credentialManager, scope) {
                  currentSnapshot = null
                }
              },
              topOverlaySlot = topOverlaySlot,
            )
          }
          AuthVerificationStep.VERIFIED -> {
            val uid = snapshot.uid
            key(uid) {
              val vm: CustomerViewModel = viewModel(
                key = "customer_$uid",
                factory = viewModelFactory {
                  initializer {
                    CustomerViewModel(
                      authManager = authManager,
                      repository = repository,
                      functionsClient = functionsClient,
                      draftStore = draftStore,
                      connectivityMonitor = connectivityMonitor,
                      currentUid = uid,
                    )
                  }
                }
              )
              CustomerAuthenticatedScaffold(
                viewModel = vm,
                onSignOut = {
                  draftStore.clearPendingVerification()
                  pendingOtpState = null
                  activeResendToken = null
                  authManager.signOut(credentialManager, scope) {
                    currentSnapshot = null
                  }
                },
                topOverlaySlot = topOverlaySlot,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerAuthenticatedScaffold(
  viewModel: CustomerViewModel,
  onSignOut: () -> Unit,
  topOverlaySlot: (@Composable () -> Unit)?,
) {
  var currentTab by rememberSaveable { mutableStateOf(CustomerTab.HOME) }
  val snackbarHostState = remember { SnackbarHostState() }

  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val authSnap by viewModel.authSnapshot.collectAsStateWithLifecycle()
  val banners by viewModel.bannersState.collectAsStateWithLifecycle()
  val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
  val productsState by viewModel.productsState.collectAsStateWithLifecycle()
  val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedCatId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
  val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
  val orderType by viewModel.orderType.collectAsStateWithLifecycle()
  val verifiedTable by viewModel.verifiedTable.collectAsStateWithLifecycle()
  val bill by viewModel.billBreakdown.collectAsStateWithLifecycle()
  val taxSettings by viewModel.taxSettings.collectAsStateWithLifecycle()
  val busy by viewModel.busy.collectAsStateWithLifecycle()
  val couponInput by viewModel.couponInput.collectAsStateWithLifecycle()
  val couponMessage by viewModel.couponMessage.collectAsStateWithLifecycle()
  val message by viewModel.message.collectAsStateWithLifecycle()
  val lastOrderId by viewModel.lastCreatedOrderId.collectAsStateWithLifecycle()

  val totalCartCount = cartItems.sumOf { it.quantity }

  LaunchedEffect(message) {
    message?.let {
      snackbarHostState.showSnackbar(it.text)
      viewModel.clearMessage()
    }
  }

  LaunchedEffect(lastOrderId) {
    if (!lastOrderId.isNullOrBlank()) {
      currentTab = CustomerTab.ORDERS
      viewModel.clearLastCreatedOrder()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Rajveer Cafe", style = MaterialTheme.typography.headlineMedium)
            Text(
              text = if (isOnline) "Live Menu · Counter Cash/UPI" else "Offline Draft Mode",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          topOverlaySlot?.invoke()
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
    bottomBar = {
      NavigationBar {
        CustomerTab.entries.forEach { tab ->
          val selected = currentTab == tab
          NavigationBarItem(
            selected = selected,
            onClick = { currentTab = tab },
            modifier = Modifier.testTag("customer_nav_${tab.name.lowercase()}"),
            icon = {
              val icon = when (tab) {
                CustomerTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                CustomerTab.CART -> if (selected) Icons.Rounded.ShoppingBag else Icons.Outlined.ShoppingBag
                CustomerTab.ORDERS -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
                CustomerTab.ACCOUNT -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
              }
              if (tab == CustomerTab.CART && totalCartCount > 0) {
                BadgedBox(badge = { Badge { Text(totalCartCount.toString()) } }) {
                  Icon(icon, contentDescription = tab.label)
                }
              } else {
                Icon(icon, contentDescription = tab.label)
              }
            },
            label = { Text(tab.label) },
          )
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .widthIn(max = 840.dp),
    ) {
      OfflineBanner(isOnline = isOnline)
      Row(modifier = Modifier.weight(1f)) {
        when (currentTab) {
          CustomerTab.HOME -> CustomerHomeScreen(
            banners = banners,
            categoriesState = categoriesState,
            productsState = productsState,
            searchQuery = searchQuery,
            selectedCategoryId = selectedCatId,
            orderType = orderType,
            verifiedTable = verifiedTable,
            onSearchChange = viewModel::setSearchQuery,
            onSelectCategory = viewModel::selectCategory,
            onSelectOrderType = viewModel::setOrderType,
            onAddProduct = viewModel::addToCart,
            onOpenTableScan = { currentTab = CustomerTab.CART },
          )
          CustomerTab.CART -> CustomerCartCheckoutScreen(
            viewModel = viewModel,
            authSnapshot = authSnap,
            cartItems = cartItems,
            orderType = orderType,
            bill = bill,
            taxSettings = taxSettings,
            verifiedTable = verifiedTable,
            isOnline = isOnline,
            busy = busy,
            couponInput = couponInput,
            couponMessage = couponMessage,
            onNavigateToVerify = { currentTab = CustomerTab.ACCOUNT },
            onBrowseMenu = { currentTab = CustomerTab.HOME },
          )
          CustomerTab.ORDERS -> CustomerOrdersScreen(
            ordersState = ordersState,
            productsState = productsState,
            onReorder = { order, catalog ->
              viewModel.reorderFromPastOrder(order, catalog)
              currentTab = CustomerTab.CART
            },
            onBrowseMenu = { currentTab = CustomerTab.HOME },
          )
          CustomerTab.ACCOUNT -> authSnap?.let { snap ->
            CustomerProfileAndVerificationScreen(
              viewModel = viewModel,
              authSnapshot = snap,
              taxSettings = taxSettings,
              onSignOut = onSignOut,
            )
          }
        }
      }
    }
  }
}
