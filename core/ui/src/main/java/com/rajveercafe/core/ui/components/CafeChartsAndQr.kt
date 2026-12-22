package com.rajveercafe.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rajveercafe.core.ui.theme.EspressoPrimary
import com.rajveercafe.core.ui.theme.JetBrainsMonoFamily
import com.rajveercafe.core.ui.theme.SaffronGold
import java.security.MessageDigest

data class SalesBarPoint(
  val label: String,
  val amountPaise: Long,
)

@Composable
fun SalesBarChart(
  points: List<SalesBarPoint>,
  title: String,
  modifier: Modifier = Modifier,
  barColor: Color = SaffronGold,
  highlightColor: Color = EspressoPrimary,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
      Spacer(Modifier.height(14.dp))

      if (points.isEmpty() || points.all { it.amountPaise <= 0L }) {
        Text(
          text = "No completed paid sales recorded in this period yet.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
          textAlign = TextAlign.Center,
        )
      } else {
        val maxVal = points.maxOf { it.amountPaise }.coerceAtLeast(1L)
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
        ) {
          val slotWidth = size.width / points.size.toFloat()
          val barWidth = (slotWidth * 0.56f).coerceAtMost(48f)
          points.forEachIndexed { idx, pt ->
            val ratio = (pt.amountPaise.toFloat() / maxVal.toFloat()).coerceIn(0.04f, 1f)
            val barHeight = size.height * ratio
            val x = idx * slotWidth + (slotWidth - barWidth) / 2f
            val y = size.height - barHeight
            drawRoundRect(
              color = if (pt.amountPaise == maxVal) highlightColor else barColor,
              topLeft = Offset(x, y),
              size = Size(barWidth, barHeight),
              cornerRadius = CornerRadius(10f, 10f),
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          points.forEach { pt ->
            Text(
              text = pt.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
              textAlign = TextAlign.Center,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

/**
 * Deterministic matrix graphic derived from the table token payload alongside copyable code.
 * For printed physical table QR stands, use the exported RAJVEER:<tableId>:<ver>:<token> string
 * with your thermal/QR printer or Firebase Admin portal.
 */
@Composable
fun TableTokenMatrixPreview(
  encodedPayload: String,
  tableNumber: String,
  version: Int,
  modifier: Modifier = Modifier,
) {
  val digest = MessageDigest.getInstance("SHA-256")
    .digest(encodedPayload.toByteArray(Charsets.UTF_8))

  Surface(
    color = Color.White,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.5.dp, EspressoPrimary.copy(alpha = 0.2f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "TABLE $tableNumber · v$version",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = EspressoPrimary,
      )
      Canvas(
        modifier = Modifier
          .size(152.dp)
          .background(Color.White)
      ) {
        val grid = 15
        val cell = size.width / grid.toFloat()

        fun drawFinder(rowOffset: Int, colOffset: Int) {
          for (r in 0..4) {
            for (c in 0..4) {
              val border = r == 0 || r == 4 || c == 0 || c == 4
              val center = r == 2 && c == 2
              if (border || center) {
                drawRect(
                  color = EspressoPrimary,
                  topLeft = Offset((colOffset + c) * cell, (rowOffset + r) * cell),
                  size = Size(cell, cell),
                )
              }
            }
          }
        }

        drawFinder(0, 0)
        drawFinder(0, grid - 5)
        drawFinder(grid - 5, 0)

        for (r in 0 until grid) {
          for (c in 0 until grid) {
            val inFinder = (r < 5 && c < 5) || (r < 5 && c >= grid - 5) || (r >= grid - 5 && c < 5)
            if (!inFinder) {
              val idx = (r * grid + c) % (digest.size * 8)
              val bit = ((digest[idx / 8].toInt() ushr (idx % 8)) and 1) == 1
              if (bit) {
                drawRect(
                  color = EspressoPrimary,
                  topLeft = Offset(c * cell, r * cell),
                  size = Size(cell, cell),
                )
              }
            }
          }
        }
      }
      Text(
        text = "Hash-locked token",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
        color = Color(0xFF6B5347),
      )
    }
  }
}
