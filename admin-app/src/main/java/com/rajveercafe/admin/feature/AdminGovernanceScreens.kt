package com.rajveercafe.admin.feature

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rajveercafe.core.common.AuditLogEntry
import com.rajveercafe.core.common.CafeBanner
import com.rajveercafe.core.common.CartItem
import com.rajveercafe.core.common.Coupon
import com.rajveercafe.core.common.CouponType
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.StaffCapability
import com.rajveercafe.core.common.StaffMember
import com.rajveercafe.core.common.StaffPermissions
import com.rajveercafe.core.common.StaffRole
import com.rajveercafe.core.common.TaxSettings
import com.rajveercafe.core.ui.components.EmptyStateCard
import com.rajveercafe.core.ui.components.PrimaryCafeButton
import com.rajveercafe.core.ui.components.StatusPill
import com.rajveercafe.core.ui.theme.CardamomTint
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.SaffronTint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminGovernanceAndSettingsScreen(
  staff: StaffMember,
  taxSettings: TaxSettings,
  coupons: List<Coupon>,
  banners: List<CafeBanner>,
  staffList: List<StaffMember>,
  auditLogs: List<AuditLogEntry>,
  busy: Boolean,
  onSaveTaxSettings: (TaxSettings) -> Unit,
  onSaveCoupon: (Coupon) -> Unit,
  onSaveBanner: (CafeBanner) -> Unit,
  onManageStaff: (String, String, StaffRole, Boolean, StaffPermissions) -> Unit,
  onSendBroadcast: (String, String) -> Unit,
) {
  var tabIdx by remember { mutableIntStateOf(0) }
  val tabs = listOf("GST/Tax", "Offers", "Staff", "Audit")

  Column(modifier = Modifier.fillMaxSize()) {
    TabRow(selectedTabIndex = tabIdx) {
      tabs.forEachIndexed { idx, label ->
        Tab(
          selected = tabIdx == idx,
          onClick = { tabIdx = idx },
          text = { Text(label) },
        )
      }
    }

    when (tabIdx) {
      0 -> TaxSettingsPane(
        canEdit = staff.permissions.has(StaffCapability.MANAGE_TAX_SETTINGS),
        initial = taxSettings,
        busy = busy,
        onSave = onSaveTaxSettings,
      )
      1 -> OffersAndBroadcastPane(
        canEditCoupons = staff.permissions.has(StaffCapability.MANAGE_COUPONS),
        coupons = coupons,
        busy = busy,
        onSaveCoupon = onSaveCoupon,
        onSendBroadcast = onSendBroadcast,
      )
      2 -> StaffPermissionsPane(
        actor = staff,
        staffList = staffList,
        busy = busy,
        onManageStaff = onManageStaff,
      )
      3 -> AuditLogsPane(
        canView = staff.permissions.has(StaffCapability.VIEW_AUDIT_LOGS),
        logs = auditLogs,
      )
    }
  }
}

