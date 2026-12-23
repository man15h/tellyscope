// SPDX-License-Identifier: GPL-3.0-only

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HostTestBuilder
import java.util.zip.ZipFile
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

/**
 * Builds that leave out Kadb's hidden-API bypass (org.lsposed.hiddenapibypass), which Play flags. Kadb
 * uses it only to reach the platform's Conscrypt when pairing; these builds compile src/conscryptShim
 * instead, which Kadb finds by name and which pairs through the public SSLSockets (Android 12+).
 */
val conscryptShimFlavors = setOf("play")

android {
    namespace = "app.tellyscope"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.tellyscope"
        // 26 (Android 8.0): java.time and adaptive icons without desugaring, ~97% of
        // phones in use. Kadb needs 23; the TV side has its own floor (wireless debugging is 11+).
        minSdk = 26
        targetSdk = 37
        // A PR into main must raise both past the latest v* tag (.github/workflows/release-check.yml).
        versionCode = 31
        versionName = "0.18.0"

        // An alpha tag (release.yml, vX.Y.Z-alpha.N on dev) passes -Ptellyscope.alpha=N:
        // a separate app ID, so it installs next to the release.
        providers.gradleProperty("tellyscope.alpha").orNull?.let { run ->
            applicationIdSuffix = ".alpha"
            versionNameSuffix = "-alpha.$run"
        }

        // Where the launcher, app name and streaming lists are downloaded from (DATA_BASE): dev/data/
        // for an alpha, so a data/ change reaches alpha before prod, and main/data/ for a release.
        // -Ptellyscope.data=<raw folder URL ending in /> overrides both, e.g. to try a branch.
        val dataBranch = if (providers.gradleProperty("tellyscope.alpha").isPresent) "dev" else "main"
        val data = providers.gradleProperty("tellyscope.data").orNull ?: "https://raw.githubusercontent.com/man15h/tellyscope/$dataBranch/data/"
        buildConfigField("String", "DATA_BASE", "\"$data\"")
    }

    // Two builds of one app: the same app ID and release key. github is the APK on GitHub releases;
    // play is the Play Store's AAB. The update check and the Projectivy download are in src/github
    // only, so the Play build never compiles them (src/play has the stubs); BuildConfig.PLAY is for
    // what differs on screen. checkPlayRelease*NoGitHubApi below proves it on every Play build.
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "PLAY", "false")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "PLAY", "true")
        }
        configureEach {
            val shim = name in conscryptShimFlavors
            buildConfigField("boolean", "CONSCRYPT_SHIM", "$shim")
            if (shim) proguardFiles("proguard-conscrypt-shim.pro")
        }
    }
    conscryptShimFlavors.forEach { sourceSets[it].java.srcDir("src/conscryptShim/java") }

    // Only the languages Tellyscope is translated into: drops the ~80 other locales AndroidX and
    // Material ship (about 440 KB). A new values-xx/strings.xml adds its code here too.
    androidResources {
        localeFilters += listOf("en", "es", "zh-rCN", "ja", "ru", "hi", "tr", "pt-rBR", "cs", "bn", "ar")
        // Lists them for Android 13+'s per-app language setting (default locale: res/resources.properties).
        generateLocaleConfig = true
    }

    // Only CI signs, from repo secrets; without RELEASE_KEYSTORE the release APK is unsigned.
    val keystore = providers.environmentVariable("RELEASE_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                // keytool's PKCS12 default has one password for the store and the key.
                val password = providers.environmentVariable("RELEASE_KEY_PASSWORD").get()
                storePassword = password
                keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").get()
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            // Bouncy Castle (via Kadb) ships the same license files in three jars.
            excludes += setOf("META-INF/LICENSE.md", "META-INF/LICENSE-notice.md")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The helpers' pure parts (BannerColors) are unit-tested like app code.
    sourceSets["test"].java.srcDir("src/helper/java")

    testOptions {
        // Robolectric renders the screenshot tests (see ScreenshotTest).
        unitTests.isIncludeAndroidResources = true
    }
}

// The TV helpers (src/helper: Labels, the remote's Keys, the player's Art and Watch, and the Play build's Cast): plain Java against android.jar, dexed on
// their own and shipped as one asset. They run on the TV through app_process, so they must not touch
// app code or libraries.
val compileLabelHelper by tasks.registering(JavaCompile::class) {
    source = fileTree("src/helper/java")
    classpath = files(androidComponents.sdkComponents.bootClasspath)
    destinationDirectory = layout.buildDirectory.dir("intermediates/labelHelper/classes")
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

/** D8 ships inside AGP, so this needs no build-tools version of its own. */
abstract class DexLabelHelper : DefaultTask() {
    @get:InputFiles abstract val classes: ConfigurableFileCollection
    @get:InputFiles abstract val androidJar: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun dex() {
        val out = outputDir.get().asFile.also { it.deleteRecursively(); it.mkdirs() }
        D8.run(
            D8Command.builder()
                .addProgramFiles(classes.asFileTree.matching { include("**/*.class") }.files.map { it.toPath() })
                .addLibraryFiles(androidJar.files.map { it.toPath() })
                // Old TVs too: the fallback covers OEM blocks, not a dex the TV can't load.
                .setMinApiLevel(21)
                .setOutput(out.resolve("label-helper.jar").toPath(), OutputMode.DexIndexed)
                .build(),
        )
    }
}

val dexLabelHelper by tasks.registering(DexLabelHelper::class) {
    classes.from(compileLabelHelper)
    androidJar.from(androidComponents.sdkComponents.bootClasspath)
    outputDir = layout.buildDirectory.dir("generated/labelHelper/assets")
}

/** The same helper jar for the Windows app (:desktop), which bundles it as a resource. */
val labelHelper by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}
artifacts { add("labelHelper", dexLabelHelper.flatMap { it.outputDir }) }

