package com.dinesh.raindrop.ui.navigation

import com.dinesh.raindrop.data.model.SystemCollection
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

@Serializable
data class AddBookmarkRoute(
    val link: String = "",
    val collectionId: Long = SystemCollection.UNSORTED,
)
