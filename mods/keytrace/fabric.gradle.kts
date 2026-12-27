plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.15-SNAPSHOT"
}

val minecraftVersion = providers.gradleProperty("fabric").get()
val javaVersion = if (minecraftVersion == "1.16.5") 8 else 17

version = "0.1+$minecraftVersion"
group = "net.nostalgica"

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
}

sourceSets.main {
    java.setSrcDirs(listOf("src/fabric/java", "src/fabric-$minecraftVersion/java"))
    resources.setSrcDirs(listOf("src/fabric/resources"))
}

tasks.withType<JavaCompile>().configureEach { options.release = javaVersion }

tasks.processResources {
    val properties = mapOf("version" to project.version.toString(), "minecraft" to minecraftVersion)
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
}
