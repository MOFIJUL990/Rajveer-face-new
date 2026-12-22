package com.rajveercafe.admin.feature

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.auth.FirebaseAuth
import com.rajveercafe.core.database.ConnectivityMonitor
import com.rajveercafe.core.database.DraftStore
import com.rajveercafe.core.firebase.AuthManager
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.CafeFunctionsClient
import com.rajveercafe.core.firebase.CafeRepository
import com.rajveercafe.core.firebase.FirebaseClientProvider
import com.rajveercafe.core.firebase.FirebaseInitStatus
import com.rajveercafe.core.ui.components.EmptyStateCard
import com.rajveercafe.core.ui.components.FirebaseConfigErrorScreen
import com.rajveercafe.core.ui.components.OfflineBanner
import com.rajveercafe.core.ui.theme.RajveerCafeTheme

enum class AdminTab(val label: String) {
  DASHBOARD("Dash"),
  ORDERS("Orders"),
  MENU("Menu"),
  TABLES("Tables"),
  SETTINGS("Gov"),
}

@Composable
fun RajveerAdminAppRoot(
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
            appLabel = "Rajveer Cafe Admin",
            packageName = initStatus.packageName,
            expectedConfigPath = "admin-app/google-services.json",
            missingResources = initStatus.missingResources,
            detailMessage = initStatus.detailMessage,
            onRetry = { retryAttempt++ },
          )
          topOverlaySlot?.let { Box(Modifier.align(Alignment.TopEnd)) { it() } }
        }
      }
    }
    is FirebaseInitStatus.Ready -> {
      RajveerAdminInitializedRoot(
        databaseId = databaseId,
        webClientId = webClientId,
        topOverlaySlot = topOverlaySlot,
      )
    }
  }
}

