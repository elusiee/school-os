package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import com.empuci.schoolmgt.core.ui.theme.*

enum class SchoolOSButtonStyle { Primary, Secondary, Tertiary }
enum class SchoolOSStatus { Neutral, Success, Warning, Error }

/** Compact text action: 36dp visual minimum; Material keeps the 48dp interaction allocation. */
@Composable
fun SchoolOSButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    style: SchoolOSButtonStyle = SchoolOSButtonStyle.Primary, enabled: Boolean = true,
    fullWidth: Boolean = false, icon: ImageVector? = null) {
    SchoolOSAction(onClick, modifier, enabled, style, fullWidth) {
        if (icon != null) {
            SchoolOSButtonIcon(icon, null)
            Spacer(Modifier.width(SchoolOSSpace.sm))
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/** Content-slot overload preserves existing spinners, conditional captions and callbacks. */
@Composable
fun SchoolOSButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    fullWidth: Boolean = false, content: @Composable RowScope.() -> Unit) =
    SchoolOSAction(onClick, modifier, enabled, SchoolOSButtonStyle.Primary, fullWidth, content = content)

@Composable
fun SchoolOSOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    fullWidth: Boolean = false, content: @Composable RowScope.() -> Unit) =
    SchoolOSAction(onClick, modifier, enabled, SchoolOSButtonStyle.Secondary, fullWidth, content = content)

@Composable
fun SchoolOSTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    fullWidth: Boolean = false, content: @Composable RowScope.() -> Unit) =
    SchoolOSAction(onClick, modifier, enabled, SchoolOSButtonStyle.Tertiary, fullWidth, content = content)

/** Dialog/sheet actions only. List rows use SchoolOSIconAction instead. */
@Composable
fun SchoolOSTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) =
    SchoolOSAction(onClick, modifier, enabled, SchoolOSButtonStyle.Secondary, false, dialog = true, content = content)

// Full-width permission is provided only by an approved footer.
internal val LocalSchoolOSFooterPrimary = staticCompositionLocalOf { false }
internal val LocalSchoolOSFormBusy = staticCompositionLocalOf { false }
internal val LocalSchoolOSFullWidthAction = staticCompositionLocalOf { false }
// Buttons placed inside SchoolOSCenteredAction stretch to a comfortable thumb-sized width.
internal val LocalSchoolOSStretch = staticCompositionLocalOf { false }

@Composable
private fun SchoolOSAction(onClick: () -> Unit, modifier: Modifier, enabled: Boolean,
    style: SchoolOSButtonStyle, fullWidth: Boolean, dialog: Boolean = false,
    content: @Composable RowScope.() -> Unit) {
    check(!fullWidth || LocalSchoolOSFullWidthAction.current) {
        "fullWidth is reserved for a single primary action in an approved compact container footer."
    }
    val stretch = (fullWidth || LocalSchoolOSStretch.current) && !dialog
    Box(modifier.then(if (stretch) Modifier.fillMaxWidth() else Modifier.wrapContentWidth()).heightIn(min = SchoolOSSize.touch), contentAlignment = Alignment.Center) {
        val inner = Modifier.defaultMinSize(minWidth = SchoolOSSize.buttonMinWidth, minHeight = if (!dialog && (stretch || (style == SchoolOSButtonStyle.Primary && LocalSchoolOSFooterPrimary.current))) SchoolOSSize.stickyAction else SchoolOSSize.button)
            .then(if (stretch) Modifier.widthIn(max = SchoolOSSize.formMax).fillMaxWidth() else Modifier)
        val padding = PaddingValues(horizontal = SchoolOSSpace.lg + SchoolOSSpace.xs, vertical = SchoolOSSpace.sm)
        if (dialog) TextButton(onClick, inner, enabled = enabled, shape = SchoolOSShape.control,
            contentPadding = padding, content = content)
        else when (style) {
            SchoolOSButtonStyle.Primary -> Button(onClick, inner, enabled = enabled, shape = SchoolOSShape.control,
                elevation = null, contentPadding = padding, content = content)
            SchoolOSButtonStyle.Secondary -> OutlinedButton(onClick, inner, enabled = enabled, shape = SchoolOSShape.control,
                border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline),
                contentPadding = padding, content = content)
            SchoolOSButtonStyle.Tertiary -> FilledTonalButton(onClick, inner, enabled = enabled,
                shape = SchoolOSShape.control, elevation = null, contentPadding = padding,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer), content = content)
        }
    }
}

