package com.dinesh.raindrop.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * These classes follow the JSON that Raindrop's REST API (api.raindrop.io/rest/v1) returns,
 * field names included, so the network layer can decode straight into them later.
 * Dates stay as the ISO-8601 strings the API sends. Fields the API sometimes leaves out or
 * sends as null have defaults, which the API's Json (coerceInputValues) falls back to.
 */

/** A `{"$id": 123}` reference, which the API uses for a parent collection or a bookmark's collection. */
@Serializable
data class Ref(@SerialName("\$id") val id: Long)

@Serializable
data class Collection(
    @SerialName("_id") val id: Long,
    val title: String,
    val count: Int = 0,
    val parent: Ref? = null,
    val color: String? = null,
    val cover: List<String> = emptyList(),
    val expanded: Boolean = false,
    val sort: Int = 0,
    val public: Boolean = false,
    val view: String = "list",
    val lastUpdate: String? = null,
)

@Serializable
enum class BookmarkType(val label: String) {
    @SerialName("link") Link("Link"),
    @SerialName("article") Article("Article"),
    @SerialName("image") Image("Image"),
    @SerialName("video") Video("Video"),
    @SerialName("document") Document("Document"),
    @SerialName("audio") Audio("Audio"),
}

@Serializable
data class Highlight(
    @SerialName("_id") val id: String,
    val text: String,
    val color: String = "yellow",
    val note: String = "",
    val created: String = "",
)

/** A bookmark. Raindrop's API calls these "raindrops". */
@Serializable
data class Raindrop(
    @SerialName("_id") val id: Long,
    val link: String,
    val title: String = "",
    val excerpt: String = "",
    val note: String = "",
    val type: BookmarkType = BookmarkType.Link,
    val tags: List<String> = emptyList(),
    val cover: String? = null,
    val domain: String = "",
    val created: String,
    val lastUpdate: String,
    val collection: Ref,
    val highlights: List<Highlight> = emptyList(),
    val important: Boolean = false,
    /** True while the bookmark sits in Trash. It keeps its collection, so moving it elsewhere restores it. */
    val removed: Boolean = false,
)

/** The API's tag object: `_id` is the tag's name. */
@Serializable
data class Tag(
    @SerialName("_id") val name: String,
    val count: Int,
)

@Serializable
data class User(
    @SerialName("_id") val id: Long,
    val fullName: String = "",
    val email: String,
    val pro: Boolean = false,
    /** How the web app's sidebar groups the top-level collections, in order. */
    val groups: List<CollectionGroup> = emptyList(),
)

/** A titled group of top-level collections, as in the Raindrop web app's sidebar. */
@Serializable
data class CollectionGroup(
    val title: String = "",
    /** Collapsed in the sidebar. */
    val hidden: Boolean = false,
    val sort: Int = 0,
    /** Top-level collection ids, in the order the web app shows them. */
    val collections: List<Long> = emptyList(),
)

/** Collection ids the API reserves for built-in views. */
object SystemCollection {
    const val ALL = 0L
    const val UNSORTED = -1L
    const val TRASH = -99L

    fun titleOf(id: Long): String? = when (id) {
        ALL -> "All bookmarks"
        UNSORTED -> "Unsorted"
        TRASH -> "Trash"
        else -> null
    }
}

/** Counts for All, Unsorted and Trash (the API serves these from /user/stats). */
data class SystemCounts(val all: Int, val unsorted: Int, val trash: Int)

enum class SortOrder(val apiValue: String) {
    Newest("-created"),
    Oldest("created"),
    Title("title"),
}

/** What to list: a collection, narrowed by text, tags and type. Maps onto the API's `search` and `sort` params. */
data class RaindropQuery(
    val collectionId: Long = SystemCollection.ALL,
    val text: String = "",
    val tags: List<String> = emptyList(),
    val type: BookmarkType? = null,
    val sort: SortOrder = SortOrder.Newest,
)

data class RaindropPage(
    val items: List<Raindrop>,
    val page: Int,
    val total: Int,
) {
    val hasMore: Boolean get() = items.isNotEmpty() && (page + 1) * PAGE_SIZE < total

    companion object {
        /** Raindrop's API allows up to 50 per page. */
        const val PAGE_SIZE = 25
    }
}

/** What the user fills in to save a new bookmark. */
data class NewRaindrop(
    val link: String,
    val title: String = "",
    val note: String = "",
    val tags: List<String> = emptyList(),
    val collectionId: Long = SystemCollection.UNSORTED,
)
