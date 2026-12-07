package com.dinesh.raindrop.data.sample

import com.dinesh.raindrop.data.model.BookmarkType
import com.dinesh.raindrop.data.model.Collection
import com.dinesh.raindrop.data.model.CollectionGroup
import com.dinesh.raindrop.data.model.Highlight
import com.dinesh.raindrop.data.model.Raindrop
import com.dinesh.raindrop.data.model.Ref
import com.dinesh.raindrop.data.model.SystemCollection
import com.dinesh.raindrop.data.model.User
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Made-up content for building the UI before the API is wired in. */
internal object SampleData {

    val user = User(
        id = 1,
        fullName = "Sample User",
        email = "sample@example.com",
        pro = true,
        groups = listOf(
            CollectionGroup(title = "Work", sort = 0, collections = listOf(WORK, DESIGN)),
            CollectionGroup(title = "Personal", sort = 1, collections = listOf(READING, RECIPES)),
        ),
    )

    const val WORK = 101L
    const val FRAPPE = 102L
    const val ANDROID = 103L
    const val COMPOSE = 104L
    const val READING = 105L
    const val ARTICLES = 106L
    const val RECIPES = 107L
    const val DESIGN = 108L

    val collections = listOf(
        Collection(WORK, "Work", color = "#1E6FD9", expanded = true, sort = 0),
        Collection(FRAPPE, "Frappe and ERPNext", parent = Ref(WORK), sort = 0),
        Collection(ANDROID, "Android", parent = Ref(WORK), expanded = true, sort = 1),
        Collection(COMPOSE, "Compose", parent = Ref(ANDROID), sort = 0),
        Collection(READING, "Reading list", color = "#E8833A", sort = 1),
        Collection(ARTICLES, "Long reads", parent = Ref(READING), sort = 0),
        Collection(RECIPES, "Recipes", color = "#3BA55D", sort = 2),
        Collection(DESIGN, "Design", color = "#9C4DCC", sort = 3),
    )

    private data class Seed(
        val title: String,
        val link: String,
        val collection: Long,
        val type: BookmarkType = BookmarkType.Link,
        val tags: List<String> = emptyList(),
        val excerpt: String = "",
        val note: String = "",
        val highlights: List<String> = emptyList(),
        val important: Boolean = false,
    )

