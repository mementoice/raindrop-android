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
import kotlinx.coroutines.delay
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
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.util.concurrent.TimeUnit

/** Lets the system installer read a downloaded update from the app's cache, and nothing else. */
class UpdateFileProvider : FileProvider()

/** The installed app: versionCode (always rising, CI run number) and versionName (1.2.3). */
data class InstalledVersion(val code: Long, val name: String) {
    /** True for builds that weren't made from a version tag (local and branch builds). */
    val isDev: Boolean get() = !name.first().isDigit()
}

/** Where "Check for updates" stands. `version` is the release's version such as "1.2.0", or null for very old releases. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    /** [notes] are the release's changes from CHANGELOG.md, when they could be read. */
    data class Available(val version: String?, val sizeBytes: Long, val notes: String? = null) : UpdateState
    data class Downloading(val version: String?, val progress: Float) : UpdateState
    /** Android needs "Install unknown apps" switched on for this app first. */
    data class NeedsPermission(val version: String?) : UpdateState
    /** The system installer was opened; it asks the user to confirm. */
    data class Installing(val version: String?) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Self-update from this repository's GitHub Releases. CI publishes a release for every version tag
 * (v1.2.3) with the signed APK attached as <app>-1.2.3-<versionCode>.apk. The versionCode in the
 * file name decides whether a release is newer, because Android installs only a higher versionCode.
 * Older releases were tagged build-<versionCode> and are still understood.
 *
 * The check asks GitHub's API first. If the API can't be reached (some networks time out on
 * api.github.com) or is rate limiting, it reads the same answer from github.com itself: the
 * releases/latest page redirects to the newest tag, and that tag's assets page lists the APK. Both
 * are tried twice before the check gives up with a short message.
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
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    /** For github.com/<repo>/releases/latest, whose redirect names the newest tag. */
    private val noRedirects by lazy { http.newBuilder().followRedirects(false).followSslRedirects(false).build() }
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var release: UpdateRelease? = null
    private var downloaded: Pair<UpdateRelease, File>? = null
    private var job: Job? = null
    /** The quiet check at launch; a tap on Check for updates takes over from it. */
    private var quietJob: Job? = null
    private const val PREFS = "app_updates"
    private const val CHECKED_AT = "quiet_checked_at"
    private const val QUIET_INTERVAL_MS = 4 * 60 * 60 * 1000L

    fun installed(context: Context): InstalledVersion {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return InstalledVersion(
            code = PackageInfoCompat.getLongVersionCode(info),
            name = info.versionName?.takeIf { it.isNotBlank() } ?: "dev",
        )
    }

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

    /**
     * Looks for a newer version in the background when the app starts, at most every four hours.
     * It never shows "Checking" and stays silent when it fails; when it finds one, the state turns
     * Available, which the update popup and Settings both show.
     */
    fun checkQuietly(context: Context) {
        if (job?.isActive == true || quietJob?.isActive == true || _state.value != UpdateState.Idle) return
        val app = context.applicationContext
        if (installed(app).isDev) return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(CHECKED_AT, 0L) in 0 until QUIET_INTERVAL_MS) return
        quietJob = scope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { fetchLatest() }
                prefs.edit().putLong(CHECKED_AT, now).apply()
                if (_state.value == UpdateState.Idle && latest.isNewerThan(installed(app))) {
                    release = latest
                    _state.value = UpdateState.Available(latest.label, latest.sizeBytes, latest.notes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent: the next start tries again, and Check for updates shows any error.
            }
        }
    }

    fun check(context: Context) {
        if (job?.isActive == true) return
        quietJob?.cancel()
        val app = context.applicationContext
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                val latest = withContext(Dispatchers.IO) { fetchLatest() }
                release = latest
                if (latest.isNewerThan(installed(app))) UpdateState.Available(latest.label, latest.sizeBytes, latest.notes)
                else UpdateState.UpToDate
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
        downloaded?.let { (done, file) ->
            if (done.url == target.url && file.exists()) return install(app, done.label, file)
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(target.label, 0f)
            try {
                val apk = withContext(Dispatchers.IO) {
                    download(app, target) { _state.value = UpdateState.Downloading(target.label, it) }
                }
                downloaded = target to apk
                install(app, target.label, apk)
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
        val (done, file) = downloaded ?: return update(context)
        if (!file.exists()) return update(context)
        install(context.applicationContext, done.label, file)
    }

    private fun install(app: Context, version: String?, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(version)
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
            _state.value = UpdateState.Installing(version)
        } catch (_: ActivityNotFoundException) {
            _state.value = UpdateState.Failed("This phone has no package installer to open")
        }
    }

    /** A definite answer from GitHub (no release, no APK): retrying or another route won't change it. */
    private class UpdateError(message: String) : IOException(message)

    private suspend fun fetchLatest(): UpdateRelease {
        var last: IOException? = null
        for (attempt in 0 until 2) {
            if (attempt > 0) delay(1_500)
            for (source in listOf(::fromApi, ::fromWebsite)) {
                try {
                    return source()
                } catch (e: UpdateError) {
                    throw e
                } catch (e: IOException) {
                    last = e
                }
            }
        }
        throw last ?: IOException()
    }

    private fun fromApi(): UpdateRelease {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        http.newCall(request).execute().use { response ->
            when {
                response.code == 404 -> throw UpdateError("No versions are published yet")
                response.code == 403 || response.code == 429 ->
                    throw IOException("GitHub is limiting checks. Try again in a while")
                !response.isSuccessful -> throw IOException("GitHub answered ${response.code}")
            }
            val json = JSONObject(checkNotNull(response.body).string())
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (name.endsWith(".apk")) {
                        return UpdateRelease.parse(
                            tag = json.optString("tag_name"),
                            title = json.optString("name"),
                            assetName = name,
                            url = asset.getString("browser_download_url"),
                            sizeBytes = asset.optLong("size"),
                        )?.copy(notes = json.optString("body").trim().takeIf { it.isNotEmpty() })
                            ?: throw UpdateError("The latest release has no version")
                    }
                }
            }
            throw UpdateError("The latest release has no APK")
        }
    }

    /** The same answer from github.com, for when api.github.com can't be reached or is limiting checks. */
    private fun fromWebsite(): UpdateRelease {
        val latest = Request.Builder().url("https://github.com/$REPO/releases/latest").build()
        val tag = noRedirects.newCall(latest).execute().use { response ->
            val location = response.header("Location")
            if (!response.isRedirect || location == null) throw IOException("GitHub answered ${response.code}")
            location.substringAfter("/releases/tag/", "").substringBefore('?').substringBefore('#')
                .takeIf { it.isNotBlank() } ?: throw UpdateError("No versions are published yet")
        }
        val assets = Request.Builder().url("https://github.com/$REPO/releases/expanded_assets/$tag").build()
        val page = http.newCall(assets).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
            checkNotNull(response.body).string()
        }
        val path = Regex("""href="(/${Regex.escape(REPO)}/releases/download/[^"]+?\.apk)"""", RegexOption.IGNORE_CASE)
            .find(page)?.groupValues?.get(1) ?: throw UpdateError("The latest release has no APK")
        return UpdateRelease.parse(
            tag = Uri.decode(tag),
            title = "",
            assetName = Uri.decode(path.substringAfterLast('/')),
            url = "https://github.com$path",
            sizeBytes = 0,
        )?.let { it.copy(notes = it.name?.let(::changelogNotes)) }
            ?: throw UpdateError("The latest release has no version")
    }

    /** That version's section of CHANGELOG.md on main, for the github.com route, which has no notes. */
    private fun changelogNotes(version: String): String? = try {
        val request = Request.Builder().url("https://github.com/$REPO/raw/main/CHANGELOG.md").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null
            else ReleaseNotes.section(checkNotNull(response.body).string(), version)
        }
    } catch (_: IOException) {
        null
    }

    private suspend fun download(app: Context, target: UpdateRelease, onProgress: (Float) -> Unit): File {
        val dir = File(app.cacheDir, DIR)
        dir.deleteRecursively()
        dir.mkdirs()
        val part = File(dir, "update.part")
        val apk = File(dir, "update.apk")
        http.newCall(Request.Builder().url(target.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw UpdateError("The download failed (GitHub answered ${response.code})")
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
            if (target.sizeBytes > 0 && read != target.sizeBytes) throw UpdateError("The download was cut short. Try again")
        }
        if (!part.renameTo(apk)) throw UpdateError("Couldn't save the download")
        return apk
    }

    /** A short line for Settings; raw exception text (addresses, ports, timeouts) never reaches the screen. */
    private fun describe(e: Exception): String = when (e) {
        is UpdateError -> e.message ?: "Couldn't check for updates"
        is UnknownHostException -> "No internet connection. Check your network and try again"
        is SocketTimeoutException, is ConnectException, is NoRouteToHostException ->
            "Couldn't reach GitHub. Try again in a minute, or on another network"
        is SSLException -> "Couldn't connect securely to GitHub. Try another network"
        else -> "Couldn't check for updates. Try again in a minute"
    }
}

