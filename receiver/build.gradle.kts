// SPDX-License-Identifier: GPL-3.0-only

import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
}

/**
 * The TV side of phone mirroring: a small app Tellyscope installs on the TV the first time you mirror.
 * Plain Java with no libraries, so it stays a few KB. The phone app bundles its release APK as an asset
 * (see `bundleReceiver` in :app), and installs or updates it from there over ADB.
 */
android {
    namespace = "app.tellyscope.mirror"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.tellyscope.mirror"
        // Old TVs too, like the helpers; MediaCodec and LocalServerSocket are both older than this.
        minSdk = 21
        targetSdk = 37
        // The phone reinstalls it whenever the TV's copy isn't this exact APK; raise it with every change anyway.
        versionCode = 2
        versionName = "2"
    }

    // The same release key as the phone app when CI has it. Without it the debug key signs, so a local
    // build still installs; the phone removes a copy signed by another key before installing its own.
    val keystore = providers.environmentVariable("RELEASE_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                val password = providers.environmentVariable("RELEASE_KEY_PASSWORD").get()
                storePassword = password
                keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").get()
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

/** The release APK's folder, for :app to bundle. */
val receiverApk by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        project.artifacts.add(receiverApk.name, variant.artifacts.get(SingleArtifact.APK))
    }
}