/** The repo's CHANGELOG.md, shipped as an asset so What's new matches the installed version, offline. */
abstract class BundleChangelog : DefaultTask() {
    @get:InputFile abstract val changelog: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun copy() {
        val out = outputDir.get().asFile.also { it.deleteRecursively(); it.mkdirs() }
        changelog.get().asFile.copyTo(out.resolve("CHANGELOG.md"))
    }
}

val bundleChangelog by tasks.registering(BundleChangelog::class) {
    changelog = rootProject.layout.projectDirectory.file("CHANGELOG.md")
    outputDir = layout.buildDirectory.dir("generated/changelog/assets")
}

/** The TV side of Cast in the GitHub build: :receiver's release APK, which the phone installs on the TV from this asset. */
val receiverApk by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

abstract class BundleReceiver : DefaultTask() {
    @get:InputFiles abstract val apkDir: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun copy() {
        val out = outputDir.get().asFile.also { it.deleteRecursively(); it.mkdirs() }
        apkDir.asFileTree.matching { include("*.apk") }.singleFile.copyTo(out.resolve("mirror-receiver.apk"))
    }
}

val bundleReceiver by tasks.registering(BundleReceiver::class) {
    apkDir.from(receiverApk)
    outputDir = layout.buildDirectory.dir("generated/receiver/assets")
}

/** Fails the build when a release APK grows past the 5 MB budget. CI's `build` and release.yml both assemble release. */
abstract class CheckApkSize : DefaultTask() {
    @get:InputFiles abstract val apkDir: DirectoryProperty
    @get:Input abstract val maxBytes: Property<Long>

    @TaskAction fun check() {
        val apks = apkDir.get().asFile.listFiles { f -> f.extension == "apk" }.orEmpty()
        check(apks.isNotEmpty()) { "no APK in ${apkDir.get().asFile}" }
        for (apk in apks) {
            check(apk.length() <= maxBytes.get()) {
                "${apk.name} is ${apk.length()} bytes, over the ${maxBytes.get()}-byte budget"
            }
            logger.lifecycle("${apk.name}: ${apk.length()} of ${maxBytes.get()} bytes")
        }
    }
}

/**
 * Fails the build when the Play build's code names GitHub's API. The update check and the Projectivy download,
 * the only code that calls it, live in src/github; the debloat lists come from raw.githubusercontent.com.
 */
abstract class CheckNoGitHubApi : DefaultTask() {
    @get:InputFiles abstract val archives: ConfigurableFileCollection

    @TaskAction fun check() {
        val files = archives.asFileTree.files.filter { it.extension == "apk" || it.extension == "aab" }
        check(files.isNotEmpty()) { "no APK or AAB in ${archives.files}" }
        for (f in files) {
            ZipFile(f).use { zip ->
                for (e in zip.entries().asSequence().filter { it.name.endsWith(".dex") }) {
                    val dex = zip.getInputStream(e).use { it.readBytes() }.decodeToString()
                    check("api.github.com" !in dex) { "${f.name}: ${e.name} names api.github.com, which only the GitHub build may call" }
                }
            }
            logger.lifecycle("${f.name}: no api.github.com")
        }
    }
}

androidComponents {
    // The unit tests cover the GitHub build, which has every path; the Play build's differences are tested there
    // through the same seams (a pick-only LauncherPick, no Updates), and its code is checked by CheckNoGitHubApi.
    beforeVariants(selector().withFlavor("store" to "play")) { variant ->
        variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = false
    }
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(dexLabelHelper, DexLabelHelper::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(bundleChangelog, BundleChangelog::outputDir)
    }
    // Cast's receiver APK goes in the GitHub build only: Play wants no APK inside the app, so its Cast runs the helper.
    onVariants(selector().withFlavor("store" to "github")) { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleReceiver, BundleReceiver::outputDir)
    }
    onVariants(selector().withBuildType("release")) { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val sizeCheck = tasks.register<CheckApkSize>("check${name}ApkSize") {
            apkDir = variant.artifacts.get(SingleArtifact.APK)
            maxBytes = 5_000_000L
        }
        afterEvaluate { tasks.named("assemble$name") { finalizedBy(sizeCheck) } }
        if (variant.flavorName == "play") {
            val apkCheck = tasks.register<CheckNoGitHubApi>("check${name}ApkNoGitHubApi") {
                archives.from(variant.artifacts.get(SingleArtifact.APK))
            }
            val bundleCheck = tasks.register<CheckNoGitHubApi>("check${name}BundleNoGitHubApi") {
                archives.from(variant.artifacts.get(SingleArtifact.BUNDLE))
            }
            afterEvaluate {
                tasks.named("assemble$name") { finalizedBy(apkCheck) }
                tasks.named("bundle$name") { finalizedBy(bundleCheck) }
            }
        }
    }
}

configurations.configureEach {
    if (conscryptShimFlavors.any { name.startsWith(it) }) exclude(group = "org.lsposed.hiddenapibypass")
}

dependencies {
    implementation(project(":adb"))
    receiverApk(project(":receiver", "receiverApk"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.core)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
