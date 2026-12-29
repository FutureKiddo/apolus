import java.io.File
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
        versionCode = 46
        versionName = "0.30.1"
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
                clave.getProperty("storeType")?.let { storeType = it }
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

// Rotación de la firma (APK Signature Scheme v3). Hasta la 0.30.0, Apolus se firmó con la clave de depuración de este
// PC; desde la 0.30.1 tiene clave propia. Para que se instale encima sin borrar nada, el APK release lleva las dos: la
// antigua (v2) y la propia (v3), con la cadena («lineage») en la que la antigua le pasa a la nueva sus datos instalados.
// Solo si key.properties trae lineageFile: sin ella (quien compila el código abierto) se firma con la de depuración.
fun firmaConRotacion(variante: String) = tasks.register("firmar${variante}ReleaseConRotacion") {
    val nombre = variante.replaceFirstChar { it.lowercase() }
    val apkRelease = layout.buildDirectory.file("outputs/apk/$nombre/release/app-$nombre-release.apk")

    doLast {
        val almacen = rootProject.file(checkNotNull(clave.getProperty("storeFile")))
        val cadena = File(checkNotNull(clave.getProperty("lineageFile")))
        val depuracion = File(System.getProperty("user.home"), ".android/debug.keystore")
        val apksigner = File(android.sdkDirectory, "build-tools/${android.buildToolsVersion}/lib/apksigner.jar")
        val java = File(System.getProperty("java.home"), if (File.separatorChar == '\\') "bin/java.exe" else "bin/java")
        val apk = apkRelease.get().asFile
        val rotado = File(apk.parentFile, "${apk.nameWithoutExtension}-rotado.apk")

        check(almacen.isFile) { "No se encuentra el almacén de la clave de Apolus: $almacen" }
        check(cadena.isFile) { "No se encuentra la cadena de rotación: $cadena" }
        check(depuracion.isFile) { "No se encuentra la clave antigua (la de depuración): $depuracion" }
        check(apksigner.isFile) { "No se encuentra apksigner: $apksigner" }
        check(apk.isFile) { "No se encuentra el APK release: $apk" }
        check(!rotado.exists() || rotado.delete()) { "No se pudo quitar el APK rotado de antes." }

        fun ejecutar(orden: List<String>, entorno: Map<String, String> = emptyMap()): Int {
            val proceso = ProcessBuilder(orden).directory(rootProject.projectDir).inheritIO()
            proceso.environment().putAll(entorno)
            return proceso.start().waitFor()
        }

        // las contraseñas van por variables de entorno, nunca en la línea de órdenes
        val firmar = listOf(
            java.absolutePath, "-jar", apksigner.absolutePath, "sign",
            "--ks", depuracion.absolutePath, "--ks-key-alias", "androiddebugkey",
            "--ks-pass", "pass:android", "--key-pass", "pass:android",
            "--next-signer",
            "--ks", almacen.absolutePath, "--ks-type", clave.getProperty("storeType") ?: "PKCS12",
            "--ks-key-alias", checkNotNull(clave.getProperty("keyAlias")),
            "--ks-pass", "env:APOLUS_STORE_PASS", "--key-pass", "env:APOLUS_KEY_PASS",
            "--lineage", cadena.absolutePath,
            "--rotation-min-sdk-version", "29",
            "--v4-signing-enabled", "false",
            "--out", rotado.absolutePath,
            apk.absolutePath,
        )
        val contrasenas = mapOf(
            "APOLUS_STORE_PASS" to checkNotNull(clave.getProperty("storePassword")),
            "APOLUS_KEY_PASS" to checkNotNull(clave.getProperty("keyPassword")),
        )
        check(ejecutar(firmar, contrasenas) == 0) { "apksigner no pudo firmar el APK con la rotación." }
        val comprobar = listOf(
            java.absolutePath, "-jar", apksigner.absolutePath, "verify", "--print-certs",
            "--min-sdk-version", "29", rotado.absolutePath,
        )
        check(ejecutar(comprobar) == 0) { "La firma con rotación no pasó la comprobación de apksigner." }
        rotado.copyTo(apk, overwrite = true)
        check(rotado.delete()) { "No se pudo quitar el APK rotado temporal." }
    }
}

if (!clave.isEmpty && clave.getProperty("lineageFile") != null) {
    val rotaciones = mapOf(
        "packagePersonalRelease" to firmaConRotacion("Personal"),
        "packageTiendaRelease" to firmaConRotacion("Tienda"),
    )
    tasks.configureEach { rotaciones[name]?.let { finalizedBy(it) } }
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
    // internet, solo en la versión personal: buscar y sacar el audio de YouTube Music (libre, GPL: por eso el código
    // de Apolus es abierto; la personal es la que se publica)
    "personalImplementation"("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20180813")
}
