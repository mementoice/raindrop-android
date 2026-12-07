package com.dinesh.raindrop.ui.navigation

import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

private data class Tab(val route: Any, val routeClass: KClass<*>, val item: NavBarItem)

private val tabs = listOf(
    Tab(CollectionsRoute, CollectionsRoute::class, NavBarItem("Collections", Ph.Folder, Ph.FolderFill)),
    Tab(SearchRoute, SearchRoute::class, NavBarItem("Search", Ph.MagnifyingGlass, Ph.MagnifyingGlassFill)),
    Tab(TagsRoute, TagsRoute::class, NavBarItem("Tags", Ph.Tag, Ph.TagFill)),
)

private val tabItems = tabs.map { it.item }

private fun NavBackStackEntry.isTab() = tabs.any { destination.hasRoute(it.routeClass) }

private val motion = ScreenMotion { it.isTab() }

/** A destination that hands its enter/exit scope down, so covers inside it can travel between screens. */
private inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
            // Every screen sits on the theme's own background, so one that draws none of its own
            // (Search) follows the app's light or dark choice rather than the window behind it.
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content(entry) }
        }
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

    val selectedTab = tabs.indexOfFirst { tab -> destination?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true }

    // No Scaffold here: each screen draws edge to edge with its own insets, and the floating bar
    // sits on top, so lists scroll behind it.
    Box(Modifier.fillMaxSize()) {
        SharedTransitionLayout {
            CompositionLocalProvider(
                LocalSharedTransitionScope provides this,
                LocalFloatingBarClearance provides FloatingBarClearance,
            ) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = motion.enter,
                    exitTransition = motion.exit,
                    popEnterTransition = motion.popEnter,
                    popExitTransition = motion.popExit,
                    // A back gesture scrubs the same slide as tapping back, rather than the
                    // library's default, which shrinks the screen toward the middle.
                    predictivePopEnterTransition = motion.predictivePopEnter,
                    predictivePopExitTransition = motion.predictivePopExit,
                    modifier = Modifier.fillMaxSize(),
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
                                onOpenBookmark = { navController.navigate(BookmarkDetailRoute(it)) },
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
                                onOpenCollection = { id, title -> navController.navigate(BookmarksRoute(id, title)) },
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

        // No bounce: the bar comes back in step with the screen sliding back underneath it.
        val spatial = spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = IntOffset.VisibilityThreshold)
        val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        AnimatedVisibility(
            visible = showBottomBar,
            enter = slideInVertically(spatial) { it } + fadeIn(effects),
            exit = slideOutVertically(spatial) { it } + fadeOut(effects),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(contentAlignment = Alignment.BottomCenter) {
                // A soft fade under the bar, so rows passing behind it don't fight with the icons.
                val surface = MaterialTheme.colorScheme.surface
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface.copy(alpha = 0.92f)))),
                )
                FloatingNavBar(
                    items = tabItems,
                    selectedIndex = selectedTab,
                    onSelect = { index ->
                        val tab = tabs[index]
                        if (index != selectedTab) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        navController.navigate(tab.route) {
                            // Collections is always the root of the signed-in graph.
                            popUpTo(CollectionsRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onAdd = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        addInto = SystemCollection.UNSORTED
                    },
                    modifier = Modifier.padding(top = 24.dp),
                )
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
