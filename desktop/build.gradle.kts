// SPDX-License-Identifier: GPL-3.0-only

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.desktop)
}

/** The TV helper jar the phone app bundles: fast remote keys, app names and icons, the virtual gamepad. */
val tvHelper by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

// The Windows app: the phone app's screens over :adb.
dependencies {
    implementation(project(":adb"))
    tvHelper(project(":app", "labelHelper"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.desktop.material3)
    implementation(libs.compose.desktop.icons)
    implementation(libs.kotlinx.coroutines.swing)
    runtimeOnly(libs.conscrypt.openjdk.uber) // Kadb pairing on the JVM
}

tasks.processResources {
    from(tvHelper)
    // The phone app's own words, in every language it has.
    from(rootProject.file("app/src/main/res")) {
        include("values*/strings.xml")
        into("res")
    }
    // The phone's typeface (Apache-2.0), from Android Studio when it's there.
    from("${System.getenv("ProgramFiles")}/Android/Android Studio/plugins/design-tools/resources/layoutlib/data/fonts") {
        include("Roboto-Regular.ttf")
        into("fonts")
    }
}

compose.desktop {
    application {
        mainClass = "app.tellyscope.desktop.MainKt"
        jvmArgs += "--enable-native-access=ALL-UNNAMED" // XInput, for a controller plugged into the PC
        nativeDistributions {
            // Packaging needs a JDK with jpackage; Android Studio's bundled one has none. See package-windows.ps1.
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Tellyscope"
            packageVersion = "0.18.0" // the phone app's version
            description = "Look after your Android TV from your PC"
            vendor = "Tellyscope"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.instrument", "java.naming", "java.sql", "jdk.unsupported")
            windows {
                iconFile.set(project.file("icons/tellyscope.ico"))
                menu = true
                menuGroup = "Tellyscope"
                shortcut = true
                dirChooser = true
                perUserInstall = true // no administrator needed
                upgradeUuid = "e8108042-f9c2-4065-a096-b19e4cccf7e1" // one for every version, so a newer installer replaces the older
            }
        }
    }
}
