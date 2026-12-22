package com.rajveercafe.customer.feature

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.rajveercafe.core.common.BillBreakdown
import com.rajveercafe.core.common.CafeBanner
import com.rajveercafe.core.common.CafeOrder
import com.rajveercafe.core.common.CartItem
import com.rajveercafe.core.common.MenuCategory
import com.rajveercafe.core.common.MenuProduct
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.ProductAddOn
import com.rajveercafe.core.common.ProductVariant
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.common.UiState
import com.rajveercafe.core.common.VerificationGateResult
import com.rajveercafe.core.firebase.AuthSnapshot
import com.rajveercafe.core.firebase.ValidatedTableResult
import com.rajveercafe.core.ui.R
import com.rajveercafe.core.ui.components.PhoneVerificationGateCard
import com.rajveercafe.core.ui.components.EmptyStateCard
import com.rajveercafe.core.ui.components.InrPriceText
import com.rajveercafe.core.ui.components.OrderStatusBadge
import com.rajveercafe.core.ui.components.OrderStatusStepper
import com.rajveercafe.core.ui.components.PaymentStatusBadge
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.components.StatusPill
import com.rajveercafe.core.ui.components.VegMark
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.RoastedTerracotta
import com.rajveercafe.core.ui.theme.SaffronGold
import com.rajveercafe.core.ui.theme.SaffronTint
import com.rajveercafe.core.ui.theme.TerracottaTint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerHomeScreen(
  banners: List<CafeBanner>,
  categoriesState: UiState<List<MenuCategory>>,
  productsState: UiState<List<MenuProduct>>,
  searchQuery: String,
  selectedCategoryId: String?,
  orderType: OrderType,
  verifiedTable: ValidatedTableResult?,
  onSearchChange: (String) -> Unit,
  onSelectCategory: (String?) -> Unit,
  onSelectOrderType: (OrderType) -> Unit,
  onAddProduct: (MenuProduct, ProductVariant?, List<ProductAddOn>, Int, String) -> Unit,
  onOpenTableScan: () -> Unit,
) {
  var customizingProduct by remember { mutableStateOf<MenuProduct?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Editorial Hero Banner
    item {
      val featuredBanner = banners.firstOrNull()
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
          .clip(RoundedCornerShape(24.dp))
      ) {
        if (!featuredBanner?.imageUrl.isNullOrBlank()) {
          AsyncImage(
            model = featuredBanner?.imageUrl,
            contentDescription = featuredBanner?.title ?: "Rajveer Cafe special",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.img_hero_cafe),
            contentDescription = "Rajveer Cafe hero",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.horizontalGradient(
                listOf(Color(0xD91A130F), Color(0x661A130F), Color.Transparent)
              )
            )
        )
        Column(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = featuredBanner?.title?.ifBlank { "Freshly Roasted Today" } ?: "Freshly Roasted Today",
            style = MaterialTheme.typography.headlineMedium,
            color = Color(0xFFFAF4EC),
          )
          Text(
            text = featuredBanner?.subtitle?.ifBlank { "Saffron brews & artisan plates · Counter Cash / UPI" }
              ?: "Saffron brews & artisan plates · Counter Cash / UPI",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE9DCC9),
            maxLines = 2,
          )
          if (!featuredBanner?.couponCode.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            StatusPill(
              text = "CODE: ${featuredBanner?.couponCode}",
              containerColor = SaffronGold,
              contentColor = Color(0xFF281904),
            )
          }
        }
      }
    }

    // Order Mode Toggle (Dine-In QR / Takeaway)
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OrderModePill(
          selected = orderType == OrderType.DINE_IN,
          title = verifiedTable?.let { "Dine-In · T${it.tableNumber}" } ?: "Dine-In (Scan QR)",
          icon = Icons.Rounded.TableRestaurant,
          onClick = {
            onSelectOrderType(OrderType.DINE_IN)
            if (verifiedTable == null) onOpenTableScan()
          },
          modifier = Modifier
            .weight(1f)
            .testTag("mode_dine_in_button"),
        )
        OrderModePill(
          selected = orderType == OrderType.TAKEAWAY,
          title = "Takeaway Pickup",
          icon = Icons.Rounded.ShoppingBag,
          onClick = { onSelectOrderType(OrderType.TAKEAWAY) },
          modifier = Modifier
            .weight(1f)
            .testTag("mode_takeaway_button"),
        )
      }
    }

    // Search
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text("Search saffron latte, masala chai, croissants...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("menu_search_input"),
      )
    }

    // Categories Row
    item {
      val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
      if (categories.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = selectedCategoryId == null,
              onClick = { onSelectCategory(null) },
              label = { Text("All") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          items(categories, key = { it.id }) { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = { onSelectCategory(if (selectedCategoryId == cat.id) null else cat.id) },
              label = { Text(cat.name) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }
    }

    // Live Menu Items
    when (productsState) {
      UiState.Loading -> item {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      }
      is UiState.Empty -> item {
        EmptyStateCard(
          icon = Icons.Rounded.LocalCafe,
          title = "Menu Updating",
          subtitle = productsState.message,
        )
      }
      is UiState.Error -> item {
        EmptyStateCard(
          icon = Icons.Rounded.LocalCafe,
          title = "Unable to Load Menu",
          subtitle = productsState.message,
        )
      }
      is UiState.Success -> {
        val filtered = productsState.data.filter { product ->
          val matchesCat = selectedCategoryId == null || product.categoryId == selectedCategoryId
          val q = searchQuery.trim().lowercase()
          val matchesQ = q.isBlank() ||
            product.name.lowercase().contains(q) ||
            product.description.lowercase().contains(q)
          matchesCat && matchesQ
        }

        if (filtered.isEmpty()) {
          item {
            EmptyStateCard(
              icon = Icons.Rounded.Search,
              title = "No matching items",
              subtitle = "Try clearing your search or choosing another category.",
            )
          }
        } else {
          items(filtered, key = { it.id }) { product ->
            ProductMenuCard(
              product = product,
              onClick = { customizingProduct = product },
            )
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }

  customizingProduct?.let { product ->
    ModalBottomSheet(onDismissRequest = { customizingProduct = null }) {
      ProductCustomizerSheet(
        product = product,
        onDismiss = { customizingProduct = null },
        onAdd = { variant, addOns, qty, notes ->
          onAddProduct(product, variant, addOns, qty, notes)
          customizingProduct = null
        },
      )
    }
  }
}

@Composable
private fun OrderModePill(
  selected: Boolean,
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(7.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ProductMenuCard(
  product: MenuProduct,
  onClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(enabled = product.available, onClick = onClick)
      .testTag("product_card_${product.id}"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(88.dp)
          .clip(RoundedCornerShape(16.dp))
      ) {
        if (product.imageUrl.isNotBlank()) {
          AsyncImage(
            model = product.imageUrl,
            contentDescription = product.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.img_featured_brew),
            contentDescription = product.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
        if (!product.available) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color(0xB31A130F)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              "SOLD OUT",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          VegMark(product.veg)
          if (product.featured) {
            StatusPill(text = "Featured", containerColor = SaffronTint, contentColor = Color(0xFF6B480A))
          }
        }
        Text(
          text = product.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = product.description.ifBlank { "Freshly crafted to order · ~${product.prepMinutes} min" },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          InrPriceText(paise = product.basePricePaise)
          Button(
            onClick = onClick,
            enabled = product.available,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(if (product.available) "Add" else "Unavailable")
          }
        }
      }
    }
  }
}

@Composable
private fun ProductCustomizerSheet(
  product: MenuProduct,
  onDismiss: () -> Unit,
  onAdd: (ProductVariant?, List<ProductAddOn>, Int, String) -> Unit,
) {
  var selectedVariant by remember { mutableStateOf(product.variants.firstOrNull()) }
  var selectedAddOnIds by remember { mutableStateOf(setOf<String>()) }
  var quantity by remember { mutableIntStateOf(1) }
  var notes by remember { mutableStateOf("") }

  val chosenAddOns = product.addOns.filter { selectedAddOnIds.contains(it.id) && it.available }
  val unitTotal = product.basePricePaise +
    (selectedVariant?.priceDeltaPaise ?: 0L) +
    chosenAddOns.sumOf { it.pricePaise }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VegMark(product.veg)
      Text(product.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
    }
    if (product.description.isNotBlank()) {
      Text(product.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (product.variants.isNotEmpty()) {
      Text("Choose Size / Variant", style = MaterialTheme.typography.titleSmall)
      product.variants.forEach { variant ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { selectedVariant = variant }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RadioButton(selected = selectedVariant?.id == variant.id, onClick = { selectedVariant = variant })
          Text(variant.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
          Text(
            text = if (variant.priceDeltaPaise == 0L) "Included" else "+${PricingCalculator.formatInr(variant.priceDeltaPaise)}",
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }
    }

    if (product.addOns.any { it.available }) {
      Text("Add-ons", style = MaterialTheme.typography.titleSmall)
      product.addOns.filter { it.available }.forEach { addOn ->
        val checked = selectedAddOnIds.contains(addOn.id)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              selectedAddOnIds = if (checked) selectedAddOnIds - addOn.id else selectedAddOnIds + addOn.id
            }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = checked,
            onCheckedChange = {
              selectedAddOnIds = if (it) selectedAddOnIds + addOn.id else selectedAddOnIds - addOn.id
            },
          )
          Text(addOn.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
          Text("+${PricingCalculator.formatInr(addOn.pricePaise)}", style = MaterialTheme.typography.labelSmall)
        }
      }
    }

    OutlinedTextField(
      value = notes,
      onValueChange = { notes = it.take(120) },
      label = { Text("Special instructions (optional)") },
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { if (quantity > 1) quantity-- }) {
          Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
        }
        Text(quantity.toString(), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { if (quantity < 20) quantity++ }) {
          Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
        }
      }
      PrimaryCafeButton(
        text = "Add · ${PricingCalculator.formatInr(unitTotal * quantity)}",
        onClick = { onAdd(selectedVariant, chosenAddOns, quantity, notes) },
      )
    }
    Spacer(Modifier.height(16.dp))
  }
}

@Composable
fun CustomerCartCheckoutScreen(
  viewModel: CustomerViewModel,
  authSnapshot: AuthSnapshot?,
  cartItems: List<CartItem>,
  orderType: OrderType,
  bill: BillBreakdown,
  taxSettings: TaxSettings,
  verifiedTable: ValidatedTableResult?,
  isOnline: Boolean,
  busy: Boolean,
  couponInput: String,
  couponMessage: String?,
  onNavigateToVerify: () -> Unit,
  onBrowseMenu: () -> Unit,
) {
  val verification = authSnapshot?.verificationStatus
  val canOrder = verification is VerificationGateResult.Verified
  val tableQrInput by viewModel.tableQrInput.collectAsStateWithLifecycle()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text("Cart & Checkout", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Counter payment only (Cash or UPI). Totals & GST are re-verified on the server.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (cartItems.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.ShoppingBag,
          title = "Your cart is empty",
          subtitle = "Add freshly brewed drinks or artisan plates from the menu.",
          actionLabel = "Browse Menu",
          onAction = onBrowseMenu,
        )
      }
      return@LazyColumn
    }

    // Phone OTP Verification Gate
    item {
      PhoneVerificationGateCard(
        phoneNumber = authSnapshot?.phoneNumber.orEmpty(),
        phoneVerified = authSnapshot?.phoneVerified ?: false,
        onVerifyPhoneClick = onNavigateToVerify,
        onRefreshStatus = { viewModel.refreshAuthSnapshot(showFeedback = true) },
      )
    }

    // Cart Items
    items(cartItems, key = { it.lineId }) { item ->
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          VegMark(item.veg)
          Column(modifier = Modifier.weight(1f)) {
            Text(item.productName, style = MaterialTheme.typography.titleSmall)
            val meta = buildList {
              item.variant?.name?.takeIf { it.isNotBlank() }?.let { add(it) }
              if (item.selectedAddOns.isNotEmpty()) add(item.selectedAddOns.joinToString(", ") { it.name })
            }.joinToString(" · ")
            if (meta.isNotBlank()) {
              Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InrPriceText(paise = item.lineTotalPaise)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.updateCartQuantity(item.lineId, -1) }) {
              Icon(
                imageVector = if (item.quantity <= 1) Icons.Rounded.DeleteOutline else Icons.Rounded.Remove,
                contentDescription = "Decrease quantity",
              )
            }
            Text(item.quantity.toString(), style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { viewModel.updateCartQuantity(item.lineId, +1) }) {
              Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
            }
          }
        }
      }
    }

    // Order Mode + QR Verification
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OrderModePill(
          selected = orderType == OrderType.DINE_IN,
          title = "Dine-In (QR)",
          icon = Icons.Rounded.TableRestaurant,
          onClick = { viewModel.setOrderType(OrderType.DINE_IN) },
          modifier = Modifier.weight(1f),
        )
        OrderModePill(
          selected = orderType == OrderType.TAKEAWAY,
          title = "Takeaway",
          icon = Icons.Rounded.ShoppingBag,
          onClick = { viewModel.setOrderType(OrderType.TAKEAWAY) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (orderType == OrderType.DINE_IN) {
      item {
        TableQrVerificationPanel(
          verifiedTable = verifiedTable,
          initialCode = tableQrInput,
          busy = busy,
          isOnline = isOnline,
          onVerifyToken = { viewModel.verifyTableQrToken(it) },
          onClearTable = { viewModel.clearVerifiedTable() },
        )
      }
    }

    // Coupon
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = couponInput,
              onValueChange = { viewModel.updateCouponInput(it) },
              label = { Text("Coupon Code") },
              leadingIcon = { Icon(Icons.Rounded.ConfirmationNumber, contentDescription = null) },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .testTag("coupon_code_input"),
            )
            Button(
              onClick = { viewModel.applyCoupon() },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .heightIn(min = 52.dp)
                .testTag("apply_coupon_button"),
            ) {
              Text("Apply")
            }
          }
          couponMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }

    // GST & Bill Breakdown
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Bill Summary (Preview)", style = MaterialTheme.typography.titleMedium)
          BillLine("Item Subtotal", bill.subtotalPaise)
          if (bill.discountPaise > 0L) {
            BillLine("Coupon Discount", -bill.discountPaise, accent = Color(0xFF1E5C38))
          }
          if (bill.gstEnabled) {
            val taxModeLabel = if (bill.taxInclusive) " (incl.)" else ""
            BillLine("CGST ${PricingCalculator.formatPercentFromBps(taxSettings.cgstBps)}$taxModeLabel", bill.cgstPaise)
            BillLine("SGST ${PricingCalculator.formatPercentFromBps(taxSettings.sgstBps)}$taxModeLabel", bill.sgstPaise)
          }
          if (bill.packagingFeePaise > 0L) {
            BillLine("Takeaway Packaging", bill.packagingFeePaise)
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total Payable at Counter", style = MaterialTheme.typography.titleMedium)
            InrPriceText(paise = bill.grandTotalPaise, fontWeight = FontWeight.Bold)
          }
          if (taxSettings.gstin.isNotBlank()) {
            Text("GSTIN: ${taxSettings.gstin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Surface(
            color = SaffronTint,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              "Payment starts PENDING. Pay Cash or UPI at the Rajveer Cafe counter when ready.",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF6B480A),
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }

    item {
      val needsTable = orderType == OrderType.DINE_IN && verifiedTable == null
      PrimaryCafeButton(
        text = when {
          !isOnline -> "Draft Saved · Reconnect to Order"
          !canOrder -> "Verify Email & Mobile OTP First"
          needsTable -> "Verify Table QR First"
          else -> "Place Order · ${PricingCalculator.formatInr(bill.grandTotalPaise)}"
        },
        enabled = isOnline && canOrder && !needsTable,
        loading = busy,
        onClick = { viewModel.placeOrder() },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("place_order_button"),
      )
      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun BillLine(label: String, paise: Long, accent: Color = MaterialTheme.colorScheme.onSurface) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val prefix = if (paise < 0L) "-" else ""
    Text(
      text = "$prefix${PricingCalculator.formatInr(kotlin.math.abs(paise))}",
      style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
      color = accent,
    )
  }
}

