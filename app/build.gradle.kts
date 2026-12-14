plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.pddtranslator"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.pddtranslator"
        minSdk = 26
        targetSdk = 36
        // CI uses its monotonically increasing GitHub Actions run number.
        // Local builds retain a fixed development value; a signed update must
        // always have a higher versionCode than the installed build.
        versionCode = System.getenv("PDD_VERSION_CODE")?.toIntOrNull()
            ?.takeIf { it > 10 } ?: 10
        versionName = System.getenv("PDD_VERSION_NAME")?.takeIf { it.isNotBlank() }
            ?: "0.5.1"
    }
    // Persistent test key is supplied via GitHub Secrets to trusted branches
    // only. PR/fix builds use Android's ephemeral runner debug key; those APKs
    // are deliberately labelled reinstall-required in the workflow.
    signingConfigs {
        create("fixed") {
            val path = System.getenv("KEYSTORE_PATH")
            if (!path.isNullOrEmpty()) {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "pdd"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (!System.getenv("KEYSTORE_PATH").isNullOrEmpty()) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.mlkit:translate:17.0.3")
    // Bundled Chinese OCR: only enabled for opt-in search-result commerce badges.
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    testImplementation("junit:junit:4.13.2")
}
