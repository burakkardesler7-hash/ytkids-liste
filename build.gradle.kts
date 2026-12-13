buildscript {
    dependencies {
        // AGP 9 Kotlin'i kendisi getirir; sürümünü burada sabitliyoruz (NewPipe Extractor Kotlin 2.5 ile derlenmiş).
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.2" apply false
}
