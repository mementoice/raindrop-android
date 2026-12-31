plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.ksp)
}

// Set by CI from the RELEASE_KEYSTORE_BASE64 secret; absent everywhere else.
val releaseKeystore: File? = System.getenv("RELEASE_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "com.dinesh.raindrop"
    // Compose 1.13 (BOM 2026.11.01) needs the Android 17 minor SDK release, API 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.dinesh.raindrop"
        minSdk = 26
        targetSdk = 37
        // CI numbers each build, so a newer APK always installs over an older one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "dev"

        // The API the app talks to. CI builds one test APK against a stand-in server on the
        // emulator's host (scripts/mock_raindrop.py) to exercise the real-data path; every other
        // build talks to Raindrop itself, and only that test build allows plain http.
        val apiBase = providers.gradleProperty("raindrop.apiBase").orNull
        buildConfigField("String", "API_BASE", "\"${apiBase ?: "https://api.raindrop.io/rest/v1/"}\"")
        manifestPlaceholders["usesCleartextTraffic"] = (apiBase?.startsWith("http://") == true).toString()
    }

    signingConfigs {
        // The throwaway test key for debug builds, and for release builds made without the
        // private key (pull requests, local builds). See signing/README.md.
        create("test") {
            storeFile = rootProject.file("signing/test.keystore")
            storePassword = "android"
            keyAlias = "raindroptest"
            keyPassword = "android"
        }
        // The private release key. It lives only in GitHub Actions secrets; CI decodes it to a
        // temporary file and passes the path and password in these variables.
        if (releaseKeystore != null) {
            create("private") {
                storeFile = releaseKeystore
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "release"
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // A separate app id, so the debug and release builds can sit side by side on one phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("test")
        }
        release {
            // R8 full mode: shrinks, optimizes and inlines, which is where most of Compose's
            // release speed comes from. Judge smoothness on this build, never on debug.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // CI signs with the private key and publishes the APK as a GitHub Release, which
            // Settings > Check for updates installs. Without the key it falls back to the test key.
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "private" else "test")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // The lint pass that runs inside every release build took over a minute of each CI build.
        // Run `./gradlew lint` by hand when it's wanted.
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        // Material 3 Expressive: the loading indicator, MaterialShapes and the pull-to-refresh
        // loading indicator are still marked experimental in Material 3 1.5.
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

composeCompiler {
    // Strong skipping is on by default in Kotlin 2.x. This file adds classes the compiler can't
    // see are immutable (List from kotlin.collections, java.time, the API models), so composables
    // taking them skip when nothing changed.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
}

baselineProfile {
    // Profiles are generated on a phone or emulator with :baselineprofile and committed, not
    // regenerated on every build (CI has no device). See the README.
    automaticGenerationDuringBuild = false
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.browser)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.haze)
    implementation(libs.haze.blur)

    // Raindrop API: HTTP, the offline cache, and the stored token.
    implementation(libs.okhttp)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // Applies the Baseline Profile at install time on devices without Play's cloud profiles.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// CHANGELOG.md at the repository's root is bundled as an asset, so the app can show what's new.
val changelogAssets = layout.buildDirectory.dir("generated/changelog").get().asFile
val copyChangelog = tasks.register<Copy>("copyChangelog") {
    from(rootProject.file("CHANGELOG.md"))
    into(changelogAssets)
}
android.sourceSets.getByName("main").assets.srcDir(changelogAssets)
tasks.named("preBuild") { dependsOn(copyChangelog) }
