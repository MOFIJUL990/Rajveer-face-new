package com.rajveercafe.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rajveercafe.core.common.OrderStatus
import com.rajveercafe.core.common.PaymentStatus
import com.rajveercafe.core.common.PricingCalculator
import com.rajveercafe.core.ui.theme.CardamomSage
import com.rajveercafe.core.ui.theme.CardamomTint
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.RoastedTerracotta
import com.rajveercafe.core.ui.theme.SaffronGold
import com.rajveercafe.core.ui.theme.SaffronTint
import com.rajveercafe.core.ui.theme.TerracottaTint

@Composable
fun OfflineBanner(
  isOnline: Boolean,
  modifier: Modifier = Modifier,
  message: String = "Offline — saving drafts only. Internet is required to confirm orders or payments.",
) {
  AnimatedVisibility(visible = !isOnline, modifier = modifier) {
    Surface(
      color = TerracottaTint,
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, RoastedTerracotta.copy(alpha = 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .testTag("offline_banner"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.CloudOff,
          contentDescription = "Offline indicator",
          tint = RoastedTerracotta,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = Color(0xFF5D1910),
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

@Composable
fun VegMark(veg: Boolean, modifier: Modifier = Modifier) {
  val accent = if (veg) CardamomSage else RoastedTerracotta
  Box(
    modifier = modifier
      .size(16.dp)
      .border(1.5.dp, accent, RoundedCornerShape(3.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .size(7.dp)
        .clip(CircleShape)
        .background(accent)
    )
  }
}

@Composable
fun InrPriceText(
  paise: Long,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurface,
  fontWeight: FontWeight = FontWeight.SemiBold,
) {
  Text(
    text = PricingCalculator.formatInr(paise),
    modifier = modifier,
    style = MaterialTheme.typography.titleMedium.copy(
      fontFamily = JetBrainsMonoFamily,
      fontWeight = fontWeight,
    ),
    color = color,
  )
}

@Composable
fun StatusPill(
  text: String,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(50),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      leadingIcon?.let {
        Icon(
          imageVector = it,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(13.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun OrderStatusBadge(status: OrderStatus, modifier: Modifier = Modifier) {
  val (bg, fg) = when (status) {
    OrderStatus.PLACED -> SaffronTint to Color(0xFF6B480A)
    OrderStatus.ACCEPTED -> Color(0xFFE3ECFA) to Color(0xFF1D437A)
    OrderStatus.PREPARING -> SaffronTint to Color(0xFF8C5A05)
    OrderStatus.READY -> CardamomTint to Color(0xFF184428)
    OrderStatus.COMPLETED -> CardamomTint to Color(0xFF13301E)
    OrderStatus.CANCELLED -> TerracottaTint to Color(0xFF691C12)
  }
  StatusPill(
    text = status.name,
    containerColor = bg,
    contentColor = fg,
    modifier = modifier,
  )
}

@Composable
fun PaymentStatusBadge(paymentStatus: PaymentStatus, method: String = "", modifier: Modifier = Modifier) {
  val label = when {
    paymentStatus == PaymentStatus.PAID && method.isNotBlank() -> "PAID · $method"
    else -> paymentStatus.name
  }
  val (bg, fg) = when (paymentStatus) {
    PaymentStatus.PAID -> CardamomTint to Color(0xFF13301E)
    PaymentStatus.PENDING -> SaffronTint to Color(0xFF7B4F06)
    PaymentStatus.VOIDED, PaymentStatus.REFUND_DUE -> TerracottaTint to Color(0xFF691C12)
  }
  StatusPill(text = label, containerColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun PrimaryCafeButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  loading: Boolean = false,
  icon: ImageVector? = null,
) {
  Button(
    onClick = onClick,
    enabled = enabled && !loading,
    shape = RoundedCornerShape(14.dp),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
    ),
    modifier = modifier.heightIn(min = 50.dp),
  ) {
    if (loading) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        color = MaterialTheme.colorScheme.onPrimary,
        strokeWidth = 2.dp,
      )
      Spacer(Modifier.width(10.dp))
    } else if (icon != null) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(text = text, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
fun PhoneVerificationGateCard(
  phoneNumber: String,
  phoneVerified: Boolean,
  onVerifyPhoneClick: () -> Unit,
  onRefreshStatus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = if (phoneVerified) CardamomTint.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(
      1.dp,
      if (phoneVerified) CardamomSage.copy(alpha = 0.5f) else SaffronGold.copy(alpha = 0.65f),
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("phone_verification_card"),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
          imageVector = if (phoneVerified) Icons.Rounded.VerifiedUser else Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = if (phoneVerified) CardamomSage else SaffronGold,
          modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (phoneVerified) "Mobile Verified for Ordering" else "Verify Mobile Number to Order",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = if (phoneVerified) {
              "Verified via Firebase SMS OTP${if (phoneNumber.isNotBlank()) " ($phoneNumber)" else ""}."
            } else {
              "Complete mobile number OTP verification before placing your order."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      VerificationStepRow(
        icon = Icons.Rounded.PhoneAndroid,
        title = if (phoneVerified && phoneNumber.isNotBlank()) phoneNumber else "Mobile Number (SMS OTP)",
        verified = phoneVerified,
        actionLabel = "Verify OTP",
        onAction = onVerifyPhoneClick,
        testTag = "verify_phone_step_button",
      )

      if (!phoneVerified) {
        OutlinedButton(
          onClick = onRefreshStatus,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("refresh_verification_button"),
        ) {
          Text("I've verified — Refresh status")
        }
      }
    }
  }
}

@Composable
private fun VerificationStepRow(
  icon: ImageVector,
  title: String,
  verified: Boolean,
  actionLabel: String,
  onAction: () -> Unit,
  testTag: String,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerLowest)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(icon, contentDescription = null, tint = if (verified) CardamomSage else MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    if (verified) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = "Verified",
        tint = CardamomSage,
        modifier = Modifier.size(22.dp),
      )
    } else {
      Button(
        onClick = onAction,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag(testTag),
      ) {
        Text(actionLabel, style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
fun OrderStatusStepper(status: OrderStatus, modifier: Modifier = Modifier) {
  if (status == OrderStatus.CANCELLED) {
    Surface(
      color = TerracottaTint,
      shape = RoundedCornerShape(14.dp),
      modifier = modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = RoastedTerracotta)
        Text(
          text = "This order was cancelled.",
          style = MaterialTheme.typography.titleSmall,
          color = Color(0xFF5D1910),
        )
      }
    }
    return
  }

  val steps = listOf(
    OrderStatus.PLACED,
    OrderStatus.ACCEPTED,
    OrderStatus.PREPARING,
    OrderStatus.READY,
    OrderStatus.COMPLETED,
  )
  val currentIdx = steps.indexOf(status).coerceAtLeast(0)

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    steps.forEachIndexed { idx, step ->
      val reached = idx <= currentIdx
      val active = idx == currentIdx
      Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(if (active) 28.dp else 22.dp)
            .clip(CircleShape)
            .background(
              when {
                reached -> if (active) SaffronGold else CardamomSage
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
              }
            ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
            contentDescription = step.name,
            tint = if (reached) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(if (active) 16.dp else 13.dp),
          )
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text = step.name.lowercase().replaceFirstChar { it.uppercase() },
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
          ),
          color = if (reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
fun EmptyStateCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(22.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (actionLabel != null && onAction != null) {
        Spacer(Modifier.height(4.dp))
        PrimaryCafeButton(text = actionLabel, onClick = onAction)
      }
    }
  }
}

@Composable
fun KpiMetricCard(
  label: String,
  value: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.tertiary,
  supportingText: String? = null,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(
          fontFamily = JetBrainsMonoFamily,
          fontWeight = FontWeight.Bold,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
      supportingText?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}
