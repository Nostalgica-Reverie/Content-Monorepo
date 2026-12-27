pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.minecraftforge.net/")
    }
}
rootProject.name = "keytrace"

if (providers.gradleProperty("forge").isPresent) {
    rootProject.buildFileName = "forge.gradle.kts"
} else if (providers.gradleProperty("fabric").isPresent) {
    rootProject.buildFileName = "fabric.gradle.kts"
}
