package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.ui.theme.*

/*
 * SchoolOS "Aurora" screen-level building blocks shared by every module.
 * Presentation only: all state and callbacks stay in the calling screen.
 */

/** Standard module screen: friendly header (back, title, subtitle, actions) + optional floating action. */
@Composable
fun SchoolOSScreen(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingAction: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(modifier, containerColor = MaterialTheme.colorScheme.background,
        topBar = { SchoolOSScreenHeader(title, onBack, subtitle = subtitle, actions = actions) },
        floatingActionButton = { floatingAction?.invoke() }) { padding -> content(padding) }
}

@Composable
fun SchoolOSScreenHeader(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().background(c.background).statusBarsPadding()
        .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        if (onBack != null) SchoolOSIconButton(onClick = onBack) {
            SchoolOSActionIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
        }
        Column(Modifier.weight(1f).padding(start = if (onBack == null) SchoolOSSpace.sm else SchoolOSSpace.none)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
        SchoolOSNotificationBell()
        SchoolOSMenuButton()
    }
}

/** Primary create action: a large pill that floats above the list. */
@Composable
fun SchoolOSFab(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(onClick = onClick, modifier = modifier, shape = SchoolOSShape.pill,
        containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        icon = { Icon(icon, null, Modifier.size(SchoolOSSize.icon)) },
        text = { Text(label, style = MaterialTheme.typography.labelLarge) })
}

/** Pill search field. Fires [onSearch] from the keyboard's search key. */
@Composable
fun SchoolOSSearchBar(value: String, onValueChange: (String) -> Unit, placeholder: String,
    modifier: Modifier = Modifier, onSearch: () -> Unit = {}, enabled: Boolean = true) {
    SchoolOSTextField(value, onValueChange, "", modifier.fillMaxWidth(), placeholder = placeholder, enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        leading = { Icon(Icons.Filled.Search, null, Modifier.size(SchoolOSSize.icon), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailing = if (value.isNotEmpty()) ({
            SchoolOSIconAction(onClick = { onValueChange(""); onSearch() }, description = "Clear search", icon = Icons.Filled.Close)
        }) else null)
}

/** Horizontally scrolling single-choice chips (filters, quick pickers). */
@Composable
fun <T> SchoolOSChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        options.forEach { (id, title) ->
            FilterChip(selected = selected == id, onClick = { onSelect(id) }, enabled = enabled,
                label = { Text(title, style = MaterialTheme.typography.labelLarge) }, shape = SchoolOSShape.pill,
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer))
        }
    }
}

/** Labelled single choice for short lists (gender, type, status): chips instead of a dropdown. */
@Composable
fun <T> SchoolOSChoiceField(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        SchoolOSChoiceChips(options, selected, onSelect, enabled = enabled && !LocalSchoolOSFormBusy.current)
    }
}

/** Switch with title + explanation, for yes/no settings. */
@Composable
fun SchoolOSSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true) {
    Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.control, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (!description.isNullOrBlank()) Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked, onCheckedChange, enabled = enabled && !LocalSchoolOSFormBusy.current)
        }
    }
}

/** Groups related fields inside a form under a short heading. */
@Composable
fun SchoolOSFormSection(title: String, modifier: Modifier = Modifier, description: String? = null,
    content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (!description.isNullOrBlank()) Text(description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

/** Person/record row: avatar, name, secondary line, optional status pill, chevron. */
@Composable
fun SchoolOSPersonRow(name: String, modifier: Modifier = Modifier, subtitle: String? = null,
    status: String? = null, statusKind: SchoolOSStatus = SchoolOSStatus.Neutral,
    onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            SchoolOSAvatar(name, size = SchoolOSSize.tile)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!status.isNullOrBlank()) SchoolOSStatusPill(status, statusKind)
            if (trailing != null) trailing()
            else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(SchoolOSSize.icon), tint = c.onSurfaceVariant)
        }
    }
    val border = BorderStroke(SchoolOSSize.hairline, c.outlineVariant)
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface, border = border, shadowElevation = 1.dp) { body() }
    else Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface, border = border, shadowElevation = 1.dp) { body() }
}

/** Profile hero: large avatar, name and a line of tags. */
@Composable
fun SchoolOSProfileHeader(name: String, modifier: Modifier = Modifier, subtitle: String? = null,
    tags: List<String> = emptyList(), photoBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null) {
    SchoolOSHeroCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (photoBitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = photoBitmap,
                    contentDescription = "$name photo",
                    modifier = Modifier.size(SchoolOSSize.touch + SchoolOSSpace.md).clip(androidx.compose.foundation.shape.CircleShape),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                SchoolOSAvatar(name, size = SchoolOSSize.touch + SchoolOSSpace.md, onHero = true)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(SchoolOSSpace.md))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                tags.forEach { tag ->
                    Text(tag, Modifier.clip(SchoolOSShape.pill).background(LocalContentColor.current.copy(alpha = 0.16f))
                        .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.xs), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (content != null) content()
    }
}

/** Titled card of label/value pairs; blank values render as an em dash. */
@Composable
fun SchoolOSInfoCard(title: String, rows: List<Pair<String, String?>>, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    SchoolOSCard(modifier) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
        Spacer(Modifier.height(SchoolOSSpace.sm))
        rows.forEachIndexed { index, (label, value) ->
            if (index > 0) HorizontalDivider(thickness = SchoolOSSize.hairline, color = c.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = SchoolOSSpace.sm), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                Text(label, Modifier.weight(0.42f), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                Text(value?.ifBlank { null } ?: "—", Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurface, textAlign = TextAlign.End)
            }
        }
    }
}

/** Full-width loading placeholder. */
@Composable
fun SchoolOSLoading(modifier: Modifier = Modifier, label: String? = null) {
    Column(modifier.fillMaxWidth().padding(SchoolOSSpace.xl), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        CircularProgressIndicator()
        if (label != null) Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Error / unavailable card with an optional retry. */
@Composable
fun SchoolOSStateCard(title: String, message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    SchoolOSCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (onRetry != null) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onRetry) { Text("Try again") } }
        }
    }
}

/** Pair of related actions on one row: secondary (left) + primary (right). */
@Composable
fun SchoolOSActionRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    CompositionLocalProvider(LocalSchoolOSStretch provides true) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md), content = content)
    }
}

/** Drop-in replacement for a raw Material Card: bordered, softly lifted, content supplies its own padding. */
@Composable
fun SchoolOSPlainCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant), shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}
