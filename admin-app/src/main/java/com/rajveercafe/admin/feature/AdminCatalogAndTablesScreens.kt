package com.rajveercafe.admin.feature

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rajveercafe.core.common.DiningTable
import com.rajveercafe.core.common.MenuCategory
import com.rajveercafe.core.common.MenuProduct
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.ProductVariant
import com.rajveercafe.core.common.StaffCapability
import com.rajveercafe.core.common.StaffMember
import com.rajveercafe.core.firebase.RotatedTableTokenResult
import com.rajveercafe.core.ui.components.EmptyStateCard
import com.rajveercafe.core.ui.components.InrPriceText
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.components.TableTokenMatrixPreview
import com.rajveercafe.core.ui.components.VegMark
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.RoastedTerracotta
import com.rajveercafe.core.ui.theme.SaffronGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminCatalogScreen(
  staff: StaffMember,
  categories: List<MenuCategory>,
  products: List<MenuProduct>,
  busy: Boolean,
  onSaveCategory: (MenuCategory) -> Unit,
  onSaveProduct: (MenuProduct, Uri?) -> Unit,
  onDeleteProduct: (String) -> Unit,
  onToggleAvailability: (MenuProduct) -> Unit,
) {
  val canEdit = staff.permissions.has(StaffCapability.MANAGE_MENU)
  var showAddCategory by remember { mutableStateOf(false) }
  var editingProduct by remember { mutableStateOf<MenuProduct?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Menu Catalog", style = MaterialTheme.typography.headlineMedium)
          Text("Changes sync live to Customer App.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }

    if (canEdit) {
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { showAddCategory = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Category")
          }
          Button(
            onClick = { editingProduct = MenuProduct(categoryId = categories.firstOrNull()?.id.orEmpty()) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_add_product_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Product")
          }
        }
      }
    }

    if (products.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.PhotoLibrary,
          title = "No menu products yet",
          subtitle = "Add categories and products with INR pricing and Photo Picker images.",
        )
      }
    } else {
      items(products, key = { it.id }) { product ->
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
            VegMark(product.veg)
            Column(modifier = Modifier.weight(1f)) {
              Text(product.name, style = MaterialTheme.typography.titleMedium)
              InrPriceText(paise = product.basePricePaise)
              Text(
                if (product.available) "Available" else "Sold Out",
                style = MaterialTheme.typography.labelSmall,
                color = if (product.available) CardamomSage else RoastedTerracotta,
              )
            }
            if (canEdit) {
              Switch(
                checked = product.available,
                onCheckedChange = { onToggleAvailability(product) },
              )
              TextButton(onClick = { editingProduct = product }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Edit")
              }
              IconButton(onClick = { onDeleteProduct(product.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete product", tint = RoastedTerracotta)
              }
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(16.dp)) }
  }

  if (showAddCategory) {
    var name by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddCategory = false },
      title = { Text("Add Menu Category") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle (optional)") }, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSaveCategory(MenuCategory(name = name, subtitle = subtitle, sortOrder = categories.size))
            showAddCategory = false
          },
          enabled = name.isNotBlank(),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("Cancel") } },
    )
  }

  editingProduct?.let { existing ->
    ProductEditorDialog(
      existing = existing,
      categories = categories,
      busy = busy,
      onDismiss = { editingProduct = null },
      onSave = { updated, uri ->
        onSaveProduct(updated, uri)
        editingProduct = null
      },
    )
  }
}

