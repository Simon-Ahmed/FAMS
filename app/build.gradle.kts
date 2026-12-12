import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val emulatorHost = localProps.getProperty("FAMS_EMULATOR_HOST")
    ?.takeIf { it.isNotBlank() } ?: "10.0.2.2"
val useEmulator = localProps.getProperty("FAMS_USE_EMULATOR")
    ?.trim()?.equals("true", ignoreCase = true) ?: false


android {
    namespace = "com.fams.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fams.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"$emulatorHost\"")
        buildConfigField("boolean", "USE_FIREBASE_EMULATOR", "$useEmulator")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck)
    debugImplementation(libs.firebase.appcheck.debug)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Coil for images
    implementation(libs.coil.compose)

    // Apache POI for Excel
    implementation(libs.apache.poi)

    // iTextG for PDF
    implementation(libs.itextg)

    // Google Code Scanner for QR attendance
    implementation(libs.play.services.code.scanner)

    // Cloudinary free-tier file storage
    implementation(libs.cloudinary.android)
    implementation(libs.fresco)

    debugImplementation(libs.androidx.ui.tooling)
}
