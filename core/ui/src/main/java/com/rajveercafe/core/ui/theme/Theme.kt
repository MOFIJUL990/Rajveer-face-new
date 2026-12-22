package com.rajveercafe.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rajveercafe.core.ui.R

val PlayfairDisplayFamily = FontFamily(
  Font(R.font.playfair_display, FontWeight.Normal),
  Font(R.font.playfair_display, FontWeight.SemiBold),
  Font(R.font.playfair_display, FontWeight.Bold),
)

val PlusJakartaSansFamily = FontFamily(
  Font(R.font.plus_jakarta_sans, FontWeight.Normal),
  Font(R.font.plus_jakarta_sans, FontWeight.Medium),
  Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
  Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val JetBrainsMonoFamily = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
  Font(R.font.jetbrains_mono, FontWeight.Medium),
  Font(R.font.jetbrains_mono, FontWeight.SemiBold),
)

val RajveerTypography = Typography(
  displayLarge = TextStyle(
    fontFamily = PlayfairDisplayFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 36.sp,
    lineHeight = 42.sp,
    letterSpacing = (-0.5).sp,
  ),
  displayMedium = TextStyle(
    fontFamily = PlayfairDisplayFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 30.sp,
    lineHeight = 36.sp,
  ),
  headlineLarge = TextStyle(
    fontFamily = PlayfairDisplayFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 26.sp,
    lineHeight = 32.sp,
  ),
  headlineMedium = TextStyle(
    fontFamily = PlayfairDisplayFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
  ),
  titleLarge = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
  ),
  titleMedium = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.5.sp,
    lineHeight = 20.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = JetBrainsMonoFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.4.sp,
  ),
)

val RajveerShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

private val LightColors = lightColorScheme(
  primary = EspressoPrimary,
  onPrimary = CreamCanvas,
  primaryContainer = SaffronTint,
  onPrimaryContainer = EspressoInk,
  secondary = CardamomSage,
  onSecondary = Color.White,
  secondaryContainer = CardamomTint,
  onSecondaryContainer = Color(0xFF13301E),
  tertiary = SaffronGold,
  onTertiary = OnSaffron,
  tertiaryContainer = SaffronTint,
  onTertiaryContainer = EspressoInk,
  background = CreamCanvas,
  onBackground = EspressoInk,
  surface = CreamCanvas,
  onSurface = EspressoInk,
  surfaceVariant = AlmondCardSurface,
  onSurfaceVariant = MochaInkMuted,
  surfaceContainerLowest = Color(0xFFFFFDF9),
  surfaceContainerLow = OatLatteSurface,
  surfaceContainer = AlmondCardSurface,
  surfaceContainerHigh = WarmParchmentSurface,
  surfaceContainerHighest = Color(0xFFDCC9AF),
  outline = EspressoBorder,
  outlineVariant = Color(0xFFE2D3BE),
  error = RoastedTerracotta,
  onError = Color.White,
  errorContainer = TerracottaTint,
  onErrorContainer = Color(0xFF5D1910),
)

private val DarkColors = darkColorScheme(
  primary = SaffronGlowDark,
  onPrimary = Color(0xFF281A04),
  primaryContainer = DeepBeanContainer,
  onPrimaryContainer = IvoryText,
  secondary = Color(0xFF7CB891),
  onSecondary = Color(0xFF0E2918),
  secondaryContainer = Color(0xFF223D2D),
  onSecondaryContainer = Color(0xFFD3EEDC),
  tertiary = SaffronGoldBright,
  onTertiary = OnSaffron,
  tertiaryContainer = Color(0xFF473211),
  onTertiaryContainer = SaffronTint,
  background = DarkRoastCanvas,
  onBackground = IvoryText,
  surface = DarkRoastCanvas,
  onSurface = IvoryText,
  surfaceVariant = DarkRoastElevated,
  onSurfaceVariant = WarmStoneMuted,
  surfaceContainerLowest = Color(0xFF140E0A),
  surfaceContainerLow = DarkRoastCard,
  surfaceContainer = DarkRoastElevated,
  surfaceContainerHigh = Color(0xFF392B22),
  surfaceContainerHighest = Color(0xFF443329),
  outline = DarkRoastBorder,
  outlineVariant = Color(0xFF3B2D24),
  error = Color(0xFFE87A6D),
  onError = Color(0xFF3E0F09),
  errorContainer = Color(0xFF5A1D15),
  onErrorContainer = Color(0xFFFFDAD4),
)

@Composable
fun RajveerCafeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    typography = RajveerTypography,
    shapes = RajveerShapes,
    content = content,
  )
}
