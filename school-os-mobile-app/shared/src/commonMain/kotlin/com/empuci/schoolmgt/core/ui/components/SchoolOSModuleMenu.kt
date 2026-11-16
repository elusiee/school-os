@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.empuci.schoolmgt.core.ui.theme.*
import kotlinx.coroutines.launch
import com.empuci.schoolmgt.feature.settings.setting
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

internal class SchoolOSMenuController {
    val drafts = mutableStateMapOf<Any, Boolean>()
    val blocked = mutableStateMapOf<Any, Boolean>()
    var open: (() -> Unit)? = null
    var navigate: ((String)->Unit)? = null
}
internal val LocalSchoolOSMenuController = staticCompositionLocalOf<SchoolOSMenuController?> { null }

/** Registers only presentation draft state; never changes a repository or ViewModel. */
@Composable
internal fun SchoolOSNavigationDraftGuard(changed: Boolean, busy: Boolean = false) {
    val controller = LocalSchoolOSMenuController.current
    val token = remember { Any() }
    SideEffect { controller?.drafts?.set(token, changed); controller?.blocked?.set(token, busy) }
    DisposableEffect(controller, token) { onDispose { controller?.drafts?.remove(token); controller?.blocked?.remove(token) } }
}

@Composable
fun SchoolOSMenuButton() {
    val controller = LocalSchoolOSMenuController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val collapsible=LocalSchoolProfile.current?.branding?.setting("layout.sidebar.collapsible","true")!="false"
    if (controller != null && (collapsible||schoolOSCompact())) SchoolOSIconAction(onClick = {
        if (controller.blocked.values.none { it }) {
            focus.clearFocus(); keyboard?.hide(); controller.open?.invoke()
        }
    },
        enabled = !controller.blocked.values.any { it }, description = "Open module menu", icon = Icons.Default.Menu)
}