@Composable
private fun ProductEditorDialog(
  existing: MenuProduct,
  categories: List<MenuCategory>,
  busy: Boolean,
  onDismiss: () -> Unit,
  onSave: (MenuProduct, Uri?) -> Unit,
) {
  var name by remember { mutableStateOf(existing.name) }
  var description by remember { mutableStateOf(existing.description) }
  var priceRupees by remember { mutableStateOf(if (existing.basePricePaise > 0L) (existing.basePricePaise / 100.0).toString() else "") }
  var categoryId by remember { mutableStateOf(existing.categoryId.ifBlank { categories.firstOrNull()?.id.orEmpty() }) }
  var veg by remember { mutableStateOf(existing.veg) }
  var featured by remember { mutableStateOf(existing.featured) }
  var pickedUri by remember { mutableStateOf<Uri?>(null) }

  // Zero-permission Android Photo Picker (Google Play policy compliant)
  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri -> pickedUri = uri }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing.id.isBlank()) "New Menu Item" else "Edit Menu Item") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name") }, singleLine = true)
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") })
        OutlinedTextField(
          value = priceRupees,
          onValueChange = { priceRupees = it },
          label = { Text("Base Price (INR)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Vegetarian")
          Switch(checked = veg, onCheckedChange = { veg = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Featured Banner Item")
          Switch(checked = featured, onCheckedChange = { featured = it })
        }
        OutlinedButton(
          onClick = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(if (pickedUri != null) "Image selected (ready to upload)" else "Pick Image (Photo Picker)")
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !busy && name.isNotBlank() && (priceRupees.toDoubleOrNull() ?: -1.0) >= 0.0,
        onClick = {
          val paise = ((priceRupees.toDoubleOrNull() ?: 0.0) * 100.0).toLong()
          val defaultVariants = existing.variants.ifEmpty {
            listOf(
              ProductVariant("regular", "Regular", 0L),
              ProductVariant("large", "Large", 4000L),
            )
          }
          onSave(
            existing.copy(
              name = name,
              description = description,
              basePricePaise = paise,
              categoryId = categoryId,
              veg = veg,
              featured = featured,
              variants = defaultVariants,
            ),
            pickedUri,
          )
        },
      ) { Text("Save & Sync") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun AdminTablesQrScreen(
  staff: StaffMember,
  tables: List<DiningTable>,
  defaultTtlHours: Int,
  lastRotated: RotatedTableTokenResult?,
  busy: Boolean,
  onRotateTable: (String?, String, String, Int, Boolean, Int) -> Unit,
  onDismissRotated: () -> Unit,
) {
  val canManage = staff.permissions.has(StaffCapability.MANAGE_TABLES)
  val clipboard = LocalClipboardManager.current
  val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

  var showCreateDialog by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Tables & Expiring QR Tokens", style = MaterialTheme.typography.headlineMedium)
          Text(
            "Stored as SHA-256 hashes server-side. Rotating immediately invalidates old QR codes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (canManage) {
      item {
        PrimaryCafeButton(
          text = "Create Table & Generate QR Token",
          icon = Icons.Rounded.Add,
          onClick = { showCreateDialog = true },
          modifier = Modifier.fillMaxWidth().testTag("admin_create_table_button"),
        )
      }
    }

    if (tables.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.TableRestaurant,
          title = "No dining tables configured",
          subtitle = "Add your tables to issue expiring, regeneratable QR codes for Dine-In ordering.",
        )
      }
    } else {
      items(tables, key = { it.id }) { table ->
        val expired = table.tokenExpiresAtMillis in 1..System.currentTimeMillis()
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(1.dp, if (expired) RoastedTerracotta.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column {
                Text("Table ${table.tableNumber} · ${table.label.ifBlank { "Main Hall" }}", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Seats ${table.capacity} · Token v${table.tokenVersion}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = if (expired) RoastedTerracotta else SaffronGold)
            }
            Text(
              text = if (table.tokenExpiresAtMillis > 0L) {
                if (expired) "EXPIRED at ${dateFmt.format(Date(table.tokenExpiresAtMillis))}"
                else "Expires ${dateFmt.format(Date(table.tokenExpiresAtMillis))}"
              } else "Expiry pending",
              style = MaterialTheme.typography.labelSmall,
              color = if (expired) RoastedTerracotta else CardamomSage,
            )
            if (canManage) {
              OutlinedButton(
                onClick = {
                  onRotateTable(table.id, table.tableNumber, table.label, table.capacity, table.active, defaultTtlHours)
                },
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Regenerate QR Token (${defaultTtlHours}h TTL)")
              }
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(16.dp)) }
  }

  if (showCreateDialog) {
    var tableNumber by remember { mutableStateOf("T${tables.size + 1}") }
    var label by remember { mutableStateOf("Main Floor") }
    var capacity by remember { mutableStateOf("4") }
    var ttl by remember { mutableStateOf(defaultTtlHours.toString()) }
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      title = { Text("New Dine-In Table") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = tableNumber, onValueChange = { tableNumber = it }, label = { Text("Table Number (e.g. T1)") })
          OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Zone Label") })
          OutlinedTextField(value = capacity, onValueChange = { capacity = it.filter(Char::isDigit) }, label = { Text("Seating Capacity") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
          OutlinedTextField(value = ttl, onValueChange = { ttl = it.filter(Char::isDigit) }, label = { Text("Token Expiry (Hours)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onRotateTable(null, tableNumber, label, capacity.toIntOrNull() ?: 4, true, ttl.toIntOrNull() ?: defaultTtlHours)
            showCreateDialog = false
          },
          enabled = tableNumber.isNotBlank(),
        ) { Text("Create & Issue QR") }
      },
      dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
    )
  }

  lastRotated?.let { rotated ->
    AlertDialog(
      onDismissRequest = onDismissRotated,
      title = { Text("Fresh QR Token · Table ${rotated.tableNumber}") },
      text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
          TableTokenMatrixPreview(
            encodedPayload = rotated.qrPayload,
            tableNumber = rotated.tableNumber,
            version = rotated.tokenVersion,
          )
          Text(
            text = "Copy this token now (only its SHA-256 hash is stored in Firestore):",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            text = rotated.qrPayload,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          clipboard.setText(AnnotatedString(rotated.qrPayload))
          onDismissRotated()
        }) { Text("Copy Token") }
      },
      dismissButton = { TextButton(onClick = onDismissRotated) { Text("Done") } },
    )
  }
}
