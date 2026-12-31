package com.dinesh.raindrop

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.dinesh.raindrop.platform.AppUpdater
import com.dinesh.raindrop.platform.CrashGuard
import okio.Path.Companion.toOkioPath

class RaindropApplication : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so even a crash while building the app's objects is remembered for next launch.
        CrashGuard.install(this)
        container = AppContainer(this)
        // A new process means any update that was downloaded has been installed or dropped.
        AppUpdater.cleanUp(this)
    }

    /**
     * Covers are small and seen again and again, so keep plenty of them: a quarter of the app's
     * memory for decoded images and 256 MB on disk, which outlives the process. Coil decodes off
     * the main thread and sizes each image to the view it lands in.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
}