/**
 * One GitHub release, reduced to what the updater needs. [code] is the APK's versionCode when the
 * release says it; [name] is its version such as "1.2.0" when it has one.
 */
data class UpdateRelease(
    val code: Long?,
    val name: String?,
    val url: String,
    val sizeBytes: Long,
    val notes: String? = null,
) {
    /** What Settings shows. Only very old releases have no version name. */
    val label: String? get() = name

    fun isNewerThan(installed: InstalledVersion): Boolean = when {
        code != null -> code > installed.code
        name != null -> installed.isDev || compareVersions(name, installed.name) > 0
        else -> false
    }

    companion object {
        private val SEMVER = Regex("""\d+(\.\d+)*""")

        /**
         * Reads a release. Current releases: tag v1.2.0, asset <app>-1.2.0-<code>.apk. Older ones:
         * tag build-<code>, asset <app>-<code>.apk; a title like "1.0.0" then gives the version.
         */
        fun parse(tag: String, title: String, assetName: String, url: String, sizeBytes: Long): UpdateRelease? {
            val name = tag.removePrefix("v").takeIf { tag.startsWith("v") && SEMVER.matches(it) }
                ?: title.trim().removePrefix("v").takeIf { SEMVER.matches(it) }
            val code = Regex("""-(\d+)\.apk$""").find(assetName)?.groupValues?.get(1)?.toLongOrNull()
                ?: Regex("""^build-(\d+)$""").find(tag)?.groupValues?.get(1)?.toLongOrNull()
            if (code == null && name == null) return null
            return UpdateRelease(code, name, url, sizeBytes)
        }

        /** Compares "1.10.0" and "1.9" part by part; anything after a "-" is ignored. */
        fun compareVersions(a: String, b: String): Int {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }
    }
}

