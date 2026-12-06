plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.paparazzi")   // screenshot tests: ./gradlew recordPaparazziDebug
}

android {
    namespace = "ua.pererva"
    compileSdk = 35

    defaultConfig {
        applicationId = "ua.pererva"
        minSdk = 23          // Android 6.0+ (java.time via core library desugaring)
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"
    }

    // Permanent release key (pererva-release.jks, alias "pererva"). It is NOT in the repo:
    // CI decodes it from the PERERVA_KEYSTORE_BASE64 secret; locally point PERERVA_KEYSTORE at the .jks.
    // Every update must be signed with this same key, or Android refuses to install it over the old app.
    // Without the key the build falls back to the (throwaway) debug key.
    val releaseKeystore = System.getenv("PERERVA_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("PERERVA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PERERVA_KEY_ALIAS") ?: "pererva"
                keyPassword = System.getenv("PERERVA_KEY_PASSWORD") ?: System.getenv("PERERVA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Reads the timetable PDF exported from nz.ua ("Нові знання")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
