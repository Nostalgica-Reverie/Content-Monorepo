import groovy.json.JsonOutput
import groovy.json.JsonSlurper

plugins {
    id("net.neoforged.moddev") version "2.0.152"
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
group = "creepereater.l4jaddons"
base.archivesName = "l4jaddons-neoforge"

val java = sc.properties["java"].toInt()

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

neoForge {
    version = sc.properties["deps.neoforge"]
    mods.create("l4jaddons") { sourceSet(sourceSets.main.get()) }
}

dependencies {
    compileOnly(sc.properties["deps.legacy4j"])
    compileOnly(sc.properties["deps.factory_api"])
    listOf(
        "io.github.mightguy:symspell-lib:6.6.154",
        "com.sangupta:murmur:1.0.0",
        "org.apache.commons:commons-collections4:4.5.0",
    ).forEach { jarJar(implementation(it)!!) }
}

java { toolchain.languageVersion = JavaLanguageVersion.of(java) }

tasks.withType<JavaCompile>().configureEach {
    options.release = java
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000"))
}

// These hook code that only exists on newer versions. src/neoforge has the 1.21.1 counterparts.
val newerMixins = listOf(
    "addonoptions.OptionsPresetMixin",
    "ps3trophy.ToastInstanceMixin",
    "startermap.PrepareSpawnTaskMixin",
    "tu1sky.AtmosphericFogEnvironmentMixin",
    "tu1sky.CloudRendererMixin",
    "tu1sky.EnvironmentAttributeProbeMixin",
    "tu1sky.FogRendererMixin",
    "tu1sky.LevelRendererMixin",
    "tu1sky.SkyRendererMixin",
    "vitascale.",
    "xboxachievement.ToastInstanceMixin",
)
sourceSets.main {
    java.srcDir(rootProject.file("src/neoforge/java"))
    java.exclude("creepereater/l4jaddons/fabric/**", "**/vitascale/**")
    java.exclude(newerMixins.filterNot { it.endsWith(".") }.map { "**/mixin/${it.replace('.', '/')}.java" })
    resources.srcDir(rootProject.file("src/neoforge/resources"))
}

tasks.jar {
    from(rootProject.files("LICENSE", "LICENSE-selawik.txt", "LICENSE-symspell.txt", "THIRD_PARTY_NOTICES.md"))
}

tasks.processResources {
    val properties = mapOf(
        "version" to version.toString(),
        "minecraft" to sc.current.version,
        "legacy4j" to sc.properties["deps.legacy4j_min"],
        "factory_api" to sc.properties["deps.factory_api_min"],
    )
    inputs.properties(properties)
    filesMatching("META-INF/neoforge.mods.toml") { expand(properties) }
    exclude("fabric.mod.json", "assets/minecraft/items/**")
    doLast {
        listOf("l4jaddons.mixins.json", "l4jaddons.client.mixins.json").map(destinationDir::resolve).forEach { file ->
            val config = JsonSlurper().parse(file) as MutableMap<String, Any>
            config["compatibilityLevel"] = "JAVA_$java"
            listOf("mixins", "client").filter(config::containsKey).forEach { side ->
                config[side] = (config[side] as List<String>).filterNot { mixin -> newerMixins.any(mixin::startsWith) }
            }
            file.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(config)))
        }
    }
}