/** The line and button a settings row shows for each [UpdateState]. */
class UpdateUi(
    val summary: String,
    val button: String,
    val enabled: Boolean,
    val onClick: (Context) -> Unit,
)

fun UpdateState.ui(installed: InstalledVersion): UpdateUi {
    val current = if (installed.isDev) "Development build" else "Version ${installed.name}"
    fun named(version: String?) = version?.let { "version $it" } ?: "the new version"
    return when (this) {
        UpdateState.Idle -> UpdateUi(current, "Check", true, AppUpdater::check)
        UpdateState.Checking -> UpdateUi("Checking for a newer version…", "Check", false) {}
        UpdateState.UpToDate -> UpdateUi("$current is the newest", "Check", true, AppUpdater::check)
        is UpdateState.Available -> UpdateUi(
            (version?.let { "Version $it is available" } ?: "A new version is available") + if (sizeBytes > 0) " · ${"%.1f".format(sizeBytes / 1_000_000.0)} MB" else "",
            "Update", true, AppUpdater::update,
        )
        is UpdateState.Downloading -> UpdateUi("Downloading ${named(version)}… ${(progress * 100).toInt()}%", "Update", false) {}
        is UpdateState.NeedsPermission -> UpdateUi(
            "Switch on \"Allow from this source\" in Android's settings, then tap Install",
            "Install", true, AppUpdater::install,
        )
        is UpdateState.Installing -> UpdateUi("Confirm ${named(version)} in the installer", "Install", true, AppUpdater::install)
        is UpdateState.Failed -> UpdateUi(message, "Retry", true, AppUpdater::check)
    }
}
