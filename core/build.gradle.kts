import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":brouter"))
    testImplementation("junit:junit:4.13.2")
    // Disegna la mappa senza Android, per provare lo stile: la stessa versione che usa l'app.
    testImplementation("org.mapsforge:mapsforge-map-awt:0.25.0")
}

// L'app mostra anche la sua licenza e quella di BRouter: si prendono da dove stanno, senza farne una copia.
tasks.processResources {
    from("../LICENSE") {
        into("licenze")
        rename { "dohike.txt" }
    }
    from("../brouter/LICENSE") {
        into("licenze")
        rename { "brouter.txt" }
    }
}
