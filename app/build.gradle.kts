plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ytkids.liste"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ytkids.liste"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        // CI'da sabit bir anahtar verilirse (secrets) onu kullan; yoksa debug anahtarı.
        create("sabit") {
            val ks = System.getenv("YTK_KEYSTORE")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("YTK_KEYSTORE_PASS")
                keyAlias = "ytkids"
                keyPassword = System.getenv("YTK_KEYSTORE_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val sabit = signingConfigs.getByName("sabit")
            signingConfig = if (sabit.storeFile != null) sabit else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/videoAssets"))
}

// Depodaki videolar.json, internet yokken kullanılsın diye APK'ya gömülür.
val videoListesiniKopyala by tasks.registering(Copy::class) {
    from(rootProject.file("videolar.json"))
    into(layout.buildDirectory.dir("generated/videoAssets"))
}
tasks.named("preBuild") { dependsOn(videoListesiniKopyala) }

dependencies {
    implementation("androidx.car.app:app:1.4.0")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime:2.8.7")
}