@Composable
fun CustomerOrdersScreen(
  ordersState: UiState<List<CafeOrder>>,
  productsState: UiState<List<MenuProduct>>,
  onReorder: (CafeOrder, List<MenuProduct>) -> Unit,
  onBrowseMenu: () -> Unit,
) {
  val liveCatalog = (productsState as? UiState.Success)?.data.orEmpty()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text("Orders & Live Status", style = MaterialTheme.typography.headlineMedium)
    }

    when (ordersState) {
      UiState.Loading -> item {
        Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      is UiState.Empty -> item {
        EmptyStateCard(
          icon = Icons.Rounded.ReceiptLong,
          title = "No orders yet",
          subtitle = ordersState.message,
          actionLabel = "Explore Menu",
          onAction = onBrowseMenu,
        )
      }
      is UiState.Error -> item {
        EmptyStateCard(
          icon = Icons.Rounded.ReceiptLong,
          title = "Could not load orders",
          subtitle = ordersState.message,
        )
      }
      is UiState.Success -> {
        items(ordersState.data, key = { it.id }) { order ->
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    order.orderCode.ifBlank { order.id.take(8).uppercase() },
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                  )
                  Text(
                    text = if (order.orderType == OrderType.DINE_IN) {
                      "Dine-In · Table ${order.tableNumber}"
                    } else {
                      "Takeaway · Token ${order.pickupToken.ifBlank { "Pending" }}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                OrderStatusBadge(order.status)
              }

              OrderStatusStepper(status = order.status)

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                PaymentStatusBadge(order.paymentStatus, order.paymentMethod)
                InrPriceText(paise = order.grandTotalPaise, fontWeight = FontWeight.Bold)
              }

              Text(
                text = order.items.joinToString(", ") { "${it.quantity}× ${it.productName}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )

              if (order.cancelReason.isNotBlank()) {
                Surface(color = TerracottaTint, shape = RoundedCornerShape(10.dp)) {
                  Text(
                    "Reason: ${order.cancelReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = RoastedTerracotta,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }

              OutlinedButton(
                onClick = { onReorder(order, liveCatalog) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reorder Items")
              }
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(24.dp)) }
  }
}
