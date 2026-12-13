pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NewPipe Extractor (YouTube verisini anahtarsız okumak için) yalnız JitPack'te
        maven(url = "https://jitpack.io")
    }
}
rootProject.name = "ytkids-liste"
include(":app")
