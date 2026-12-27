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
}
