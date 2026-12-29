// === [БЛОК 1: ПЛАГИНЫ И АВТО-ВЕРСИЯ] ===
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
// === [КОНЕЦ БЛОКА 1] ===

// === [БЛОК 2: КОНФИГУРАЦИЯ ANDROID, ПОДПИСЬ И JAVA 17] ===
android {
    namespace = "com.yvs.tvlauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.yvs.tvlauncher"
        minSdk = 21
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        create("release") {
            storeFile = file("yvs-release.jks")
            storePassword = "yvs_password_2026"
            keyAlias = "yvs_key"
            keyPassword = "yvs_password_2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
// === [КОНЕЦ БЛОКА 2] ===

// === [БЛОК 3: БИБЛИОТЕКИ] ===
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.tvprovider:tvprovider:1.0.0")
}
// === [КОНЕЦ БЛОКА 3] ===

