package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object SchoolOSSpace {
    val none = 0.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val screen = 20.dp
    val card = 16.dp
}
object SchoolOSSize {
    val compactBreakpoint = 600.dp
    val drawerMax = 320.dp
    val formMax = 480.dp
    val dialogBodyMax = 420.dp
    val floatingActionClearance = 96.dp
    val pickerListMax = 240.dp
    const val formHeightFraction = 0.9f
    val progressStroke = 2.dp
    val hairline = 1.dp
    val buttonMinWidth = 64.dp
    val iconAction = 40.dp
    val button = 44.dp
    val stickyAction = 52.dp
    val field = 48.dp
    val touch = 48.dp
    val row = 56.dp
    val twoLineRow = 68.dp
    val quickActionMin = 96.dp
    val icon = 20.dp
    val buttonIcon = 18.dp
    val topBar = 60.dp
    val pill = 26.dp
    val contentMax = 600.dp
    val sheetMax = 720.dp
    val tile = 44.dp
    val navBarMax = 440.dp
}
object SchoolOSShape {
    val control = RoundedCornerShape(14.dp)
    val tile = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val hero = RoundedCornerShape(28.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val drawer = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    val pill = RoundedCornerShape(50)
}
val SchoolOSShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = SchoolOSShape.control,
    medium = RoundedCornerShape(16.dp), large = SchoolOSShape.card, extraLarge = SchoolOSShape.hero
)
private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(
    fontFamily = FontFamily.Default, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight,
    letterSpacing = spacing.sp
)
val SchoolOSTypography = Typography(
    displayLarge = type(36,42,FontWeight.Bold,-0.6), displayMedium = type(32,38,FontWeight.Bold,-0.5),
    displaySmall = type(28,34,FontWeight.Bold,-0.4), headlineLarge = type(28,34,FontWeight.Bold,-0.4),
    headlineMedium = type(24,30,FontWeight.Bold,-0.3), headlineSmall = type(22,26,FontWeight.Bold,-0.2),
    titleLarge = type(20,26,FontWeight.SemiBold,-0.1), titleMedium = type(16,22,FontWeight.SemiBold),
    titleSmall = type(14,20,FontWeight.SemiBold), bodyLarge = type(15,22), bodyMedium = type(14,20),
    bodySmall = type(12,16), labelLarge = type(14,18,FontWeight.SemiBold),
    labelMedium = type(12,16,FontWeight.Medium,0.1), labelSmall = type(11,14,FontWeight.Medium,0.2)
)