@Composable
private fun RajveerAdminInitializedRoot(
  databaseId: String,
  webClientId: String,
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

  DisposableEffect(clientProvider.auth) {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      currentSnapshot = AuthSnapshot.fromUser(firebaseAuth.currentUser)
    }
    clientProvider.auth.addAuthStateListener(listener)
    onDispose { clientProvider.auth.removeAuthStateListener(listener) }
  }

  RajveerCafeTheme {
    val snapshot = currentSnapshot
    if (snapshot == null) {
      Box(Modifier.fillMaxSize()) {
        AdminAuthScreen(
          authManager = authManager,
          webClientId = webClientId,
          onAuthenticated = { currentSnapshot = it },
        )
        topOverlaySlot?.let { Box(Modifier.align(Alignment.TopEnd)) { it() } }
      }
    } else {
      val uid = snapshot.uid
      key(uid) {
        val vm: AdminViewModel = viewModel(
          key = "admin_$uid",
          factory = viewModelFactory {
            initializer {
              AdminViewModel(
                authManager = authManager,
                repository = repository,
                functionsClient = functionsClient,
                draftStore = draftStore,
                connectivityMonitor = connectivityMonitor,
                uid = uid,
              )
            }
          }
        )
        AdminAuthorizedShell(
          viewModel = vm,
          onSignOut = {
            authManager.signOut(credentialManager, scope) { currentSnapshot = null }
          },
          topOverlaySlot = topOverlaySlot,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminAuthorizedShell(
  viewModel: AdminViewModel,
  onSignOut: () -> Unit,
  topOverlaySlot: (@Composable () -> Unit)?,
) {
  val authChecking by viewModel.authChecking.collectAsStateWithLifecycle()
  val staff by viewModel.staffAuth.collectAsStateWithLifecycle()
  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val orders by viewModel.orders.collectAsStateWithLifecycle()
  val categories by viewModel.categories.collectAsStateWithLifecycle()
  val products by viewModel.products.collectAsStateWithLifecycle()
  val tables by viewModel.tables.collectAsStateWithLifecycle()
  val coupons by viewModel.coupons.collectAsStateWithLifecycle()
  val banners by viewModel.banners.collectAsStateWithLifecycle()
  val taxSettings by viewModel.taxSettings.collectAsStateWithLifecycle()
  val staffList by viewModel.staffList.collectAsStateWithLifecycle()
  val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
  val lastRotated by viewModel.lastRotatedToken.collectAsStateWithLifecycle()
  val busy by viewModel.busy.collectAsStateWithLifecycle()
  val message by viewModel.message.collectAsStateWithLifecycle()

  var currentTab by rememberSaveable { mutableStateOf(AdminTab.DASHBOARD) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(message) {
    message?.let {
      snackbarHostState.showSnackbar(it.text)
      viewModel.clearMessage()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Rajveer Admin", style = MaterialTheme.typography.headlineMedium)
            Text(
              staff?.let { "${it.role.name} · Counter Operations" } ?: "Role Verification",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          topOverlaySlot?.invoke()
          IconButton(onClick = onSignOut) {
            Icon(Icons.Rounded.Logout, contentDescription = "Sign out")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
    bottomBar = {
      if (staff != null) {
        NavigationBar {
          AdminTab.entries.forEach { tab ->
            val selected = currentTab == tab
            NavigationBarItem(
              selected = selected,
              onClick = { currentTab = tab },
              modifier = Modifier.testTag("admin_nav_${tab.name.lowercase()}"),
              icon = {
                val icon = when (tab) {
                  AdminTab.DASHBOARD -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
                  AdminTab.ORDERS -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
                  AdminTab.MENU -> if (selected) Icons.Rounded.MenuBook else Icons.Outlined.MenuBook
                  AdminTab.TABLES -> if (selected) Icons.Rounded.TableRestaurant else Icons.Outlined.TableRestaurant
                  AdminTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
                }
                Icon(icon, contentDescription = tab.label)
              },
              label = { Text(tab.label) },
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .widthIn(max = 960.dp),
    ) {
      OfflineBanner(isOnline = isOnline)

      val authorized = staff
      when {
        authChecking -> {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        authorized == null -> {
          Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
              icon = Icons.Rounded.AdminPanelSettings,
              title = "Admin Access Required",
              subtitle = "This account does not have an active Owner, Manager, or Staff role in Firestore. First Owner must be bootstrapped offline via the Admin SDK CLI script (see docs/FIREBASE_SETUP.md).",
              actionLabel = "Retry Role Check",
              onAction = viewModel::verifyAuthorization,
            )
          }
        }
        else -> {
          when (currentTab) {
            AdminTab.DASHBOARD -> AdminDashboardScreen(
              staff = authorized,
              stats = viewModel.computeDashboardStats(orders),
              orders = orders,
              onOpenOrders = { currentTab = AdminTab.ORDERS },
            )
            AdminTab.ORDERS -> AdminOrdersScreen(
              staff = authorized,
              orders = orders,
              busy = busy,
              onTransition = viewModel::transitionOrder,
              onConfirmPayment = viewModel::confirmCounterPayment,
              onReversePayment = viewModel::reversePayment,
            )
            AdminTab.MENU -> AdminCatalogScreen(
              staff = authorized,
              categories = categories,
              products = products,
              busy = busy,
              onSaveCategory = viewModel::saveCategory,
              onSaveProduct = viewModel::saveProduct,
              onDeleteProduct = viewModel::deleteProduct,
              onToggleAvailability = viewModel::toggleAvailability,
            )
            AdminTab.TABLES -> AdminTablesQrScreen(
              staff = authorized,
              tables = tables,
              defaultTtlHours = taxSettings.qrDefaultTtlHours,
              lastRotated = lastRotated,
              busy = busy,
              onRotateTable = viewModel::rotateTableQr,
              onDismissRotated = viewModel::clearLastRotatedToken,
            )
            AdminTab.SETTINGS -> AdminGovernanceAndSettingsScreen(
              staff = authorized,
              taxSettings = taxSettings,
              coupons = coupons,
              banners = banners,
              staffList = staffList,
              auditLogs = auditLogs,
              busy = busy,
              onSaveTaxSettings = viewModel::saveTaxSettings,
              onSaveCoupon = viewModel::saveCoupon,
              onSaveBanner = viewModel::saveBanner,
              onManageStaff = viewModel::manageStaff,
              onSendBroadcast = viewModel::sendBroadcast,
            )
          }
        }
      }
    }
  }
}
