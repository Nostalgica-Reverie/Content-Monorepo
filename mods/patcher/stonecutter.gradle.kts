import groovy.json.JsonOutput

plugins {
    id("dev.kikugie.stonecutter")
    kotlin("jvm") version "2.3.0" apply false
}

stonecutter active "26.1.2"

val modVersion = stonecutter.properties["mod.version"]
project(":forge").version = "$modVersion+1.12.2"
val minecraftVersions = stonecutter.versions.map { it.version }
val versionJars = minecraftVersions.associateWith { "patcher-$modVersion+$it.jar" }

val bundleJar = tasks.register<Jar>("bundleJar") {
    group = "build"
    description = "Packs every version's jar into one that works on all of them."
    archiveBaseName = "patcher"
    archiveVersion = modVersion
    destinationDirectory = layout.buildDirectory.dir("libs")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    manifest.attributes(
        "FMLCorePlugin" to "net.nostalgica.patcher.forge.core.PatcherCore",
        "FMLCorePluginContainsFMLMod" to true,
    )

    val properties = mapOf(
        "version" to modVersion,
        "minecraft" to JsonOutput.toJson(minecraftVersions),
        "jars" to JsonOutput.toJson(versionJars.values.map { mapOf("file" to "META-INF/jars/$it") }),
    )
    inputs.properties(properties)
    from("src/bundle") { expand(properties) }
    from("src/main/resources/assets/patcher/icon.png")
    from("src/main/resources/META-INF/licenses") { into("META-INF/licenses") }
    dependsOn(":forge:assemble")
    from(zipTree("forge/build/libs/patcher-$modVersion+1.12.2-srg.jar")) { exclude("META-INF/**", "icon.png") }
    versionJars.forEach { (minecraft, jar) ->
        dependsOn(":$minecraft:assemble")
        from("versions/$minecraft/build/libs/$jar") { into("META-INF/jars") }
    }
}

tasks.register("assemble") { dependsOn(bundleJar) }