    private val seeds = listOf(
        Seed(
            "Jetpack Compose overview", "https://developer.android.com/develop/ui/compose", COMPOSE,
            BookmarkType.Article, listOf("android", "compose"),
            "Compose is Android's recommended toolkit for building native UI.",
            highlights = listOf("Compose simplifies and accelerates UI development on Android."),
            important = true,
        ),
        Seed(
            "Type-safe navigation in Compose", "https://developer.android.com/guide/navigation/design/type-safety", COMPOSE,
            BookmarkType.Article, listOf("android", "compose", "navigation"),
            "Use Kotlin serializable objects and classes as navigation routes.",
        ),
        Seed(
            "State and Jetpack Compose", "https://developer.android.com/develop/ui/compose/state", COMPOSE,
            BookmarkType.Article, listOf("compose", "state"),
            "How state drives recomposition, and where to hoist it.",
            note = "Re-read the part on state hoisting before the detail screen.",
            highlights = listOf(
                "State in an app is any value that can change over time.",
                "Composable functions can use remember to store an object in memory.",
            ),
        ),
        Seed(
            "Material 3 for Compose", "https://developer.android.com/develop/ui/compose/designsystems/material3", COMPOSE,
            BookmarkType.Article, listOf("compose", "material"),
        ),
        Seed(
            "Receiving simple data from other apps", "https://developer.android.com/training/sharing/receive", ANDROID,
            BookmarkType.Article, listOf("android", "share"),
            "Handle ACTION_SEND so other apps can share text and links with yours.",
        ),
        Seed(
            "Custom Tabs overview", "https://developer.chrome.com/docs/android/custom-tabs", ANDROID,
            BookmarkType.Article, listOf("android", "browser"),
        ),
        Seed(
            "Kotlin coroutines guide", "https://kotlinlang.org/docs/coroutines-guide.html", ANDROID,
            BookmarkType.Document, listOf("kotlin", "coroutines"),
        ),
        Seed(
            "Frappe Framework documentation", "https://docs.frappe.io/framework", FRAPPE,
            BookmarkType.Document, listOf("frappe", "docs"),
            "Full-stack, batteries-included web framework written in Python and JavaScript.",
            important = true,
        ),
        Seed(
            "ERPNext user manual", "https://docs.erpnext.com", FRAPPE,
            BookmarkType.Document, listOf("erpnext", "docs"),
        ),
        Seed(
            "Frappe Docker", "https://github.com/frappe/frappe_docker", FRAPPE,
            BookmarkType.Link, listOf("frappe", "docker", "devops"),
            "Docker images for production and development setups of the Frappe framework and ERPNext.",
            note = "Compare with the swarm setup on UAT.",
        ),
        Seed(
            "Raindrop.io API documentation", "https://developer.raindrop.io", WORK,
            BookmarkType.Document, listOf("raindrop", "api"),
            "REST API for collections, raindrops, tags, highlights and more.",
            highlights = listOf("Test token is the fastest way to start working with the API."),
        ),
        Seed(
            "The Architecture of Open Source Applications", "https://aosabook.org/en/", ARTICLES,
            BookmarkType.Article, listOf("architecture", "books"),
        ),
        Seed(
            "Falsehoods programmers believe about time", "https://gist.github.com/timvisee/fcda9bbdff88d45cc9061606b4b923ca", ARTICLES,
            BookmarkType.Article, listOf("time", "programming"),
            highlights = listOf("There are always 24 hours in a day."),
        ),
        Seed(
            "How to Write a Git Commit Message", "https://cbea.ms/git-commit/", READING,
            BookmarkType.Article, listOf("git", "writing"),
        ),
        Seed(
            "Inside the Linux kernel (video)", "https://www.youtube.com/watch?v=example", READING,
            BookmarkType.Video, listOf("linux", "talks"),
        ),
        Seed(
            "Hyderabadi biryani", "https://example.com/recipes/hyderabadi-biryani", RECIPES,
            BookmarkType.Article, listOf("rice", "weekend"),
            note = "Soak the rice for 30 minutes.",
        ),
        Seed(
            "Pesarattu", "https://example.com/recipes/pesarattu", RECIPES,
            BookmarkType.Article, listOf("breakfast"),
        ),
        Seed(
            "Material Design 3", "https://m3.material.io", DESIGN,
            BookmarkType.Link, listOf("design", "material"),
        ),
        Seed(
            "Refactoring UI", "https://www.refactoringui.com", DESIGN,
            BookmarkType.Link, listOf("design", "books"),
        ),
        Seed(
            "Podcast: Android Developers Backstage", "https://adbackstage.libsyn.com", SystemCollection.UNSORTED,
            BookmarkType.Audio, listOf("android", "podcast"),
        ),
        Seed(
            "Screenshot from the standup", "https://example.com/images/standup.png", SystemCollection.UNSORTED,
            BookmarkType.Image,
        ),
        Seed(
            "Something to read later", "https://example.org/later", SystemCollection.UNSORTED,
        ),
    )

    /** The seeds plus enough filler that "All bookmarks" spans a few pages. */
    fun raindrops(now: Instant = Instant.now()): List<Raindrop> {
        val filler = (1..40).map { n ->
            Seed(
                title = "Compose tip #$n",
                link = "https://example.com/compose-tips/$n",
                collection = if (n % 3 == 0) SystemCollection.UNSORTED else COMPOSE,
                type = BookmarkType.Article,
                tags = listOfNotNull("compose", "tips", "performance".takeIf { n % 4 == 0 }),
                excerpt = "A short sample bookmark used to show paging.",
            )
        }
        return (seeds + filler).mapIndexed { index, seed ->
            val created = now.minus((index * 7L) + 1, ChronoUnit.HOURS).toString()
            val id = 1000L + index
            Raindrop(
                id = id,
                link = seed.link,
                title = seed.title,
                excerpt = seed.excerpt,
                note = seed.note,
                type = seed.type,
                tags = seed.tags,
                cover = "https://picsum.photos/seed/rd$id/480/300",
                domain = domainOf(seed.link),
                created = created,
                lastUpdate = created,
                collection = Ref(seed.collection),
                highlights = seed.highlights.mapIndexed { i, text ->
                    Highlight(
                        id = "h$id-$i",
                        text = text,
                        color = HIGHLIGHT_COLORS[(index + i) % HIGHLIGHT_COLORS.size],
                        created = created,
                    )
                },
                important = seed.important,
            )
        }
    }

    private val HIGHLIGHT_COLORS = listOf("yellow", "blue", "green", "pink")

    fun domainOf(link: String): String =
        link.substringAfter("://", link).substringBefore('/').substringBefore('?').removePrefix("www.")
}
