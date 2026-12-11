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
        versionCode = 10
        versionName = "0.5.1"
    }
    // A fixed key (from GitHub Secrets) lets a new build install over the old one.
    // Without secrets the build still works and uses a random debug key.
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
    testImplementation("junit:junit:4.13.2")
}