data class SchoolOSModuleDestination(val id: String, val title: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSModuleDrawer(destinations: List<SchoolOSModuleDestination>, selectedId: String,
    onSelect: (String) -> Unit, title: String = "SchoolOS", content: @Composable () -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val controller = remember { SchoolOSMenuController() }
    var pending by remember { mutableStateOf<String?>(null) }
    var waitForOperation by remember { mutableStateOf(false) }
    fun requestSelection(id:String) {
        scope.launch { drawer.close() }
        if(controller.blocked.values.any{it}) waitForOperation=true
        else if(selectedId!=id) {
            if(controller.drafts.values.any{it})pending=id else onSelect(id)
        }
    }
    SideEffect { controller.open = { scope.launch { drawer.open() } }; controller.navigate=::requestSelection }
    CompositionLocalProvider(LocalSchoolOSMenuController provides controller) {
        val config=LocalSchoolProfile.current?.branding
        val originalDirection=LocalLayoutDirection.current
        val right=config?.setting("layout.sidebar.position")=="right"
        val permanent=config?.setting("layout.sidebar.collapsible","true")=="false"&&!schoolOSCompact()
        CompositionLocalProvider(LocalLayoutDirection provides if(right)LayoutDirection.Rtl else originalDirection) {
        if(permanent) PermanentNavigationDrawer(drawerContent={
            PermanentDrawerSheet(modifier=Modifier.widthIn(max=SchoolOSSize.drawerMax)){
                CompositionLocalProvider(LocalLayoutDirection provides originalDirection){SchoolOSModuleMenuContent(destinations,selectedId,title,::requestSelection)}
            }
        }){CompositionLocalProvider(LocalLayoutDirection provides originalDirection,content=content)}
        else ModalNavigationDrawer(drawerState = drawer, drawerContent = {
            ModalDrawerSheet(drawerShape = SchoolOSShape.drawer, drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerTonalElevation = SchoolOSSpace.none, modifier = Modifier.widthIn(max = SchoolOSSize.drawerMax)) {
                CompositionLocalProvider(LocalLayoutDirection provides originalDirection){SchoolOSModuleMenuContent(destinations, selectedId, title,::requestSelection)}
            }
        }, content = {CompositionLocalProvider(LocalLayoutDirection provides originalDirection,content=content)})
        }
        androidx.compose.ui.backhandler.BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    }
    if (waitForOperation) AlertDialog(onDismissRequest = { waitForOperation = false },
        title = { Text("Operation in progress") }, text = { Text("Wait for the current operation to finish before switching modules.") },
        confirmButton = { SchoolOSTextButton(onClick = { waitForOperation = false }) { Text("OK") } })
    pending?.let { id -> AlertDialog(onDismissRequest = { pending = null },
        title = { Text("Switch modules?") }, text = { Text("Switching modules will not save your current edits.") },
        confirmButton = { SchoolOSTextButton(onClick = { pending = null; if (controller.blocked.values.any { it }) waitForOperation = true else onSelect(id) }) { Text("Leave") } },
        dismissButton = { SchoolOSTextButton(onClick = { pending = null }) { Text("Keep editing") } }) }
}

@Composable
internal fun SchoolOSModuleMenuContent(destinations: List<SchoolOSModuleDestination>, selectedId: String,
    title: String, onSelect: (String) -> Unit) {
    val profile=LocalSchoolProfile.current
    val config=profile?.branding
    val show=config?.setting("portal.showSchoolBranding","true")!="false"
    val sidebar=if(config==null)MaterialTheme.colorScheme.surface else schoolBrandInputs(config).sidebar
    val schoolLabel=if(show)listOfNotNull(config?.setting("school.shortName")?.takeIf{it.isNotBlank()},profile?.name?:title).joinToString(" · ") else "SchoolOS"
    val monogram=(if(show)config?.setting("school.shortName")?.takeIf{it.isNotBlank()}?:profile?.name else null)?:title
    val (heroBrush,heroInk)=schoolOSHeroPalette()
    CompositionLocalProvider(LocalContentColor provides schoolBrandInk(sidebar)) {
    Column(Modifier.fillMaxSize().background(sidebar)) {
                Box(Modifier.fillMaxWidth().background(heroBrush).schoolOSGlow(heroInk)) {
                    CompositionLocalProvider(LocalContentColor provides heroInk) {
                        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(SchoolOSSpace.screen),
                            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            SchoolOSAvatar(monogram, onHero = true)
                            Text(schoolLabel, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                            if(show)config?.setting("school.motto")?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall,maxLines=2)}
                        }
                    }
                }
                LazyColumn(contentPadding = PaddingValues(SchoolOSSpace.md), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    items(destinations, key = { it.id }) { destination ->
                        NavigationDrawerItem(label = { Text(destination.title, style = MaterialTheme.typography.titleSmall) },
                            selected = selectedId == destination.id, icon = {
                                Icon(destination.icon, null, Modifier.size(SchoolOSSize.icon))
                            }, shape = SchoolOSShape.control,
                            colors=NavigationDrawerItemDefaults.colors(unselectedContainerColor=sidebar,unselectedTextColor=schoolBrandInk(sidebar),unselectedIconColor=schoolBrandInk(sidebar),
                                selectedContainerColor=MaterialTheme.colorScheme.primaryContainer,selectedTextColor=MaterialTheme.colorScheme.onPrimaryContainer,selectedIconColor=MaterialTheme.colorScheme.onPrimaryContainer),
                            onClick = { onSelect(destination.id) })
                    }
                }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSModuleTopBar(title: @Composable () -> Unit, modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background,
        scrolledContainerColor = MaterialTheme.colorScheme.surface), scrollBehavior: TopAppBarScrollBehavior? = null) {
    TopAppBar(title = title, modifier = modifier, navigationIcon = {
        Row { SchoolOSMenuButton(); navigationIcon() }
    }, actions = { SchoolOSNotificationBell(); actions() }, colors = colors, scrollBehavior = scrollBehavior)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolOSModuleCenteredTopBar(title: @Composable () -> Unit, modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background,
        scrolledContainerColor = MaterialTheme.colorScheme.surface)) {
    CenterAlignedTopAppBar(title = title, modifier = modifier, navigationIcon = {
        Row { SchoolOSMenuButton(); navigationIcon() }
    }, actions = { SchoolOSNotificationBell(); actions() }, colors = colors)
}

/** Layout container only: the button inside remains compact and wraps its label. */
@Composable
fun SchoolOSCenteredAction(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        CompositionLocalProvider(LocalSchoolOSStretch provides true) { content() }
    }
}
