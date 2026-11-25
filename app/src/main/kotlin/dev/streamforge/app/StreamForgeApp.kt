package dev.streamforge.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.navigation.CreditsKey
import dev.streamforge.core.navigation.DetailsKey
import dev.streamforge.core.navigation.DevToolsKey
import dev.streamforge.core.navigation.DownloadsKey
import dev.streamforge.core.navigation.EditProfileKey
import dev.streamforge.core.navigation.HomeKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.LoginKey
import dev.streamforge.core.navigation.MySpaceKey
import dev.streamforge.core.navigation.Navigator
import dev.streamforge.core.navigation.PlayerKey
import dev.streamforge.core.navigation.ProfilePickerKey
import dev.streamforge.core.navigation.SearchKey
import dev.streamforge.core.navigation.SettingsKey
import dev.streamforge.core.navigation.TopLevelKeys
import dev.streamforge.feature.auth.LoginRoute
import dev.streamforge.feature.details.DetailsRoute
import dev.streamforge.feature.devtools.DevToolsRoute
import dev.streamforge.feature.downloads.DownloadsRoute
import dev.streamforge.feature.home.HomeRoute
import dev.streamforge.feature.mylist.MySpaceRoute
import dev.streamforge.feature.player.PlayerRoute
import dev.streamforge.feature.profiles.EditProfileRoute
import dev.streamforge.feature.profiles.ProfilePickerRoute
import dev.streamforge.feature.search.SearchRoute
import dev.streamforge.feature.settings.CreditsRoute
import dev.streamforge.feature.settings.SettingsRoute

/** Back-stack owner. Features only see the [Navigator] interface and NavKeys from core:navigation. */
class BackStackNavigator(private val stack: NavBackStack<NavKey>) : Navigator {
    override fun navigate(key: NavKey) {
        if (stack.lastOrNull() != key) stack.add(key)
    }

    override fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    override fun switchTopLevel(key: NavKey) {
        // Home is always the root; other tabs sit one level above it, so Back from a tab returns Home.
        stack.clear()
        stack.add(HomeKey)
        if (key != HomeKey) stack.add(key)
    }

    override fun replaceAll(key: NavKey) {
        stack.clear()
        stack.add(key)
    }
}

private data class Tab(val key: NavKey, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(HomeKey, "Home", SfIcons.Home),
    Tab(SearchKey, "Search", SfIcons.Search),
    Tab(DownloadsKey, "Downloads", SfIcons.Download),
    Tab(MySpaceKey, "My Space", SfIcons.Person),
)

@Composable
fun StreamForgeApp(gate: AppGate) {
    val backStack = rememberNavBackStack(LoginKey)
    val navigator = remember(backStack) { BackStackNavigator(backStack) }

    // Auth/profile gate drives the root of the stack. A restored stack (process death) is kept if valid.
    LaunchedEffect(gate) {
        when (gate) {
            AppGate.Loading -> Unit
            AppGate.SignedOut -> if (backStack.toList() != listOf(LoginKey)) navigator.replaceAll(LoginKey)
            AppGate.NeedsProfile -> if (backStack.lastOrNull() !is EditProfileKey && backStack.lastOrNull() != ProfilePickerKey) navigator.replaceAll(ProfilePickerKey)
            is AppGate.Ready -> if (backStack.isEmpty() || backStack.first() == LoginKey || (backStack.first() == ProfilePickerKey && backStack.size == 1)) navigator.replaceAll(HomeKey)
        }
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        val current = backStack.lastOrNull()
        val showChrome = current in TopLevelKeys
        // NavDisplay must keep ONE stable position in the composition: if a width change (e.g. the
        // player forcing landscape) moved it between layouts, every entry's ViewModelStore would be
        // disposed and the player would restart in a loop (found on-device, ENGINEERING_DECISIONS D15).
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val wide = maxWidth >= 600.dp
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (wide && showChrome) {
                        NavigationRail(containerColor = ForgeColors.Coal) {
                            tabs.forEach { t ->
                                NavigationRailItem(
                                    selected = current == t.key,
                                    onClick = { navigator.switchTopLevel(t.key) },
                                    icon = { Icon(t.icon, null) },
                                    label = { Text(t.label) },
                                    colors = NavigationRailItemDefaults.colors(selectedIconColor = ForgeColors.Ash, indicatorColor = ForgeColors.Ember),
                                    modifier = Modifier.testTag("tab_${t.label}"),
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxSize()) { AppNavDisplay(backStack, navigator) }
                }
                if (!wide && showChrome) {
                    NavigationBar(containerColor = ForgeColors.Coal) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = current == t.key,
                                onClick = { navigator.switchTopLevel(t.key) },
                                icon = { Icon(t.icon, null) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = ForgeColors.Ash, indicatorColor = ForgeColors.Ember),
                                modifier = Modifier.testTag("tab_${t.label}"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavDisplay(backStack: NavBackStack<NavKey>, navigator: Navigator) {
    NavDisplay(
        backStack = backStack,
        onBack = { navigator.back() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(), // ViewModels scoped to each back-stack entry
        ),
        entryProvider = entryProvider {
            entry<LoginKey> { LoginRoute() }
            entry<ProfilePickerKey> { ProfilePickerRoute() }
            entry<EditProfileKey> { EditProfileRoute(it) }
            entry<HomeKey> { HomeRoute() }
            entry<SearchKey> { SearchRoute() }
            entry<DownloadsKey> { DownloadsRoute() }
            entry<MySpaceKey> { MySpaceRoute() }
            entry<DetailsKey> { DetailsRoute(it) }
            entry<PlayerKey> { PlayerRoute(it) }
            entry<SettingsKey> { SettingsRoute() }
            entry<CreditsKey> { CreditsRoute() }
            entry<DevToolsKey> { DevToolsRoute() }
        },
    )
}
