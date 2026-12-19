plugins {
    id("net.fabricmc.fabric-loom") version "1.15-SNAPSHOT"
}

version = "0.1"
group = "net.nostalgica"

repositories { mavenCentral() }

dependencies {
    minecraft("com.mojang:minecraft:26.1.2")
    implementation("net.fabricmc:fabric-loader:0.19.5")
}

java { toolchain.languageVersion = JavaLanguageVersion.of(25) }
