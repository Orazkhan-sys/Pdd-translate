plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val storePath = providers.environmentVariable("PDD_SIGNING_STORE").orNull
android {
    namespace = "com.example.pddtranslator"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.pddtranslator"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "0.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (!storePath.isNullOrBlank()) create("distribution") {
            storeFile = file(storePath)
            storePassword = providers.environmentVariable("PDD_STORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("PDD_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("PDD_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".preview"; versionNameSuffix = "-preview" }
        release {
            if (!storePath.isNullOrBlank()) signingConfig = signingConfigs.getByName("distribution")
        }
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
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
