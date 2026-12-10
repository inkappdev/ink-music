// What the phone, the computer and the computer share that isn't YouTube's: plain Kotlin, no Android. Multiplatform since
// 2026-11-07: what's the same everywhere in commonMain, what leans on Java in jvmMain (the phone's and the
// computer's, exactly as before). Each app hands it a folder for its files.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    // the phone's bytecode level, so its Kotlin can take this in
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
    jvmToolchain(21)
    sourceSets {
        commonMain.dependencies {
            // dates and times everywhere (java.time is the JVM's only)
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
            // coroutines (the phone's is 1.9, the computer's Compose brings its own: the newest of them is used)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
        }
        jvmMain.dependencies {
            // Android has its own org.json; the desktop brings one
            compileOnly("org.json:json:20240303")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.json:json:20240303")
        }
    }
}

java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
