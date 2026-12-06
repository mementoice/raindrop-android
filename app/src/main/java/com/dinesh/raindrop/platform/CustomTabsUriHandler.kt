package com.dinesh.raindrop.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.ui.platform.UriHandler
import androidx.core.net.toUri

/** Opens links in a Custom Tab (an in-app browser tab), falling back to any app that handles the link. */
class CustomTabsUriHandler(private val context: Context) : UriHandler {
    override fun openUri(uri: String) {
        val parsed: Uri = uri.toUri()
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, parsed)
        } catch (e: ActivityNotFoundException) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, parsed).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