@Composable
fun SchoolOSButtonIcon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = LocalContentColor.current) {
    Icon(imageVector, contentDescription, Modifier.size(SchoolOSSize.buttonIcon).then(modifier), tint)
}

@Composable
fun SchoolOSActionIcon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = LocalContentColor.current) {
    Icon(imageVector, contentDescription, Modifier.size(SchoolOSSize.icon).then(modifier), tint)
}

@Composable
fun SchoolOSIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable () -> Unit) {
    Box(modifier.sizeIn(minWidth = SchoolOSSize.touch, minHeight = SchoolOSSize.touch), contentAlignment = Alignment.Center) {
        IconButton(onClick, Modifier.size(SchoolOSSize.iconAction), enabled = enabled, content = content)
    }
}

/** 40dp visual icon control, with a 48dp minimum interactive allocation and an accessible label. */
@Composable
fun SchoolOSIconAction(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    description: String, icon: ImageVector) {
    Box(modifier.sizeIn(minWidth = SchoolOSSize.touch, minHeight = SchoolOSSize.touch), contentAlignment = Alignment.Center) {
        IconButton(onClick, Modifier.size(SchoolOSSize.iconAction), enabled = enabled) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(SchoolOSSize.icon))
        }
    }
}

/** At most two visible text actions per line, secondary/cancel before primary in the content slots. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolOSActionGroup(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    FlowRow(modifier.fillMaxWidth(), maxItemsInEachRow = 2,
        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        CompositionLocalProvider(LocalSchoolOSStretch provides true) { content() }
    }
}

@Composable
fun SchoolOSTextField(value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier, placeholder: String = "", enabled: Boolean = true, readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardActions: KeyboardActions = KeyboardActions.Default, singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    supportingText: String? = null) {
    val fieldEnabled = enabled && !LocalSchoolOSFormBusy.current
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val interactions = remember { MutableInteractionSource() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface)
        Box(Modifier.heightIn(min = SchoolOSSize.touch).then(
            if (fieldEnabled && !readOnly) Modifier.clickable(interactionSource = interactions, indication = null) {
                focus.requestFocus(); keyboard?.show()
            } else Modifier), contentAlignment = Alignment.Center) {
            BasicTextField(value, onValueChange, enabled = fieldEnabled, readOnly = readOnly,
                singleLine = singleLine, maxLines = maxLines, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, visualTransformation = visualTransformation,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().heightIn(min = SchoolOSSize.field)
                    .focusRequester(focus).onFocusChanged { focused = it.isFocused }
                    .border(if (focused) SchoolOSSize.progressStroke else SchoolOSSize.hairline, if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, SchoolOSShape.control)
                    .background(if (focused) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer, SchoolOSShape.control)
                    .padding(horizontal = SchoolOSSpace.md),
                decorationBox = { field -> Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    leading?.invoke()
                    Box(Modifier.weight(1f).padding(vertical = SchoolOSSpace.sm)) {
                        if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        field()
                    }
                    trailing?.invoke()
                } })
        }
        if (!supportingText.isNullOrBlank()) Text(supportingText, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSDropdownField(label: String, value: String, options: List<Pair<String, String>>,
    onSelect: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val fieldEnabled = enabled && !LocalSchoolOSFormBusy.current
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    if (options.size > 7) {
        Column(modifier) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(SchoolOSSpace.xs))
            Row(Modifier.fillMaxWidth().heightIn(min = SchoolOSSize.touch)
                .clip(SchoolOSShape.control).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(enabled = fieldEnabled, role = Role.Button) { query = ""; expanded = true }
                .border(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline, SchoolOSShape.control)
                .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(value.ifBlank { "Select" }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(SchoolOSSize.icon), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (expanded) SchoolOSSheet(label, { expanded = false }) {
            SchoolOSTextField(query, { query = it }, "Search", placeholder = "Find an option")
            options.filter { it.second.contains(query, ignoreCase = true) }.forEach { (id, title) ->
                SchoolOSListRow(title, onClick = { expanded = false; onSelect(id) })
            }
            if (options.none { it.second.contains(query, true) }) Text("No matching options", style = MaterialTheme.typography.bodyMedium)
        }
    } else ExposedDropdownMenuBox(expanded, onExpandedChange = { if (fieldEnabled) expanded = !expanded }, modifier = modifier) {
        SchoolOSTextField(value, {}, label, enabled = fieldEnabled, readOnly = true, placeholder = "Select",
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, fieldEnabled), trailing = {
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(SchoolOSSize.icon), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            })
        ExposedDropdownMenu(expanded, { expanded = false }, tonalElevation = SchoolOSSpace.none,
            shadowElevation = SchoolOSSpace.none,
            border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline)) { options.forEach { (id, title) ->
            DropdownMenuItem(text = { Text(title, style = MaterialTheme.typography.bodyMedium) },
                onClick = { expanded = false; onSelect(id) })
        } }
    }
}

@Composable
fun SchoolOSListRow(title: String, subtitle: String? = null, modifier: Modifier = Modifier,
    icon: ImageVector? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = if (subtitle == null) SchoolOSSize.row else SchoolOSSize.twoLineRow)
            .padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.md), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (icon != null) SchoolOSIconTile(icon, size = SchoolOSSize.iconAction)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            if (trailing != null) trailing() else if (onClick != null)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(SchoolOSSize.icon), tint = c.onSurfaceVariant)
        }
    }
    val border = BorderStroke(SchoolOSSize.hairline, c.outlineVariant)
    Box(modifier.fillMaxWidth().padding(vertical = SchoolOSSpace.xs)) {
        if (onClick == null) Surface(Modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface, border = border) { body() }
        else Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = SchoolOSShape.card, color = c.surface, border = border) { body() }
    }
}

@Composable
fun SchoolOSStatusPill(label: String, status: SchoolOSStatus = SchoolOSStatus.Neutral, modifier: Modifier = Modifier) {
    val c = LocalSchoolOSStatus.current
    val pair = when (status) {
        SchoolOSStatus.Success -> c.success to c.onSuccess
        SchoolOSStatus.Warning -> c.warning to c.onWarning
        SchoolOSStatus.Error -> c.error to c.onError
        SchoolOSStatus.Neutral -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(modifier.heightIn(min = SchoolOSSize.pill).background(pair.first, SchoolOSShape.pill)
        .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.xs), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = pair.second)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SchoolOSSegmented(value: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().heightIn(min = SchoolOSSize.touch)) {
        options.forEachIndexed { index, (id, title) -> SegmentedButton(value == id, { onSelect(id) },
            shape = SegmentedButtonDefaults.itemShape(index, options.size, SchoolOSShape.control), enabled = enabled) {
            Text(title, style = MaterialTheme.typography.labelLarge)
        } }
    }
}

@Composable
fun SchoolOSSection(title: String, modifier: Modifier = Modifier, subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
fun SchoolOSTopBar(title: String, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = SchoolOSSize.topBar).padding(horizontal = SchoolOSSpace.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
            leading?.invoke()
            Text(title, Modifier.weight(1f).padding(horizontal = SchoolOSSpace.xs), style = MaterialTheme.typography.titleLarge, maxLines=2, overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            actions()
            SchoolOSNotificationBell()
            SchoolOSMenuButton()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SchoolOSShape.sheet,
        containerColor = MaterialTheme.colorScheme.surface, tonalElevation = SchoolOSSpace.none) {
        Column(Modifier.fillMaxWidth().heightIn(max = SchoolOSSize.sheetMax).verticalScroll(rememberScrollState())
            .imePadding().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.md),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        }
    }
}
