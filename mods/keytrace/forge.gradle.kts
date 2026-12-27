plugins {
    java
    id("net.minecraftforge.gradle") version "[7.0.29,8.0)"
    id("net.minecraftforge.renamer") version "1.0.14"
}

version = "0.1+1.12.2"
group = "net.nostalgica"

java.toolchain.languageVersion = JavaLanguageVersion.of(8)

minecraft {
    mappings("stable", "39-1.12")
}

repositories {
    minecraft.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
    mavenCentral()
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:1.12.2-14.23.5.2864"))
}

sourceSets.main {
    java.setSrcDirs(listOf("src/forge/java"))
    resources.setSrcDirs(listOf("src/forge/resources"))
}

renamer.mappings(minecraft.dependency.toSrg)
renamer.classes(tasks.jar) {
    archiveClassifier = "srg"
}

tasks.processResources {
    val properties = mapOf("version" to project.version.toString())
    inputs.properties(properties)
    filesMatching("mcmod.info") { expand(properties) }
}
