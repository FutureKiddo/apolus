import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// La clave de firma propia (key.properties, fuera de git). Sin ella, se firma con la de depuración.
val clave = Properties().apply {
    val f = rootProject.file("key.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.nocheconfy.apolus"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nocheconfy.apolus"
        minSdk = 29
        targetSdk = 36
        versionCode = 35
        versionName = "0.23.0"
    }

    // Dos versiones de la misma app:
    //  · personal: la tuya, con internet (buscar, escuchar y guardar de YouTube Music con NewPipe Extractor).
    //    Es la que se publica (código abierto, GPLv3, como NewPipe Extractor exige).
    //  · tienda: sin internet, solo con la música del móvil.
    flavorDimensions += "version"
    productFlavors {
        create("personal") {
            dimension = "version"
            buildConfigField("boolean", "INTERNET", "true")
            proguardFile("proguard-personal.pro")
        }
        create("tienda") {
            dimension = "version"
            buildConfigField("boolean", "INTERNET", "false")
        }
    }

    signingConfigs {
        create("propia") {
            if (!clave.isEmpty) {
                storeFile = file(clave.getProperty("storeFile"))
                storePassword = clave.getProperty("storePassword")
                keyAlias = clave.getProperty("keyAlias")
                keyPassword = clave.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (clave.isEmpty) "debug" else "propia")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // el código que comparten el móvil y el PC (comun/src) y lo de internet de la versión personal (también en el PC)
    sourceSets {
        getByName("main").java.srcDir("../comun/src")
        // la clave del servidor de amigos (no está en el repositorio: sin ella, los amigos salen apagados)
        getByName("main").java.srcDir(if (file("../comun/claves").exists()) "../comun/claves" else "../comun/claves-ejemplo")
        getByName("personal").java.srcDir("../comun/red-personal")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    val compose = "1.11.0-beta02"
    val media3 = "1.11.1"
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose-android:2.10.0")
    implementation("androidx.compose.ui:ui-android:$compose")
    implementation("androidx.compose.foundation:foundation-android:$compose")
    implementation("androidx.compose.animation:animation-android:$compose")
    implementation("androidx.compose.material3:material3-android:1.5.0-alpha17")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // el reproductor: ExoPlayer, la sesión (notificación, cascos, coche, Elysium la ve) y el control desde la interfaz
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    // el cristal esmerilado (desenfoque de lo que hay detrás), gratis y abierto
    implementation("dev.chrisbanes.haze:haze-android:1.6.10")
    // mirar de vez en cuando (con Apolus cerrado) si alguien te ha pedido amistad, para avisarte
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    // «Traer listas › Desde capturas»: leer el texto de tus capturas en el móvil (ML Kit de Google Play, gratis y sin
    // internet; el lector lo baja Google Play una vez, no va dentro de la app)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")
    // internet, solo en la versión personal: buscar y sacar el audio de YouTube Music (libre, GPL; no se publica)
    "personalImplementation"("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20180813")
}
