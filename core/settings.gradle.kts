// Serve a provare i calcoli da soli, senza scaricare la parte Android:
//   ./gradlew -p core test
// Nella costruzione completa vale il settings.gradle.kts principale.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
    plugins {
        // La stessa versione del build.gradle.kts principale.
        id("org.jetbrains.kotlin.jvm") version "2.3.20"
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "core"

// Il motore dei percorsi sta accanto a core.
include(":brouter")
project(":brouter").projectDir = file("../brouter")
