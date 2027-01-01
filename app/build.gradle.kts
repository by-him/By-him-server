plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

val releaseStorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val releaseVersionCode = providers.gradleProperty("releaseVersionCode").orElse("25").get().toInt()
val releaseVersionName = providers.gradleProperty("releaseVersionName").orElse("0.25").get()

// -PhimDev builds "HIM DEV": a separate app that installs next to the students' app.
val himDev = providers.gradleProperty("himDev").isPresent

android {
    namespace = "com.byhim.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.byhim.app"
        minSdk = 26
        targetSdk = 34
        versionCode = releaseVersionCode
        versionName = releaseVersionName
        if (himDev) applicationIdSuffix = ".dev"
        manifestPlaceholders["appLabel"] = if (himDev) "HIM DEV" else "BY HIM"
        buildConfigField("boolean", "HIM_DEV", himDev.toString())
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        if (!releaseStorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseStorePath)
                storeType = "pkcs12"
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = true
            isMinifyEnabled = false
        }
        getByName("release") {
            isMinifyEnabled = false
            if (!releaseStorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Fail closed: never produce an accidentally unsigned or debug-signed release APK.
gradle.taskGraph.whenReady {
    val isReleaseBuild = allTasks.any { it.name.contains("Release", ignoreCase = true) && it.name.startsWith("assemble") }
    if (isReleaseBuild && (releaseStorePath.isNullOrBlank() || releaseStorePassword.isNullOrBlank() ||
            releaseKeyAlias.isNullOrBlank() || releaseKeyPassword.isNullOrBlank())) {
        throw GradleException("Release signing secrets are missing. Configure the four ANDROID_* environment variables.")
    }
}

dependencies {
    implementation("androidx.core:core:1.12.0")
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}

apply(from = "icon.gradle.kts")
