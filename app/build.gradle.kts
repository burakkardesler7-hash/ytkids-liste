plugins {
    id("com.android.application")
}

// CI'daki çalıştırma numarası sürüm kodu olur; her yeni APK eskisinin üstüne kurulabilsin.
val calismaNo = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.ytkids.liste"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ytkids.liste"
        minSdk = 26
        targetSdk = 35
        versionCode = 100 + calismaNo
        versionName = "0.2.$calismaNo"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // CI'da sabit bir anahtar verilirse (secrets) onu kullan; yoksa debug anahtarı.
        create("sabit") {
            val ks = System.getenv("YTK_KEYSTORE")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                // Sır yapıştırılırken sona eklenen boşluk/satır sonu şifreyi bozmasın
                val sifre = System.getenv("YTK_KEYSTORE_PASS")?.trim()
                storePassword = sifre
                keyAlias = "ytkids"
                keyPassword = sifre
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
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/README.md", "META-INF/CHANGES", "META-INF/COPYRIGHT",
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")
    implementation("androidx.car.app:app:1.4.0")
    // Android Auto (telefondan yansıtma) için araç donanımı (hız) erişimi
    implementation("androidx.car.app:app-projected:1.4.0")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime:2.8.7")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    // NewPipeExtractor'ın kullandığı JSON kitaplığı, aynı sürüm (YtKaynak.siradakiOneriler doğrudan kullanır)
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
