pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.kikugie.dev/releases")
        maven("https://maven.neoforged.net/releases")
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        versions("26.1.2-fabric" to "26.1.2").buildscript("build.fabric.gradle.kts")
        versions("1.21.1-neoforge" to "1.21.1").buildscript("build.neoforge.gradle.kts")
        vcsVersion = "26.1.2-fabric"
    }
}

rootProject.name = "l4jaddons"
