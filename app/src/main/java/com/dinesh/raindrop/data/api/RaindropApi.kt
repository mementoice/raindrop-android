package com.dinesh.raindrop.data.api

import com.dinesh.raindrop.data.AuthException
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.data.model.Tag
import com.dinesh.raindrop.data.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Decodes Raindrop's JSON leniently: unknown fields are skipped and nulls fall back to defaults. */
val ApiJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}

@Serializable
class ItemsResponse<T>(val items: List<T> = emptyList(), val count: Int? = null)

@Serializable
class ItemResponse<T>(val item: T)

@Serializable
class UserResponse(val user: User)

@Serializable
class StatItem(@SerialName("_id") val id: Long, val count: Int = 0)

@Serializable
private class ErrorResponse(val errorMessage: String? = null, val error: String? = null)

/** What the app sends to create or change a bookmark. Null fields are left out of the JSON. */
@Serializable
class RaindropBody(
    val link: String,
    val title: String? = null,
    val note: String? = null,
    val excerpt: String? = null,
    val tags: List<String>? = null,
    val collection: Ref? = null,
    val important: Boolean? = null,
    /** An empty object asks Raindrop to fetch the page's cover and description in the background. */
    val pleaseParse: JsonObject? = null,
)

/** Raindrop answered with an error other than a bad token. */
class ApiException(val code: Int, message: String) : Exception(message)

/** The phone couldn't reach Raindrop at all. */
class OfflineException(cause: Throwable) : IOException("Can't reach Raindrop. Check your connection.", cause)

/**
 * Raindrop's REST API (api.raindrop.io/rest/v1), one function per call the app makes.
 * The token goes only into the Authorization header; nothing here logs requests or headers.
 */
class RaindropApi(
    private val client: OkHttpClient,
    private val token: () -> String?,
    /** Called when Raindrop refuses the token, so the app can sign out. */
    private val onUnauthorized: () -> Unit,
    private val limiter: RateLimiter = RateLimiter(),
    private val baseUrl: HttpUrl = "https://api.raindrop.io/rest/v1/".toHttpUrl(),
) {
    suspend fun user(): User = get("user", UserResponse.serializer()).user

    suspend fun rootCollections(): List<Collection> = get("collections", items(Collection.serializer())).items

    suspend fun childCollections(): List<Collection> = get("collections/childrens", items(Collection.serializer())).items

    suspend fun stats(): List<StatItem> = get("user/stats", items(StatItem.serializer())).items

    suspend fun raindrops(query: RaindropQuery, page: Int, perPage: Int): ItemsResponse<Raindrop> =
        get("raindrops/${query.collectionId}", items(Raindrop.serializer())) {
            addQueryParameter("sort", query.sort.apiValue)
            addQueryParameter("page", page.toString())
            addQueryParameter("perpage", perPage.coerceIn(1, 50).toString())
            query.searchParam().takeIf { it.isNotEmpty() }?.let { addQueryParameter("search", it) }
        }

    suspend fun raindrop(id: Long): Raindrop = get("raindrop/$id", ItemResponse.serializer(Raindrop.serializer())).item

    suspend fun create(body: RaindropBody): Raindrop =
        send("POST", "raindrop", body, ItemResponse.serializer(Raindrop.serializer())).item

    suspend fun update(id: Long, body: RaindropBody): Raindrop =
        send("PUT", "raindrop/$id", body, ItemResponse.serializer(Raindrop.serializer())).item

    suspend fun delete(id: Long) {
        call("DELETE", url("raindrop/$id"), null)
    }

    suspend fun tags(): List<Tag> = get("tags", items(Tag.serializer())).items

    private fun <T> items(item: KSerializer<T>) = ItemsResponse.serializer(item)

    private fun url(path: String, params: HttpUrl.Builder.() -> Unit = {}): HttpUrl =
        baseUrl.newBuilder().addPathSegments(path).apply(params).build()

    private suspend fun <T> get(path: String, serializer: KSerializer<T>, params: HttpUrl.Builder.() -> Unit = {}): T {
        val text = call("GET", url(path, params), null)
        return withContext(Dispatchers.Default) { ApiJson.decodeFromString(serializer, text) }
    }

    private suspend fun <T> send(method: String, path: String, body: RaindropBody, serializer: KSerializer<T>): T {
        val text = call(method, url(path), ApiJson.encodeToString(RaindropBody.serializer(), body))
        return withContext(Dispatchers.Default) { ApiJson.decodeFromString(serializer, text) }
    }

    private suspend fun call(method: String, url: HttpUrl, json: String?): String {
        val bearer = token()?.takeIf { it.isNotBlank() } ?: throw AuthException("Not signed in")
        var attempt = 0
        while (true) {
            limiter.acquire()
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $bearer")
                .method(method, json?.toRequestBody(JSON_TYPE))
                .build()
            val response = try {
                client.newCall(request).await()
            } catch (e: IOException) {
                throw OfflineException(e)
            }
            val (code, text) = response.use { r ->
                limiter.observe(
                    remaining = r.header("RateLimit-Remaining")?.toIntOrNull()
                        ?: r.header("X-RateLimit-Remaining")?.toIntOrNull(),
                    resetEpochSeconds = r.header("X-RateLimit-Reset")?.toLongOrNull(),
                )
                if (r.code == 429) {
                    limiter.backOff(
                        resetEpochSeconds = r.header("X-RateLimit-Reset")?.toLongOrNull(),
                        retryAfterSeconds = r.header("Retry-After")?.toLongOrNull(),
                    )
                }
                r.code to withContext(Dispatchers.IO) { r.body.string() }
            }
            when {
                code == 401 -> {
                    onUnauthorized()
                    throw AuthException("Raindrop didn't accept the token")
                }
                code == 429 && attempt++ < MAX_RETRIES -> continue
                code !in 200..299 -> throw ApiException(code, errorMessage(text) ?: "Raindrop answered with error $code")
                else -> return text
            }
        }
    }

    private fun errorMessage(text: String): String? =
        runCatching { ApiJson.decodeFromString(ErrorResponse.serializer(), text) }.getOrNull()
            ?.let { it.errorMessage ?: it.error }
            ?.takeIf { it.isNotBlank() }

    private companion object {
        val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        const val MAX_RETRIES = 2
    }
}

/** Raindrop's search syntax: free text, then `#tag` (quoted when it has spaces), then `type:article`. */
fun RaindropQuery.searchParam(): String = buildList {
    text.trim().takeIf { it.isNotEmpty() }?.let(::add)
    tags.forEach { tag -> add(if (tag.any(Char::isWhitespace)) "#\"$tag\"" else "#$tag") }
    type?.let { add("type:${it.apiName}") }
}.joinToString(" ")

val BookmarkType.apiName: String get() = name.lowercase()

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response) { _, value, _ -> value.close() }
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
