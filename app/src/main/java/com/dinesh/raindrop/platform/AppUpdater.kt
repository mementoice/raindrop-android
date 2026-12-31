package com.dinesh.raindrop.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Lets the system installer read a downloaded update from the app's cache, and nothing else. */
class UpdateFileProvider : FileProvider()

/** Where "Check for updates" stands. `build` is a CI build number, the same as the versionCode. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val build: Long) : UpdateState
    data class Available(val build: Long, val sizeBytes: Long) : UpdateState
    data class Downloading(val build: Long, val progress: Float) : UpdateState
    /** Android needs "Install unknown apps" switched on for this app first. */
    data class NeedsPermission(val build: Long) : UpdateState
    /** The system installer was opened; it asks the user to confirm. */
    data class Installing(val build: Long) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Self-update from this repository's GitHub Releases. CI publishes every main-branch build as a
 * release tagged build-<run number> with the signed APK attached, and the run number is also the
 * app's versionCode, so a higher tag means a newer build.
 *
 * The flow: check the latest release, download its APK into cache/updates, hand it to Android's
 * package installer (the user confirms), and delete the file on the next start. Android refuses
 * an APK signed with any other key, so only builds signed with this app's release key install.
 */
object AppUpdater {
    private const val REPO = "mementoice/raindrop-android"
    private const val DIR = "updates"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private class Release(val build: Long, val url: String, val sizeBytes: Long)

    private var release: Release? = null
    private var downloaded: Pair<Long, File>? = null
    private var job: Job? = null

    fun installedBuild(context: Context): Long =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    /**
     * Deletes leftover downloads. Call it when the app starts; it leaves a download alone while
     * the installer may still be reading it in this same process.
     */
    fun cleanUp(context: Context) {
        if (job?.isActive == true) return
        if (_state.value is UpdateState.Installing || _state.value is UpdateState.NeedsPermission) return
        downloaded = null
        File(context.cacheDir, DIR).deleteRecursively()
    }

    fun check(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                val latest = withContext(Dispatchers.IO) { fetchLatest() }
                val installed = installedBuild(app)
                release = latest
                if (latest.build <= installed) UpdateState.UpToDate(installed)
                else UpdateState.Available(latest.build, latest.sizeBytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(describe(e))
            }
        }
    }

    /** Downloads the release found by [check] and opens the installer. */
    fun update(context: Context) {
        if (job?.isActive == true) return
        val target = release ?: return check(context)
        val app = context.applicationContext
        downloaded?.let { (build, file) ->
            if (build == target.build && file.exists()) return install(app, build, file)
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(target.build, 0f)
            try {
                val apk = withContext(Dispatchers.IO) {
                    download(app, target) { _state.value = UpdateState.Downloading(target.build, it) }
                }
                downloaded = target.build to apk
                install(app, target.build, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                File(app.cacheDir, DIR).deleteRecursively()
                _state.value = UpdateState.Failed(describe(e))
            }
        }
    }

    /** Opens the installer again, for when it was closed or the permission was just granted. */
    fun install(context: Context) {
        val (build, file) = downloaded ?: return update(context)
        if (!file.exists()) return update(context)
        install(context.applicationContext, build, file)
    }

    private fun install(app: Context, build: Long, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(build)
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                app.startActivity(settings)
            } catch (_: ActivityNotFoundException) {
                // Some phones have no direct page; the row tells the user what to switch on.
            }
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(intent)
            _state.value = UpdateState.Installing(build)
        } catch (_: ActivityNotFoundException) {
            _state.value = UpdateState.Failed("This phone has no package installer to open")
        }
    }

    private fun fetchLatest(): Release {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        http.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> throw IOException("No builds are published yet")
                response.code == 403 || response.code == 429 ->
                    throw IOException("GitHub is limiting checks. Try again in a while")
                !response.isSuccessful -> throw IOException("GitHub answered ${response.code}")
            }
            val json = JSONObject(checkNotNull(response.body).string())
            val build = Regex("\\d+").find(json.optString("tag_name"))?.value?.toLongOrNull()
                ?: throw IOException("The latest release has no build number")
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk")) {
                        return Release(build, asset.getString("browser_download_url"), asset.optLong("size"))
                    }
                }
            }
            throw IOException("The latest release has no APK")
        }
    }

    private suspend fun download(app: Context, target: Release, onProgress: (Float) -> Unit): File {
        val dir = File(app.cacheDir, DIR)
        dir.deleteRecursively()
        dir.mkdirs()
        val part = File(dir, "build-${target.build}.part")
        val apk = File(dir, "build-${target.build}.apk")
        http.newCall(Request.Builder().url(target.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download failed (${response.code})")
            val body = checkNotNull(response.body)
            val total = body.contentLength().takeIf { it > 0 } ?: target.sizeBytes
            var read = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0) {
                            val percent = (read * 100 / total).toInt().coerceAtMost(100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
            }
            if (target.sizeBytes > 0 && read != target.sizeBytes) throw IOException("The download was cut short")
        }
        if (!part.renameTo(apk)) throw IOException("Couldn't save the download")
        return apk
    }

    private fun describe(e: Exception): String = when (e) {
        is UnknownHostException -> "No connection"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Something went wrong"
    }
}

/** The line and button a settings row shows for each [UpdateState]. */
class UpdateUi(
    val summary: String,
    val button: String,
    val enabled: Boolean,
    val onClick: (Context) -> Unit,
)

fun UpdateState.ui(installedBuild: Long): UpdateUi = when (this) {
    UpdateState.Idle -> UpdateUi("Build $installedBuild installed", "Check", true, AppUpdater::check)
    UpdateState.Checking -> UpdateUi("Checking GitHub for a newer build…", "Check", false) {}
    is UpdateState.UpToDate -> UpdateUi("You have the newest build ($build)", "Check", true, AppUpdater::check)
    is UpdateState.Available -> UpdateUi(
        "Build $build is ready" + if (sizeBytes > 0) " · ${"%.1f".format(sizeBytes / 1_000_000.0)} MB" else "",
        "Update", true, AppUpdater::update,
    )
    is UpdateState.Downloading -> UpdateUi("Downloading build $build… ${(progress * 100).toInt()}%", "Update", false) {}
    is UpdateState.NeedsPermission -> UpdateUi(
        "Switch on \"Allow from this source\" in Android's settings, then tap Install",
        "Install", true, AppUpdater::install,
    )
    is UpdateState.Installing -> UpdateUi("Confirm build $build in the installer", "Install", true, AppUpdater::install)
    is UpdateState.Failed -> UpdateUi(message, "Retry", true, AppUpdater::check)
}
