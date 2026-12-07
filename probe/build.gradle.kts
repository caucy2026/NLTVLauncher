plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

/**
 * Diagnostic-only app that pretends to be a whitelisted player, so we can observe what another
 * launcher does with its media session. Not shipped, not part of the launcher.
 */
android {
    namespace = "com.lakefront.probe"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.netflix.ninja"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "probe"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
        resValues = false
    }

    lint {
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
