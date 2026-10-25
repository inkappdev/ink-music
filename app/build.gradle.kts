plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.ink.music"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.ink.music"
        minSdk = 31
        targetSdk = 37
        // the commit count: each release a higher number than the last
        versionCode = providers.exec { commandLine("git", "rev-list", "--count", "HEAD"); isIgnoreExitValue = true }
            .standardOutput.asText.get().trim().toIntOrNull() ?: 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true; buildConfig = true }

    // full: every source, YouTube Music too (GitHub releases, IzzyOnDroid, Obtainium); play: no
    // YouTube, the only build that may ever go near the Play Console
    flavorDimensions += "sources"
    productFlavors {
        create("full") { dimension = "sources"; buildConfigField("boolean", "YOUTUBE", "true") }
        create("play") { dimension = "sources"; buildConfigField("boolean", "YOUTUBE", "false") }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(bom)
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    // what's behind a bar, softly blurred (Chris Banes' Haze, Apache-2.0; RenderEffect on Android 12+)
    implementation("dev.chrisbanes.haze:haze:2.0.1")
    implementation("dev.chrisbanes.haze:haze-blur:2.0.1")
    // YouTube Music, the full build only (NewPipe's extractor, GPL-3.0): never in the play build
    "fullImplementation"("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
}
