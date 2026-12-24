plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val ciVersionCode: Int = (project.findProperty("capsaVersionCode") as? String)?.toIntOrNull() ?: 1
val ciVersionName: String = (project.findProperty("capsaVersionName") as? String)
    ?.takeIf { it.isNotBlank() }
    ?: "0.1.0"

val releaseKeystorePath: String? = System.getenv("CAPSA_KEYSTORE_PATH")
    ?: (project.findProperty("CAPSA_KEYSTORE_PATH") as? String)
val releaseKeystorePassword: String? = System.getenv("CAPSA_KEYSTORE_PASSWORD")
    ?: (project.findProperty("CAPSA_KEYSTORE_PASSWORD") as? String)
val releaseKeyAlias: String? = System.getenv("CAPSA_KEY_ALIAS")
    ?: (project.findProperty("CAPSA_KEY_ALIAS") as? String)
val releaseKeyPassword: String? = System.getenv("CAPSA_KEY_PASSWORD")
    ?: (project.findProperty("CAPSA_KEY_PASSWORD") as? String)
val hasReleaseSigning: Boolean = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseKeystorePath).isFile

android {
    namespace = "app.capsa"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.capsa"
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode
        versionName = ciVersionName
        manifestPlaceholders["appName"] = "Capsa"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            manifestPlaceholders["appName"] = "Capsa"
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            manifestPlaceholders["appName"] = "Capsa Staging"
            matchingFallbacks += listOf("release", "debug")
            // Use release signing key in CI; fall back to debug keystore locally if no release key is configured.
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appName"] = "Capsa Debug"
        }
    }

    // F-Droid reproducible builds compliance (SPEC Section 7)
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        jvmToolchain(17)
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Compressed: the comic unpacker is several megabytes for each processor type.
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":source:local"))
    implementation(project(":feature:library"))
    implementation(project(":feature:reader-book"))
    implementation(project(":feature:reader-image"))
    implementation(project(":feature:discover"))
    implementation(project(":feature:rankings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
