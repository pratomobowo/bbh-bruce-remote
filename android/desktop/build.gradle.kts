import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    // :core compiles org.json as compileOnly (Android provides it); on desktop we ship it ourselves.
    implementation("org.json:json:20240303")
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.fazecast:jSerialComm:2.11.0")
}

compose.desktop {
    application {
        mainClass = "com.bruceremote.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb)
            packageName = "BruceRemote"
            packageVersion = "1.0.0"
            windows {
                menuGroup = "Bruce Remote"
                // A stable UUID keeps upgrades replacing the same install instead of stacking.
                upgradeUuid = "9b7c1e2a-4d3f-4a6b-8c1d-2e5f7a9b0c13"
            }
        }
    }
}
