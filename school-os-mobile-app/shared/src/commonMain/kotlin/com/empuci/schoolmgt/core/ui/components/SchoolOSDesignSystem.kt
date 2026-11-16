package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.empuci.schoolmgt.core.ui.theme.*

/** Compatibility facade for screens migrated in later phases. No independent colour palette. */
object SchoolOSDesign {
    val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val Navy: Color @Composable get() = MaterialTheme.colorScheme.primary
    val DarkNavy: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val Blue: Color @Composable get() = MaterialTheme.colorScheme.primary
    val Canvas: Color @Composable get() = MaterialTheme.colorScheme.background
    val Border: Color @Composable get() = MaterialTheme.colorScheme.outline
    val SoftBlue: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val SoftMint: Color @Composable get() = LocalSchoolOSStatus.current.success
    val MintText: Color @Composable get() = LocalSchoolOSStatus.current.onSuccess
    val SoftLavender: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val LavenderText: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val White: Color @Composable get() = MaterialTheme.colorScheme.surface
    val PanelShape = SchoolOSShape.card
    val TileShape = SchoolOSShape.card
}

@Composable
fun SchoolOSPanel(modifier: Modifier = Modifier, background: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.shadow(1.dp, SchoolOSShape.card, clip = false)
        .background(background, SchoolOSShape.card)
        .border(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant, SchoolOSShape.card)
        .padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), content = content)
}
@Composable
fun SchoolOSSectionHeading(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
fun SchoolOSMetric(value: String, label: String, modifier: Modifier = Modifier) {
    SchoolOSPanel(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
fun SchoolOSLabelPill(label: String, background: Color = LocalSchoolOSStatus.current.success,
    foreground: Color = LocalSchoolOSStatus.current.onSuccess, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = SchoolOSSize.pill).background(background, SchoolOSShape.pill)
        .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.xs), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = foreground)
    }
}
@Composable
fun SchoolOSEmptyState(title: String, description: String, modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Inbox) {
    Column(modifier.fillMaxWidth().padding(vertical = SchoolOSSpace.xl, horizontal = SchoolOSSpace.lg),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        SchoolOSIconTile(icon, size = 64.dp)
        Spacer(Modifier.height(SchoolOSSpace.xs))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(description, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
