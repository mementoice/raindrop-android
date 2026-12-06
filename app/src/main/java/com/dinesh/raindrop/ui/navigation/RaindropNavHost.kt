package com.dinesh.raindrop.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.add.AddBookmarkSheet
import com.dinesh.raindrop.ui.bookmarks.BookmarkListScreen
import com.dinesh.raindrop.ui.collections.CollectionsScreen
import com.dinesh.raindrop.ui.detail.BookmarkDetailScreen
import com.dinesh.raindrop.ui.motion.LocalNavAnimatedVisibilityScope
import com.dinesh.raindrop.ui.motion.LocalSharedTransitionScope
import com.dinesh.raindrop.ui.motion.ScreenMotion
import com.dinesh.raindrop.ui.search.SearchScreen
import com.dinesh.raindrop.ui.settings.SettingsScreen
import com.dinesh.raindrop.ui.signin.SignInScreen
import com.dinesh.raindrop.ui.tags.TagsScreen
import kotlin.reflect.KClass

private data class Tab(val route: Any, val routeClass: KClass<*>, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(CollectionsRoute, CollectionsRoute::class, "Collections", Icons.Outlined.Folder),
    Tab(SearchRoute, SearchRoute::class, "Search", Icons.Outlined.Search),
    Tab(TagsRoute, TagsRoute::class, "Tags", Icons.AutoMirrored.Outlined.Label),
)

private fun NavBackStackEntry.isTab() = tabs.any { destination.hasRoute(it.routeClass) }

private val motion = ScreenMotion { it.isTab() }

/** A destination that hands its enter/exit scope down, so covers inside it can travel between screens. */
private inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) { content(entry) }
    }
}

/**
 * The whole app's navigation: sign-in, then the main graph with a bottom bar for Collections,
 * Search and Tags. Adding a bookmark is a sheet over whatever is showing. Links shared from other
 * apps arrive in ShareActivity instead.
 */
@Composable
fun RaindropNavHost(
    navController: NavHostController = rememberNavController(),
) {
    val deps = LocalAppDependencies.current
    val haptics = LocalHapticFeedback.current
    val token by deps.tokenStore.token.collectAsStateWithLifecycle()
    // Decided once, when the host is first composed; later changes navigate instead.
    val startDestination: Any = remember { if (deps.tokenStore.token.value.isNullOrBlank()) SignInRoute else MainGraph }
    // The collection the add sheet saves into, or null while it is closed.
    var addInto by rememberSaveable { mutableStateOf<Long?>(null) }

    // Signing out anywhere (Settings, or the API rejecting the token later) returns to sign-in.
    LaunchedEffect(token) {
        if (token.isNullOrBlank() && navController.currentDestination?.hasRoute(SignInRoute::class) == false) {
            addInto = null
            navController.navigate(SignInRoute) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = backStackEntry?.isTab() == true

    Scaffold(
        // Screens handle their own insets; this Scaffold only reserves room for the bottom bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(tween(250)) { it },
                exit = slideOutVertically(tween(200)) { it },
            ) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = destination?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                navController.navigate(tab.route) {
                                    // Collections is always the root of the signed-in graph.
                                    popUpTo(CollectionsRoute) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = motion.enter,
                    exitTransition = motion.exit,
                    popEnterTransition = motion.popEnter,
                    popExitTransition = motion.popExit,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                ) {
                    screen<SignInRoute> {
                        SignInScreen(onSignedIn = {
                            navController.navigate(MainGraph) {
                                popUpTo(SignInRoute) { inclusive = true }
                            }
                        })
                    }

                    navigation<MainGraph>(startDestination = CollectionsRoute) {
                        screen<CollectionsRoute> {
                            CollectionsScreen(
                                onOpenCollection = { id, title -> navController.navigate(BookmarksRoute(id, title)) },
                                onAdd = { addInto = SystemCollection.UNSORTED },
                                onSearch = {
                                    navController.navigate(SearchRoute) {
                                        popUpTo(CollectionsRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                            )
                        }
                        screen<SearchRoute> {
                            SearchScreen(onOpen = { navController.navigate(BookmarkDetailRoute(it)) })
                        }
                        screen<TagsRoute> {
                            TagsScreen(onOpenTag = { tag ->
                                navController.navigate(BookmarksRoute(SystemCollection.ALL, "#$tag", tag))
                            })
                        }
                        screen<BookmarksRoute> { entry ->
                            val route = entry.toRoute<BookmarksRoute>()
                            BookmarkListScreen(
                                collectionId = route.collectionId,
                                title = route.title,
                                tag = route.tag,
                                onBack = { navController.popBackStack() },
                                onOpen = { navController.navigate(BookmarkDetailRoute(it)) },
                                onAdd = { addInto = it },
                            )
                        }
                        screen<BookmarkDetailRoute> { entry ->
                            BookmarkDetailScreen(
                                id = entry.toRoute<BookmarkDetailRoute>().id,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        screen<SettingsRoute> {
                            SettingsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    addInto?.let { collectionId ->
        AddBookmarkSheet(
            link = "",
            collectionId = collectionId,
            onDismiss = { addInto = null },
            // The open list picks the new bookmark up on its own when the repository changes.
            onSaved = { addInto = null },
        )
    }
}
