package com.dinesh.raindrop.ui.navigation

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.dinesh.raindrop.data.LocalAppDependencies
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.ui.add.AddBookmarkScreen
import com.dinesh.raindrop.ui.bookmarks.BookmarkListScreen
import com.dinesh.raindrop.ui.collections.CollectionsScreen
import com.dinesh.raindrop.ui.detail.BookmarkDetailScreen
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

/**
 * The whole app's navigation: sign-in, then the main graph with a bottom bar for Collections,
 * Search and Tags. Links shared from other apps arrive in ShareActivity instead.
 */
@Composable
fun RaindropNavHost(
    navController: NavHostController = rememberNavController(),
) {
    val deps = LocalAppDependencies.current
    val token by deps.tokenStore.token.collectAsStateWithLifecycle()
    // Decided once, when the host is first composed; later changes navigate instead.
    val startDestination: Any = remember { if (deps.tokenStore.token.value.isNullOrBlank()) SignInRoute else MainGraph }

    // Signing out anywhere (Settings, or the API rejecting the token later) returns to sign-in.
    LaunchedEffect(token) {
        if (token.isNullOrBlank() && navController.currentDestination?.hasRoute(SignInRoute::class) == false) {
            navController.navigate(SignInRoute) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = tabs.any { tab -> destination?.hasRoute(tab.routeClass) == true }

    Scaffold(
        // Screens handle their own insets; this Scaffold only reserves room for the bottom bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = destination?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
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
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable<SignInRoute> {
                SignInScreen(onSignedIn = {
                    navController.navigate(MainGraph) {
                        popUpTo(SignInRoute) { inclusive = true }
                    }
                })
            }

            navigation<MainGraph>(startDestination = CollectionsRoute) {
                composable<CollectionsRoute> {
                    CollectionsScreen(
                        onOpenCollection = { id, title -> navController.navigate(BookmarksRoute(id, title)) },
                        onAdd = { navController.navigate(AddBookmarkRoute()) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                    )
                }
                composable<SearchRoute> {
                    SearchScreen(onOpen = { navController.navigate(BookmarkDetailRoute(it)) })
                }
                composable<TagsRoute> {
                    TagsScreen(onOpenTag = { tag ->
                        navController.navigate(BookmarksRoute(SystemCollection.ALL, "#$tag", tag))
                    })
                }
                composable<BookmarksRoute> { entry ->
                    val route = entry.toRoute<BookmarksRoute>()
                    BookmarkListScreen(
                        collectionId = route.collectionId,
                        title = route.title,
                        tag = route.tag,
                        onBack = { navController.popBackStack() },
                        onOpen = { navController.navigate(BookmarkDetailRoute(it)) },
                        onAdd = { navController.navigate(AddBookmarkRoute(collectionId = it)) },
                    )
                }
                composable<BookmarkDetailRoute> { entry ->
                    BookmarkDetailScreen(
                        id = entry.toRoute<BookmarkDetailRoute>().id,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable<AddBookmarkRoute> { entry ->
                    val route = entry.toRoute<AddBookmarkRoute>()
                    AddBookmarkScreen(
                        initialLink = route.link,
                        collectionId = route.collectionId,
                        onClose = { navController.popBackStack() },
                        onSaved = { id ->
                            navController.navigate(BookmarkDetailRoute(id)) {
                                popUpTo<AddBookmarkRoute> { inclusive = true }
                            }
                        },
                    )
                }
                composable<SettingsRoute> {
                    SettingsScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
