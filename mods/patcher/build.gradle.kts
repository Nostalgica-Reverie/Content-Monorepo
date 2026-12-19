plugins {
    id("net.fabricmc.fabric-loom") version "1.15-SNAPSHOT"
    kotlin("jvm") version "2.3.0"
}

version = "26.12"
group = "net.nostalgica"

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:26.1.2")
    implementation("net.fabricmc:fabric-loader:0.19.5")

    // Versions pinned by the Re-Console pack (Modrinth version ids).
    compileOnly("maven.modrinth:legacy4j:KVjeJj3s")
    compileOnly("maven.modrinth:factory-api:JFmQIKph")

    // The Kotlin runtime is provided at run time by Fabric Language Kotlin.
    compileOnly(kotlin("stdlib"))
}

kotlin { jvmToolchain(25) }

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}
