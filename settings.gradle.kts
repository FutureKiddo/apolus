// Apolus: el reproductor de música del móvil (tu música del móvil y, en la versión personal, la de internet).
// Mismas versiones que Vaitor, Enfoque y Lucero (ya están en el PC).
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("com.android.application") version "9.1.0" apply false
    id("org.jetbrains.kotlin.android") version "2.4.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0" apply false
    // Apolus para el PC (pc/): Compose para escritorio, con el mismo código que el móvil (comun/)
    id("org.jetbrains.kotlin.jvm") version "2.4.0" apply false
    id("org.jetbrains.compose") version "1.11.1" apply false
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NewPipe Extractor (solo la versión personal: buscar y escuchar en internet)
        maven(url = "https://jitpack.io") {
            content { includeGroup("com.github.TeamNewPipe") }
        }
    }
}

rootProject.name = "Apolus"
include(":app")
include(":pc")
