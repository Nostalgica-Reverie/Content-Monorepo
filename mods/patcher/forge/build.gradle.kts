plugins {
    java
    id("net.minecraftforge.gradle") version "[7.0.29,8.0)"
    id("net.minecraftforge.renamer") version "1.0.14"
}

group = "net.nostalgica"
base.archivesName = "patcher"

java.toolchain.languageVersion = JavaLanguageVersion.of(8)

minecraft {
    mappings("stable", "39-1.12")
}

repositories {
    minecraft.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:1.12.2-14.23.5.2864"))
    compileOnly("maven.modrinth:legacy4j:sZ2BVvNI")
    compileOnly("maven.modrinth:mixinbooter:fnOYL1bW")
}

tasks.jar {
    manifest.attributes(
        "FMLCorePlugin" to "net.nostalgica.patcher.forge.core.PatcherCore",
        "FMLCorePluginContainsFMLMod" to true,
    )
}

renamer.mappings(minecraft.dependency.toSrg)
renamer.classes(tasks.jar) {
    archiveClassifier = "srg"
}

tasks.processResources {
    val properties = mapOf("version" to project.version.toString())
    inputs.properties(properties)
    filesMatching("mcmod.info") { expand(properties) }
    from(rootProject.file("src/main/resources/assets/patcher/icon.png"))
}
