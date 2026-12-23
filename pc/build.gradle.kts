// Apolus para el PC: el mismo código que el móvil (comun/src y lo de internet de comun/red-personal) con las piezas
// propias del PC (pc/src): ventana, tu carpeta de Música, el reproductor (ffmpeg) y sus Ajustes.
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
    sourceSets["main"].kotlin.srcDirs("src/main/kotlin", "../comun/src", "../comun/red-personal")
    // la clave del servidor de amigos (no está en el repositorio: sin ella, los amigos salen apagados)
    sourceSets["main"].kotlin.srcDir(if (file("../comun/claves").exists()) "../comun/claves" else "../comun/claves-ejemplo")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.foundation)
    implementation(compose.animation)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("org.json:json:20240303")
    implementation("net.jthink:jaudiotagger:3.0.1")
    // la barra de título oscura de Windows 11 (DwmSetWindowAttribute)
    implementation("net.java.dev.jna:jna:5.15.0")
}

compose.desktop {
    application {
        mainClass = "com.nocheconfy.apolus.pc.MainKt"
        // ExplicitGCInvokesConcurrent: cuando alguien pide limpiar la memoria (System.gc(), p. ej. Java al quedarse sin
        // memoria directa para las imágenes) se hace sin parar la ventana (antes, un parón de ~40 ms al bajar)
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8", "-XX:+ExplicitGCInvokesConcurrent")
        nativeDistributions {
            // lo que va junto a Apolus.exe: el ayudante de la sesión multimedia de Windows (pc/sesion, ApolusSesion.exe)
            appResourcesRootDir.set(project.layout.projectDirectory.dir("recursos"))
            // lo que necesita de Java: el servidor local de internet (httpserver), NewPipe (dynalink, scripting), las
            // conexiones seguras (crypto.ec; crypto.mscapi: los certificados de Windows, ver RedDeWindows) y jaudiotagger (logging)
            modules("java.instrument", "java.net.http", "jdk.dynalink", "jdk.httpserver", "jdk.unsupported", "java.scripting", "jdk.crypto.mscapi",
                "java.logging", "java.naming", "jdk.crypto.ec", "java.sql")
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Apolus"
            packageVersion = "0.27.1"
            vendor = "Noche Confy"
            windows {
                iconFile.set(project.file("icono.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6b0f7f1e-5a1c-4d7e-9c55-0a9f3b2c7d41"
            }
        }
    }
}
