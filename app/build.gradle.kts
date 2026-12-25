import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries.android)
}

// Release signing credentials: CI supplies them as env vars, local builds read
// them from local.properties (gitignored). Env wins so CI never picks up a
// stray local file.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingCredential(envName: String, propName: String): String? =
    System.getenv(envName) ?: localProps.getProperty(propName)

android {
    namespace = "com.ivor.ivormusic"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.ivor.ivormusic"
        // Android 8.0. Anything below 33 only works because core library
        // desugaring is enabled below - NewPipe Extractor calls Java 10/11
        // methods (URLEncoder.encode(String, Charset) and friends) that the
        // platform did not gain until API 33.
        minSdk = 26
        targetSdk = 36
        versionCode = 34
        versionName = "5.6"
        manifestPlaceholders["appLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // Keep transitive libraries from packaging every translation they
        // publish. Koda exposes exactly these locales in locales_config.xml;
        // unsupported library-only locales otherwise inflate resources.arsc
        // and can make Android imply that the whole app supports them.
        localeFilters += listOf(
            "en",
            "pt-rBR",
            "es",
            "fr",
            "de",
            "it",
            "nl",
            "sv",
            "cs",
            "ro",
            "el",
            "ru",
            "uk",
            "pl",
            "tr",
            "ar",
            "he",
            "fa",
            "hi",
            "th",
            "vi",
            "id",
            "ja",
            "ko",
            "zh-rCN",
            "zh-rTW",
        )
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }
    signingConfigs {
        create("release") {
            storeFile = file("${project.rootDir}/keystore/ivormusic.jks")
            storePassword = signingCredential("KEYSTORE_PASSWORD", "keystore.storePassword")
            keyAlias = signingCredential("KEY_ALIAS", "keystore.keyAlias")
            keyPassword = signingCredential("KEY_PASSWORD", "keystore.keyPassword")
        }
    }

    buildTypes {
        debug {
            // Install beside the release app instead of replacing its data,
            // widgets, media session and sign-in state during testing.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "Koda Debug"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // Load-bearing below API 33, not a nice-to-have. NewPipe Extractor
        // compiles against Java 10/11 library APIs that Android only shipped in
        // API 33 - java.net.URLEncoder.encode(String, Charset),
        // URLDecoder.decode(String, Charset) and
        // Collectors.toUnmodifiableList(). D8's built-in backports do not cover
        // those three, so without this every search throws NoSuchMethodError.
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            // Protobuf ships its schema sources for tooling; the generated
            // runtime messages in the APK do not read them.
            excludes += "/google/protobuf/*.proto"
        }
    }

    testOptions {
        unitTests {
            // android.util.Log is a stub in JVM unit tests and throws
            // "not mocked" on every call, so anything that logs through KLog -
            // which is most of data/ - could not be unit tested at all. Return
            // defaults instead of throwing.
            isReturnDefaultValues = true
        }
    }

}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        // Direct-distribution APKs are the product here, so compress their DEX
        // payload instead of using AGP's minSdk-28+ mmap-oriented default.
        // Keep debug DEX uncompressed for the faster local install cycle.
        variant.packaging.dex.useLegacyPackaging.set(true)
    }
}

// AGP 9 removed the android.kotlinOptions {} block; Kotlin compiler settings live here now.
// The two opt-ins are load-bearing: the M3 Expressive APIs used across the UI layer
// (MaterialShapes, LoadingIndicator) are still experimental and will not compile without them.
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
        )
    }
}

// Build info available via BuildConfig
android.defaultConfig.apply {
    buildConfigField("String", "GITHUB_REPO", "\"ivorisnoob/Koda\"")
    buildConfigField("String", "GITHUB_USERNAME", "\"ivorisnoob\"")
}

// OkHttp 5 ships an Android and a JVM build. The Android one reads its public
// suffix list (used to parse Set-Cookie) from the APK's assets through a
// Context, which a plain JVM unit test does not have; give tests the JVM build.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("com.squareup.okhttp3:okhttp-android"))
            .using(module("com.squareup.okhttp3:okhttp-jvm:${libs.versions.okhttp.get()}"))
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    // HCT scheme generation; UI remains Compose Material 3 Expressive.
    implementation(libs.material.color.utilities)
    implementation(libs.androidx.media3.exoplayer)
    // DefaultMediaSourceFactory loads DashMediaSource / HlsMediaSource
    // reflectively and throws "Module missing for content type" without these.
    // Load-bearing: the NewPipe stream fallback returns a DASH manifest for
    // some videos and an HLS URL for every live stream, so a video player
    // without them dead-ends on "Source error" for exactly those.
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    // The GL pipeline behind ExoPlayer.setVideoEffects, which the opt-in
    // frame interpolation runs in. ExoPlayer finds it reflectively.
    implementation(libs.androidx.media3.effect)
    // Media through the proxy: OkHttp names the destination to a SOCKS proxy
    // instead of resolving it on the phone.
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.network.cache.control)
    implementation(libs.androidsvg)
    // The home screen widget. Compose-shaped (Glance), which is why the
    // widget can share the app's design language without RemoteViews XML.
    implementation(libs.androidx.glance.appwidget)
    // Bridges a Material 3 ColorScheme into Glance, so the widgets follow the
    // palette chosen in Settings instead of raw system dynamic color.
    implementation(libs.androidx.glance.material3)
    // The background upload check over the local subscriptions feed.
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.aboutlibraries.compose.m3)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.ui.text.google.fonts)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.documentfile)

    // YouTube Music Integration
    implementation(libs.newpipe.extractor) {
        // NewPipe calls Rhino's core API directly; its optional javax.script
        // adapter has no call sites in either the extractor or Koda.
        exclude(group = "org.mozilla", module = "rhino-engine")
    }
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.security.crypto)
    // Points the sign-in WebView at the proxy bridge.
    implementation(libs.androidx.webkit)
    implementation(libs.kotlinx.coroutines.guava)
    // Local files may carry lyrics in ID3, Vorbis/FLAC, MP4 and other tag
    // formats. Keep that container-specific parsing out of the player.
    implementation(libs.jaudiotagger)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    // A real org.json on the unit-test classpath, shadowing the Android stub.
    // `isReturnDefaultValues` makes every stubbed android.jar method return a
    // default rather than throw, which is what lets KLog run in JVM tests - but
    // org.json is stubbed the same way, so JSONObject/JSONArray silently parse
    // to nothing. Any parser in data/ is untestable without this.
    testImplementation(libs.json.unit.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
