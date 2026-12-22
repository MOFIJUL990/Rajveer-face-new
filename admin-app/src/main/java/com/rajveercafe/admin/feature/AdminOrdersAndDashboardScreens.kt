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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CoffeeMaker
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RoomService
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rajveercafe.core.common.CafeOrder
import com.rajveercafe.core.common.OrderStateMachine
import com.rajveercafe.core.common.OrderStatus
import com.rajveercafe.core.common.OrderType
import com.rajveercafe.core.common.PaymentMethod
import com.rajveercafe.core.common.PaymentStatus
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.common.StaffCapability
import com.rajveercafe.core.common.StaffMember
import com.rajveercafe.core.ui.components.EmptyStateCard
import com.rajveercafe.core.ui.components.InrPriceText
import com.rajveercafe.core.ui.components.KpiMetricCard
import com.rajveercafe.core.ui.components.OrderStatusBadge
import com.rajveercafe.core.ui.components.PaymentStatusBadge
import com.rajveercafe.core.ui.components.SalesBarChart
import com.rajveercafe.core.ui.components.SalesBarPoint
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.RoastedTerracotta
import com.rajveercafe.core.ui.theme.SaffronGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminDashboardScreen(
  staff: StaffMember,
  stats: AdminDashboardStats,
  orders: List<CafeOrder>,
  onOpenOrders: () -> Unit,
) {
  val chartPoints = remember(orders) {
    val fmt = SimpleDateFormat("EEE", Locale.US)
    val grouped = orders
      .filter { it.paymentStatus == PaymentStatus.PAID && it.status != OrderStatus.CANCELLED && it.createdAtMillis > 0L }
      .groupBy { fmt.format(Date(it.createdAtMillis)) }
      .map { (day, list) -> SalesBarPoint(day, list.sumOf { it.grandTotalPaise }) }
    grouped.takeLast(7)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Cafe Command Center", style = MaterialTheme.typography.headlineMedium)
        Text(
          "Signed in as ${staff.displayName.ifBlank { staff.email }} · ${staff.role.name}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        KpiMetricCard(
          label = "Today Sales",
          value = PricingCalculator.formatInr(stats.todaySalesPaise),
          icon = Icons.Rounded.CurrencyRupee,
          accentColor = CardamomSage,
          supportingText = "GST: ${PricingCalculator.formatInr(stats.todayGstPaise)}",
          modifier = Modifier.weight(1f),
        )
        KpiMetricCard(
          label = "Today Orders",
          value = stats.todayOrders.toString(),
          icon = Icons.Rounded.ReceiptLong,
          accentColor = SaffronGold,
          supportingText = "${stats.unpaidCount} unpaid",
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        KpiMetricCard(
          label = "Pending",
          value = stats.pendingCount.toString(),
          icon = Icons.Rounded.PendingActions,
          accentColor = SaffronGold,
          modifier = Modifier.weight(1f),
        )
        KpiMetricCard(
          label = "Preparing",
          value = stats.preparingCount.toString(),
          icon = Icons.Rounded.CoffeeMaker,
          accentColor = Color(0xFF8C5A05),
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        KpiMetricCard(
          label = "Ready",
          value = stats.readyCount.toString(),
          icon = Icons.Rounded.RoomService,
          accentColor = CardamomSage,
          modifier = Modifier.weight(1f),
        )
        KpiMetricCard(
          label = "Completed",
          value = stats.completedCount.toString(),
          icon = Icons.Rounded.CheckCircle,
          accentColor = CardamomSage,
          supportingText = "${stats.cancelledCount} cancelled",
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      SalesBarChart(
        points = chartPoints,
        title = "Paid Counter Sales Trend",
      )
    }

    item {
      Button(
        onClick = onOpenOrders,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp),
      ) {
        Text("Manage Live Order Queue (${stats.pendingCount + stats.preparingCount + stats.readyCount} active)")
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }
}

@Composable
fun AdminOrdersScreen(
  staff: StaffMember,
  orders: List<CafeOrder>,
  busy: Boolean,
  onTransition: (CafeOrder, OrderStatus, String) -> Unit,
  onConfirmPayment: (CafeOrder, PaymentMethod) -> Unit,
  onReversePayment: (CafeOrder, String) -> Unit,
) {
  var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
  var paymentDialogOrder by remember { mutableStateOf<CafeOrder?>(null) }
  var cancelDialogOrder by remember { mutableStateOf<CafeOrder?>(null) }
  var reverseDialogOrder by remember { mutableStateOf<CafeOrder?>(null) }

  val filtered = orders.filter { statusFilter == null || it.status == statusFilter }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Live Orders & Counter Settlement", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Validated transitions with optimistic version checks. Counter Cash/UPI only.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = statusFilter == null,
            onClick = { statusFilter = null },
            label = { Text("All (${orders.size})") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
        items(OrderStatus.entries) { st ->
          FilterChip(
            selected = statusFilter == st,
            onClick = { statusFilter = if (statusFilter == st) null else st },
            label = { Text(st.name) },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        EmptyStateCard(
          icon = Icons.Rounded.ReceiptLong,
          title = "No orders in this queue",
          subtitle = "New verified dine-in and takeaway orders appear here in real time.",
        )
      }
    } else {
      items(filtered, key = { it.id }) { order ->
        val nextStatuses = OrderStateMachine.allowedNextStatuses(order, staff.role, staff.permissions)
        val canRecordPayment = staff.permissions.has(StaffCapability.CONFIRM_PAYMENTS) &&
          order.status != OrderStatus.CANCELLED &&
          order.paymentStatus == PaymentStatus.PENDING
        val canReverse = staff.permissions.has(StaffCapability.VOID_PAID_ORDER) &&
          order.paymentStatus == PaymentStatus.PAID

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_order_card_${order.id}"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = "${order.orderCode.ifBlank { order.id.take(8) }}  ·  v${order.version}",
                  style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                )
                Text(
                  text = buildString {
                    append(if (order.orderType == OrderType.DINE_IN) "DINE-IN T${order.tableNumber}" else "TAKEAWAY ${order.pickupToken}")
                    if (order.customerName.isNotBlank()) append(" · ${order.customerName}")
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              OrderStatusBadge(order.status)
            }

            Text(
              text = order.items.joinToString("\n") { "• ${it.quantity}× ${it.productName} ${it.variantName}".trim() },
              style = MaterialTheme.typography.bodyMedium,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              PaymentStatusBadge(order.paymentStatus, order.paymentMethod)
              InrPriceText(paise = order.grandTotalPaise, fontWeight = FontWeight.Bold)
            }

            HorizontalDivider()

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (canRecordPayment) {
                Button(
                  onClick = { paymentDialogOrder = order },
                  enabled = !busy,
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = CardamomSage),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("confirm_payment_button_${order.id}"),
                ) {
                  Text("Record Pay")
                }
              }

              nextStatuses.filter { it != OrderStatus.CANCELLED }.forEach { target ->
                Button(
                  onClick = { onTransition(order, target, "") },
                  enabled = !busy,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                ) {
                  Text(target.name.lowercase().replaceFirstChar { it.uppercase() })
                }
              }

              if (nextStatuses.contains(OrderStatus.CANCELLED)) {
                OutlinedButton(
                  onClick = { cancelDialogOrder = order },
                  enabled = !busy,
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, RoastedTerracotta.copy(alpha = 0.6f)),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Cancel", color = RoastedTerracotta)
                }
              }
            }

            if (canReverse) {
              TextButton(
                onClick = { reverseDialogOrder = order },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Void / Reverse Paid Entry (Audit-logged)", color = RoastedTerracotta)
              }
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }

  paymentDialogOrder?.let { order ->
    AlertDialog(
      onDismissRequest = { paymentDialogOrder = null },
      icon = { androidx.compose.material3.Icon(Icons.Rounded.Payments, contentDescription = null) },
      title = { Text("Confirm Counter Payment") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Order ${order.orderCode} — Exact server amount:")
          InrPriceText(paise = order.grandTotalPaise, fontWeight = FontWeight.Bold)
          Text(
            "Only confirm AFTER receiving Cash or UPI at the Rajveer Cafe counter. This creates an immutable audit-logged payment record.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              onConfirmPayment(order, PaymentMethod.CASH)
              paymentDialogOrder = null
            },
            modifier = Modifier.testTag("pay_cash_confirm_button"),
          ) {
            Text("Paid Cash")
          }
          Button(
            onClick = {
              onConfirmPayment(order, PaymentMethod.UPI)
              paymentDialogOrder = null
            },
            colors = ButtonDefaults.buttonColors(containerColor = CardamomSage),
            modifier = Modifier.testTag("pay_upi_confirm_button"),
          ) {
            Text("Paid UPI")
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { paymentDialogOrder = null }) { Text("Close") }
      },
    )
  }

  cancelDialogOrder?.let { order ->
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { cancelDialogOrder = null },
      icon = { androidx.compose.material3.Icon(Icons.Rounded.Cancel, contentDescription = null, tint = RoastedTerracotta) },
      title = { Text("Cancel Order ${order.orderCode}") },
      text = {
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Cancellation reason") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onTransition(order, OrderStatus.CANCELLED, reason.ifBlank { "Cancelled by staff" })
            cancelDialogOrder = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = RoastedTerracotta),
        ) {
          Text("Confirm Cancel")
        }
      },
      dismissButton = {
        TextButton(onClick = { cancelDialogOrder = null }) { Text("Keep") }
      },
    )
  }

  reverseDialogOrder?.let { order ->
    var reason by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { reverseDialogOrder = null },
      icon = { androidx.compose.material3.Icon(Icons.Rounded.Undo, contentDescription = null, tint = RoastedTerracotta) },
      title = { Text("Reverse Payment · ${order.orderCode}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Creates an append-only REVERSAL ledger entry without modifying the original payment record.", style = MaterialTheme.typography.bodySmall)
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Audit reason (required)") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onReversePayment(order, reason)
            reverseDialogOrder = null
          },
          enabled = reason.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = RoastedTerracotta),
        ) {
          Text("Record Reversal")
        }
      },
      dismissButton = {
        TextButton(onClick = { reverseDialogOrder = null }) { Text("Cancel") }
      },
    )
  }
}