@Composable
private fun TaxSettingsPane(
  canEdit: Boolean,
  initial: TaxSettings,
  busy: Boolean,
  onSave: (TaxSettings) -> Unit,
) {
  var gstEnabled by remember(initial) { mutableStateOf(initial.gstEnabled) }
  var cgstPct by remember(initial) { mutableStateOf((initial.cgstBps / 100.0).toString()) }
  var sgstPct by remember(initial) { mutableStateOf((initial.sgstBps / 100.0).toString()) }
  var inclusive by remember(initial) { mutableStateOf(initial.taxInclusive) }
  var gstin by remember(initial) { mutableStateOf(initial.gstin) }
  var packagingRupees by remember(initial) { mutableStateOf((initial.takeawayPackagingPaise / 100.0).toString()) }
  var qrTtlHours by remember(initial) { mutableStateOf(initial.qrDefaultTtlHours.toString()) }
  var supportPhone by remember(initial) { mutableStateOf(initial.supportPhone) }
  var supportEmail by remember(initial) { mutableStateOf(initial.supportEmail) }

  val draftSettings = TaxSettings(
    gstEnabled = gstEnabled,
    cgstBps = ((cgstPct.toDoubleOrNull() ?: 0.0) * 100).toInt().coerceIn(0, 2800),
    sgstBps = ((sgstPct.toDoubleOrNull() ?: 0.0) * 100).toInt().coerceIn(0, 2800),
    taxInclusive = inclusive,
    gstin = gstin,
    takeawayPackagingPaise = ((packagingRupees.toDoubleOrNull() ?: 0.0) * 100).toLong().coerceAtLeast(0L),
    qrDefaultTtlHours = qrTtlHours.toIntOrNull()?.coerceIn(1, 720) ?: 24,
    supportPhone = supportPhone,
    supportEmail = supportEmail,
  )

  val samplePreview = PricingCalculator.calculateBill(
    items = listOf(CartItem("sample", "s", "Sample Latte", 20000L, quantity = 1)),
    orderType = OrderType.TAKEAWAY,
    taxSettings = draftSettings,
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Configurable GST & Tax Settings", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Server-enforced on every order. Changes are recorded in the immutable audit log.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Enable GST Billing")
            Switch(checked = gstEnabled, onCheckedChange = { if (canEdit) gstEnabled = it }, enabled = canEdit)
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Menu Prices Are Tax-Inclusive")
            Switch(checked = inclusive, onCheckedChange = { if (canEdit) inclusive = it }, enabled = canEdit)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = cgstPct,
              onValueChange = { cgstPct = it },
              label = { Text("CGST %") },
              enabled = canEdit,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = sgstPct,
              onValueChange = { sgstPct = it },
              label = { Text("SGST %") },
              enabled = canEdit,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
          }
          OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN (printed on receipt)") }, enabled = canEdit, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = packagingRupees,
              onValueChange = { packagingRupees = it },
              label = { Text("Takeaway Fee (INR)") },
              enabled = canEdit,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = qrTtlHours,
              onValueChange = { qrTtlHours = it.filter(Char::isDigit) },
              label = { Text("QR TTL (Hours)") },
              enabled = canEdit,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
          OutlinedTextField(value = supportPhone, onValueChange = { supportPhone = it }, label = { Text("Support Phone") }, enabled = canEdit, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = supportEmail, onValueChange = { supportEmail = it }, label = { Text("Support Email") }, enabled = canEdit, modifier = Modifier.fillMaxWidth())
        }
      }
    }

    item {
      Surface(
        color = SaffronTint,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Live Sample Bill (₹200 Takeaway)", style = MaterialTheme.typography.titleSmall)
          Text(
            "Taxable: ${PricingCalculator.formatInr(samplePreview.taxablePaise)} | CGST: ${PricingCalculator.formatInr(samplePreview.cgstPaise)} | SGST: ${PricingCalculator.formatInr(samplePreview.sgstPaise)} | Pkg: ${PricingCalculator.formatInr(samplePreview.packagingFeePaise)}",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "Grand Total: ${PricingCalculator.formatInr(samplePreview.grandTotalPaise)}",
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
          )
        }
      }
    }

    if (canEdit) {
      item {
        PrimaryCafeButton(
          text = "Save GST & Tax Settings",
          icon = Icons.Rounded.Receipt,
          loading = busy,
          onClick = { onSave(draftSettings) },
          modifier = Modifier.fillMaxWidth().testTag("save_tax_settings_button"),
        )
      }
    } else {
      item {
        Text(
          "Read-only: Only an Owner or authorized Manager can change GST & tax settings.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    item { Spacer(Modifier.height(20.dp)) }
  }
}

@Composable
private fun OffersAndBroadcastPane(
  canEditCoupons: Boolean,
  coupons: List<Coupon>,
  busy: Boolean,
  onSaveCoupon: (Coupon) -> Unit,
  onSendBroadcast: (String, String) -> Unit,
) {
  var showNewCoupon by remember { mutableStateOf(false) }
  var bTitle by remember { mutableStateOf("") }
  var bBody by remember { mutableStateOf("") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Coupons & Offers", style = MaterialTheme.typography.titleLarge)
        if (canEditCoupons) {
          OutlinedButton(onClick = { showNewCoupon = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Add Coupon")
          }
        }
      }
    }

    if (coupons.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.ConfirmationNumber,
          title = "No coupons yet",
          subtitle = "Create capped flat or percent coupons validated server-side inside transactions.",
        )
      }
    } else {
      items(coupons, key = { it.id }) { c ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(c.code, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily))
              StatusPill(
                text = if (c.active) "ACTIVE" else "PAUSED",
                containerColor = if (c.active) CardamomTint else SaffronTint,
                contentColor = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(
              "Used ${c.usedCount}/${c.maxUses} · Min ${PricingCalculator.formatInr(c.minOrderPaise)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    item {
      HorizontalDivider(Modifier.padding(vertical = 8.dp))
      Text("Push Notification Broadcast", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(6.dp))
      OutlinedTextField(value = bTitle, onValueChange = { bTitle = it }, label = { Text("Offer Title") }, modifier = Modifier.fillMaxWidth())
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(value = bBody, onValueChange = { bBody = it }, label = { Text("Message Body") }, modifier = Modifier.fillMaxWidth())
      Spacer(Modifier.height(8.dp))
      PrimaryCafeButton(
        text = "Send Broadcast",
        icon = Icons.Rounded.Campaign,
        loading = busy,
        onClick = {
          onSendBroadcast(bTitle, bBody)
          bTitle = ""
          bBody = ""
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }

  if (showNewCoupon) {
    var code by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("1000") } // 10% bps
    var minOrder by remember { mutableStateOf("200") }
    var maxUses by remember { mutableStateOf("100") }
    AlertDialog(
      onDismissRequest = { showNewCoupon = false },
      title = { Text("Create Percent Coupon") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Code (e.g. RAJVEER10)") })
          OutlinedTextField(value = value, onValueChange = { value = it.filter(Char::isDigit) }, label = { Text("Discount in bps (1000 = 10%)") })
          OutlinedTextField(value = minOrder, onValueChange = { minOrder = it.filter(Char::isDigit) }, label = { Text("Min Order (INR)") })
          OutlinedTextField(value = maxUses, onValueChange = { maxUses = it.filter(Char::isDigit) }, label = { Text("Max Total Uses") })
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSaveCoupon(
              Coupon(
                code = code.trim(),
                type = CouponType.PERCENT_BPS,
                value = value.toLongOrNull() ?: 1000L,
                minOrderPaise = (minOrder.toLongOrNull() ?: 0L) * 100L,
                maxDiscountPaise = 10000L,
                maxUses = maxUses.toIntOrNull() ?: 100,
                active = true,
              )
            )
            showNewCoupon = false
          },
          enabled = code.isNotBlank(),
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showNewCoupon = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun StaffPermissionsPane(
  actor: StaffMember,
  staffList: List<StaffMember>,
  busy: Boolean,
  onManageStaff: (String, String, StaffRole, Boolean, StaffPermissions) -> Unit,
) {
  val isOwner = actor.role == StaffRole.OWNER && actor.permissions.manageStaff
  var showAddStaff by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Owner & Staff RBAC", style = MaterialTheme.typography.titleLarge)
      Text(
        "No public admin signup. Role changes sync custom claims & revoke stale tokens server-side.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (isOwner) {
      item {
        PrimaryCafeButton(
          text = "Assign Staff / Update Permissions",
          icon = Icons.Rounded.Add,
          onClick = { showAddStaff = true },
          modifier = Modifier.fillMaxWidth().testTag("admin_manage_staff_button"),
        )
      }
    }

    if (staffList.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.Security,
          title = "No staff entries yet",
          subtitle = "First Owner is bootstrapped strictly offline via the Admin SDK CLI script.",
        )
      }
    } else {
      items(staffList, key = { it.uid }) { member ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(member.displayName.ifBlank { member.email }, style = MaterialTheme.typography.titleSmall)
              StatusPill(
                text = "${member.role.name} · ${if (member.active) "ACTIVE" else "DISABLED"}",
                containerColor = if (member.active) CardamomTint else SaffronTint,
                contentColor = MaterialTheme.colorScheme.onSurface,
              )
            }
            Text(member.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
              "Pay: ${member.permissions.confirmPayments} · Menu: ${member.permissions.manageMenu} · QR: ${member.permissions.manageTables} · GST: ${member.permissions.manageTaxSettings}",
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }
    }
  }

  if (showAddStaff) {
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var confirmPayments by remember { mutableStateOf(true) }
    var manageMenu by remember { mutableStateOf(false) }
    var manageTables by remember { mutableStateOf(false) }
    AlertDialog(
      onDismissRequest = { showAddStaff = false },
      title = { Text("Assign Staff Account") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Existing Firebase User Email") })
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") })
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Confirm Cash/UPI Payments")
            Switch(checked = confirmPayments, onCheckedChange = { confirmPayments = it })
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Manage Menu")
            Switch(checked = manageMenu, onCheckedChange = { manageMenu = it })
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Manage Tables & QR")
            Switch(checked = manageTables, onCheckedChange = { manageTables = it })
          }
        }
      },
      confirmButton = {
        Button(
          enabled = !busy && email.contains("@"),
          onClick = {
            val perms = StaffPermissions(
              manageOrders = true,
              confirmPayments = confirmPayments,
              manageMenu = manageMenu,
              manageTables = manageTables,
            )
            onManageStaff(email, name, StaffRole.STAFF, true, perms)
            showAddStaff = false
          },
        ) { Text("Grant Access") }
      },
      dismissButton = { TextButton(onClick = { showAddStaff = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun AuditLogsPane(
  canView: Boolean,
  logs: List<AuditLogEntry>,
) {
  val fmt = remember { SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.getDefault()) }

  if (!canView) {
    Column(Modifier.padding(16.dp)) {
      EmptyStateCard(
        icon = Icons.Rounded.History,
        title = "Restricted",
        subtitle = "Audit logs are visible to Owner and Manager roles.",
      )
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (logs.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.History,
          title = "No audit events yet",
          subtitle = "Payment captures, reversals, GST edits, QR rotations, and RBAC changes appear here.",
        )
      }
    } else {
      items(logs, key = { it.id }) { log ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(log.action, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily))
            Text(log.summary, style = MaterialTheme.typography.bodySmall)
            Text(
              "${log.actorRole} (${log.actorName.ifBlank { log.actorUid.take(6) }}) · ${if (log.createdAtMillis > 0L) fmt.format(Date(log.createdAtMillis)) else "Pending"}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
