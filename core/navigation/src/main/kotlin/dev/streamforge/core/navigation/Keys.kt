package dev.streamforge.core.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Every destination key lives here so features can navigate to each other without depending on
 * each other (module rule 1). Keys are @Serializable: Navigation 3 saves the back stack across
 * process death, which is how the player restores after `am kill`.
 */
@Serializable data object LoginKey : NavKey

@Serializable data object ProfilePickerKey : NavKey

@Serializable data class EditProfileKey(val profileId: String?) : NavKey

@Serializable data object HomeKey : NavKey

@Serializable data object SearchKey : NavKey

@Serializable data object DownloadsKey : NavKey

@Serializable data object MySpaceKey : NavKey

@Serializable data class DetailsKey(val titleId: String) : NavKey

@Serializable data class PlayerKey(val contentId: String, val startPositionMs: Long? = null) : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable data object CreditsKey : NavKey

@Serializable data object DevToolsKey : NavKey

val TopLevelKeys: List<NavKey> = listOf(HomeKey, SearchKey, DownloadsKey, MySpaceKey)

interface Navigator {
    fun navigate(key: NavKey)
    fun back()

    /** Switches bottom-nav tab, keeping one instance of each tab on the stack. */
    fun switchTopLevel(key: NavKey)

    /** Clears the stack (e.g. after login or logout). */
    fun replaceAll(key: NavKey)
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator provided") }
