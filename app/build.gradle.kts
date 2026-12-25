plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Penandatanganan tetap: keystore yang sama untuk semua build agar update
// bisa dipasang menimpa versi lama. Di CI, keystore + kata sandi datang dari
// GitHub Actions Secrets (MUSEHUB_KEYSTORE_B64 dll) dan ditulis ke file
// sementara di luar repo. Lokal: set env yang sama menunjuk keystore lokal.
// Keystore dan kata sandi TIDAK pernah masuk repo.
val signingKeystorePath = System.getenv("MUSEHUB_KEYSTORE_PATH")
val hasStableSigning = !signingKeystorePath.isNullOrBlank() &&
    file(signingKeystorePath).exists()

android {
    namespace = "id.lelampah.musehub"
    compileSdk = 34

    defaultConfig {
        // Paket baru berdampingan dengan versi lama (id.lelampah.musehub) agar
        // data/login lama tidak hilang dan tidak perlu uninstall. ID ini tetap
        // untuk semua update berikutnya.
        applicationId = "id.lelampah.musehub2"
        minSdk = 24
        targetSdk = 34
        versionCode = 8
        versionName = "1.7"
    }

    signingConfigs {
        if (hasStableSigning) {
            create("stable") {
                storeFile = file(signingKeystorePath!!)
                storePassword = System.getenv("MUSEHUB_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MUSEHUB_KEY_ALIAS")
                keyPassword = System.getenv("MUSEHUB_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (hasStableSigning) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasStableSigning) signingConfig = signingConfigs.getByName("stable")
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

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
