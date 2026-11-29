// Test-only DocumentsProvider APK, installed for device tests via androidTestUtil. It must be a
// separate app: the androidTest APK omits the Kotlin stdlib, so its components cannot run in their own process.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.modernsmbsync.testdocs"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.modernsmbsync.testdocs"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // Test fixture only: mirrors the app's targetSdk, needs an open control endpoint, has no launcher UI.
        disable += setOf("OldTargetApi", "ExportedContentProvider", "MissingApplicationIcon")
    }
}
