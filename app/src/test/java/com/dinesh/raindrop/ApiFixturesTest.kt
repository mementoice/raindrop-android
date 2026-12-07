package com.dinesh.raindrop

import com.dinesh.raindrop.data.api.RaindropApi
import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.RaindropQuery
import com.dinesh.raindrop.ui.components.toTree
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/**
 * Decodes real-shaped Raindrop answers (src/test/resources/raindrop, the same files the CI
 * emulator test serves) through the real client, over HTTP, so extra fields, nulls and unknown
 * types are proven not to break sign-in or the lists.
 */
class ApiFixturesTest {
    private lateinit var server: HttpServer
    private lateinit var api: RaindropApi

    private val routes = mapOf(
        "/rest/v1/user" to "user",
        "/rest/v1/user/stats" to "user_stats",
        "/rest/v1/collections" to "collections",
        "/rest/v1/collections/childrens" to "collections_childrens",
        "/rest/v1/raindrops/0" to "raindrops",
        "/rest/v1/raindrop/900001" to "raindrop",
        "/rest/v1/tags" to "tags",
    )

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val name = routes[exchange.requestURI.path]
            val body = name?.let { javaClass.getResource("/raindrop/$it.json")!!.readBytes() } ?: "{}".toByteArray()
            exchange.sendResponseHeaders(if (name != null) 200 else 404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        api = RaindropApi(
            client = OkHttpClient(),
            token = { "fixture-token" },
            onUnauthorized = {},
            baseUrl = "http://127.0.0.1:${server.address.port}/rest/v1/".toHttpUrl(),
        )
    }

    @After
    fun stop() = server.stop(0)

    @Test
    fun decodesEveryRealShapedAnswer() = runBlocking {
        assertEquals("reader@example.com", api.user().email)
        assertEquals(listOf(101L, 102L, 103L), api.user().groups.single().collections)

        val collections = api.rootCollections() + api.childCollections()
        assertEquals(7, collections.size)
        val tree = collections.toTree()
        assertEquals("every collection shows once", collections.map { it.id }.toSet(), tree.map { it.collection.id }.toSet())
        assertEquals(tree.size, tree.map { it.collection.id }.toSet().size)

        val stats = api.stats().associate { it.id to it.count }
        assertEquals(57, stats[0L])

        val page = api.raindrops(RaindropQuery(), page = 0, perPage = 25)
        assertEquals(30, page.items.size)
        assertEquals(57, page.count)
        val nulls = page.items.first { it.id == 900006L }
        assertEquals("", nulls.title)
        assertEquals(null, nulls.cover)
        assertEquals("an unknown type reads as a link", BookmarkType.Link, page.items.first { it.id == 900009L }.type)
        assertTrue(page.items.any { it.highlights.isNotEmpty() })

        assertEquals(900001L, api.raindrop(900001).id)
        assertEquals(4, api.tags().size)
    }
}
