package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.ui.theme.*

/*
 * SchoolOS "Aurora" visual building blocks.
 * Purely presentational: nothing here touches state, networking or navigation.
 */

internal class SchoolOSAccent(val container: Color, val content: Color)

/** Rotating accent pairs so module icons are colourful while staying on-brand in light and dark. */
@Composable
internal fun schoolOSAccent(index: Int): SchoolOSAccent {
    val c = MaterialTheme.colorScheme
    val s = LocalSchoolOSStatus.current
    return when (((index % 5) + 5) % 5) {
        0 -> SchoolOSAccent(c.primaryContainer, c.onPrimaryContainer)
        1 -> SchoolOSAccent(c.tertiaryContainer, c.onTertiaryContainer)
        2 -> SchoolOSAccent(c.secondaryContainer, c.onSecondaryContainer)
        3 -> SchoolOSAccent(s.warning, s.onWarning)
        else -> SchoolOSAccent(s.success, s.onSuccess)
    }
}

/** Brand gradient + the readable "ink" colour that sits on top of it. */
@Composable
internal fun schoolOSHeroPalette(): Pair<Brush, Color> {
    val s = MaterialTheme.colorScheme
    if (s.surface.luminance() < 0.2f) {
        val end = lerp(s.primaryContainer, s.secondary, 0.22f)
        return Brush.linearGradient(listOf(s.primaryContainer, end)) to s.onPrimaryContainer
    }
    val ink = schoolBrandInk(s.primary)
    val mixed = lerp(s.primary, s.secondary, 0.40f)
    val tail = if (schoolBrandInk(mixed) == ink) mixed
        else lerp(s.primary, if (ink == Color.White) Color.Black else Color.White, 0.30f)
    return Brush.linearGradient(listOf(lerp(s.primary, Color.White, 0.10f), s.primary, tail)) to ink
}

/** Soft decorative rings drawn behind content; has no effect on layout size. */
internal fun Modifier.schoolOSGlow(ink: Color): Modifier = drawBehind {
    drawCircle(ink.copy(alpha = 0.09f), radius = 110.dp.toPx(), center = Offset(size.width - 16.dp.toPx(), 4.dp.toPx()))
    drawCircle(ink.copy(alpha = 0.06f), radius = 80.dp.toPx(), center = Offset(24.dp.toPx(), size.height))
}

/** Gradient hero surface for the top of a screen. Text/icons inside default to the readable ink colour. */
@Composable
fun SchoolOSHeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val (brush, ink) = schoolOSHeroPalette()
    val glow = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth()
        .shadow(10.dp, SchoolOSShape.hero, clip = false, ambientColor = glow.copy(alpha = 0.25f), spotColor = glow.copy(alpha = 0.35f))
        .clip(SchoolOSShape.hero).background(brush).schoolOSGlow(ink)) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.xl), content = content)
        }
    }
}

@Composable
fun SchoolOSAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 48.dp, onHero: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val bg = if (onHero) LocalContentColor.current.copy(alpha = 0.18f) else c.primaryContainer
    val fg = if (onHero) LocalContentColor.current else c.onPrimaryContainer
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"
    Box(modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(initial, color = fg, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun SchoolOSIconTile(icon: ImageVector, modifier: Modifier = Modifier, accent: Int = 0, size: Dp = SchoolOSSize.tile) {
    val a = schoolOSAccent(accent)
    Box(modifier.size(size).clip(SchoolOSShape.tile).background(a.container), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(SchoolOSSize.icon + 2.dp), tint = a.content)
    }
}

/** Rounded, softly lifted card. Pass [onClick] to make the whole card tappable. */
@Composable
fun SchoolOSCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val border = BorderStroke(SchoolOSSize.hairline, c.outlineVariant)
    if (onClick == null) Surface(modifier, shape = SchoolOSShape.card, color = c.surface, border = border,
        shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), content = content)
    } else Surface(onClick = onClick, modifier = modifier, shape = SchoolOSShape.card, color = c.surface,
        border = border, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), content = content)
    }
}

/** One module entry: tinted icon tile, title, one-line description and a chevron. */
@Composable
fun SchoolOSModuleCard(title: String, description: String, icon: ImageVector, modifier: Modifier = Modifier,
    accent: Int = 0, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            SchoolOSIconTile(icon, accent = accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(description, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) trailing()
            else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                Modifier.size(SchoolOSSize.icon), tint = c.onSurfaceVariant)
        }
    }
    val border = BorderStroke(SchoolOSSize.hairline, c.outlineVariant)
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface,
        border = border, shadowElevation = 1.dp) { body() }
    else Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface,
        border = border, shadowElevation = 1.dp) { body() }
}

/** Big-number tile with an icon, used for school totals. */
@Composable
fun SchoolOSStatTile(value: String, label: String, icon: ImageVector, modifier: Modifier = Modifier, accent: Int = 0) {
    SchoolOSCard(modifier) {
        SchoolOSIconTile(icon, accent = accent, size = 40.dp)
        Spacer(Modifier.height(SchoolOSSpace.md))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Section title with an optional count badge. */
@Composable
fun SchoolOSSectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (count != null) SchoolOSLabelPill(count.toString(), MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
