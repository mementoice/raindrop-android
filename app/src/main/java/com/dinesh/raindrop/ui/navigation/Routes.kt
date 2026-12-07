package com.dinesh.raindrop.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation Compose routes. */

@Serializable data object SignInRoute

/** The signed-in part of the app, so sign-out can drop all of it at once. */
@Serializable data object MainGraph

@Serializable data object CollectionsRoute
@Serializable data object SearchRoute
@Serializable data object TagsRoute
@Serializable data object SettingsRoute

@Serializable
data class BookmarksRoute(
    val collectionId: Long,
    val title: String,
    val tag: String? = null,
)

@Serializable data class BookmarkDetailRoute(val id: Long)
