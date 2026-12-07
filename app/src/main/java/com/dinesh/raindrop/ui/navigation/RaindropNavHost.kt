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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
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
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch

private val tabItems = listOf(
    NavBarItem("Collections", Ph.Folder, Ph.FolderFill),
    NavBarItem("Search", Ph.MagnifyingGlass, Ph.MagnifyingGlassFill),
    NavBarItem("Tags", Ph.Tag, Ph.TagFill),
)

private const val COLLECTIONS_PAGE = 0
private const val SEARCH_PAGE = 1

private fun NavBackStackEntry.isTab() = destination.hasRoute(HomeTabsRoute::class)

/** A tap on the bar glides to the page on a spring that settles without overshooting. */
private val PageGlide = spring<Float>(dampingRatio = 1f, stiffness = 420f)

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
    val token by deps.tokenStore.token.collectAsStateWithLifecycle()
    // Decided once, when the host is first composed; later changes navigate instead.
    val startDestination: Any = remember { if (deps.tokenStore.token.value.isNullOrBlank()) SignInRoute else MainGraph }
    // The collection the add sheet saves into, or null while it is closed.
    var addInto by rememberSaveable { mutableStateOf<Long?>(null) }

    // The three tab screens are pages side by side; the bar and a sideways swipe both move them.
    val pager = rememberPagerState { tabItems.size }
    val scope = rememberCoroutineScope()

    // Signing out anywhere (Settings, or the API rejecting the token later) returns to sign-in.
    LaunchedEffect(token) {
        if (token.isNullOrBlank() && navController.currentDestination?.hasRoute(SignInRoute::class) == false) {
            addInto = null
            pager.requestScrollToPage(COLLECTIONS_PAGE)
            navController.navigate(SignInRoute) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val showBottomBar = backStackEntry?.isTab() == true


    // What the floating bar frosts: everything the screens draw.
    val hazeState = rememberHazeState()

    // No Scaffold here: each screen draws edge to edge with its own insets, and the floating bar
    // sits on top, so lists scroll behind it, blurred.
    Box(Modifier.fillMaxSize()) {
        SharedTransitionLayout(Modifier.fillMaxSize().hazeSource(hazeState)) {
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

                    navigation<MainGraph>(startDestination = HomeTabsRoute) {
                        screen<HomeTabsRoute> {
                            HomeTabs(
                                pager = pager,
                                onOpenCollection = { id, title -> navController.navigate(BookmarksRoute(id, title)) },
                                onOpenBookmark = { navController.navigate(BookmarkDetailRoute(it)) },
                                onOpenTag = { tag ->
                                    navController.navigate(BookmarksRoute(SystemCollection.ALL, "#$tag", tag))
                                },
                                onSearch = { scope.launch { pager.animateScrollToPage(SEARCH_PAGE, animationSpec = PageGlide) } },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                            )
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
                // A light fade under the frosted bar, so its edge doesn't cut rows off sharply.
                val surface = MaterialTheme.colorScheme.surface
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface.copy(alpha = 0.35f)))),
                )
                FloatingNavBar(
                    items = tabItems,
                    selectedIndex = pager.targetPage,
                    // The pill rides the pages as they move, under a finger or after a tap.
                    position = { pager.currentPage + pager.currentPageOffsetFraction },
                    onSelect = { index ->
                        scope.launch { pager.animateScrollToPage(index, animationSpec = PageGlide) }
                    },
                    onAdd = {
                        addInto = SystemCollection.UNSORTED
                    },
                    hazeState = hazeState,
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

/**
 * Collections, Search and Tags side by side: swipe sideways to move between them, or tap the bar.
 * Back from Search or Tags returns to Collections before it leaves the app.
 */
@Composable
private fun HomeTabs(
    pager: PagerState,
    onOpenCollection: (id: Long, title: String) -> Unit,
    onOpenBookmark: (id: Long) -> Unit,
    onOpenTag: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    BackHandler(enabled = pager.currentPage != COLLECTIONS_PAGE) {
        scope.launch { pager.animateScrollToPage(COLLECTIONS_PAGE, animationSpec = PageGlide) }
    }
    // Leaving Search by a swipe puts its keyboard away.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { focus.clearFocus() }
    }
    HorizontalPager(
        state = pager,
        // The neighbouring page is already built, so a swipe never waits on it.
        beyondViewportPageCount = 1,
        key = { it },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when (page) {
                COLLECTIONS_PAGE -> CollectionsScreen(
                    onOpenCollection = onOpenCollection,
                    onOpenBookmark = onOpenBookmark,
                    onSearch = onSearch,
                    onOpenSettings = onOpenSettings,
                )
                SEARCH_PAGE -> SearchScreen(onOpen = onOpenBookmark)
                else -> TagsScreen(onOpenTag = onOpenTag)
            }
        }
    }
}
