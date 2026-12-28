plugins {
    id("com.android.application")
}

// Il numero lo assegna GitHub Actions ed è sempre più alto:
// così ogni APK si installa sopra il precedente e i dati restano.
val numeroBuild = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// La chiave e la sua password stanno solo nei segreti di GitHub, mai nel repository.
val chiave = System.getenv("ANDROID_KEYSTORE_FILE")?.let { file(it) }
val passwordChiave: String? = System.getenv("ANDROID_KEYSTORE_PASSWORD")

android {
    namespace = "com.jovaleo.dohike"
    compileSdk = 36

    defaultConfig {
        // Non cambiarlo mai: per Android diventerebbe un'altra app.
        applicationId = "com.jovaleo.dohike"
        minSdk = 33
        targetSdk = 36
        versionCode = numeroBuild
        versionName = "1.0.$numeroBuild"
    }

    signingConfigs {
        if (chiave?.exists() == true && !passwordChiave.isNullOrEmpty()) {
            create("dohike") {
                storeFile = chiave
                storePassword = passwordChiave
                keyAlias = System.getenv("ANDROID_KEYSTORE_ALIAS")
                keyPassword = passwordChiave
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("dohike")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Ogni libreria aggiunta qui va anche in Componente, con la sua licenza.
dependencies {
    implementation(project(":core"))

    // 0.25.0 è l'ultima versione su Maven Central: le successive escono solo su JitPack,
    // che non sempre le fornisce.
    val mapsforge = "0.25.0"
    implementation("org.mapsforge:mapsforge-core:$mapsforge")
    implementation("org.mapsforge:mapsforge-map:$mapsforge")
    implementation("org.mapsforge:mapsforge-map-reader:$mapsforge")
    implementation("org.mapsforge:mapsforge-themes:$mapsforge")
    implementation("org.mapsforge:mapsforge-map-android:$mapsforge")
    implementation("com.caverock:androidsvg:1.4")
}
