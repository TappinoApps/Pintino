import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ortic.pintino"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ortic.pintino"
        minSdk = 29
        targetSdk = 36
        versionCode = 11
        versionName = "1.10"
    }

    // A debug key kept in the repository, so that APKs built on any machine or in CI
    // carry the same signature and can be installed over each other.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // The upload key for Google Play. It is never committed: its location and passwords
        // come from keystore.properties in the project root (see keystore.properties.example)
        // or from the PINTINO_UPLOAD_* environment variables (for CI).
        val keystoreProps = Properties().apply {
            val f = rootProject.file("keystore.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        fun setting(key: String, env: String): String? =
            keystoreProps.getProperty(key) ?: System.getenv(env)
        val uploadStore = setting("storeFile", "PINTINO_UPLOAD_STORE_FILE")
        if (uploadStore != null) {
            create("upload") {
                storeFile = rootProject.file(uploadStore)
                storePassword = setting("storePassword", "PINTINO_UPLOAD_STORE_PASSWORD")
                keyAlias = setting("keyAlias", "PINTINO_UPLOAD_KEY_ALIAS")
                keyPassword = setting("keyPassword", "PINTINO_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
