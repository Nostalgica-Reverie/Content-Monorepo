import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("dev.kikugie.loom-back-compat")
    kotlin("jvm")
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
group = "net.nostalgica"
base.archivesName = "patcher"

val javaVersion = sc.properties["java"]

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
    exclusiveContent {
        forRepository {
            ivy("https://github.com") {
                patternLayout { artifact("[organisation]/[module]/releases/download/[revision]/[classifier].[ext]") }
                metadataSources { artifact() }
            }
        }
        filter { includeGroup("omo50") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")

    modCompileOnly(sc.properties["deps.legacy4j"])
    sc.properties.getOrNull("deps.factory_api")?.let { modCompileOnly(it) }

    compileOnly(kotlin("stdlib"))
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(javaVersion)
        freeCompilerArgs.add("-Xjdk-release=$javaVersion")
    }
}

tasks.withType<JavaCompile>().configureEach { options.release = javaVersion.toInt() }

tasks.processResources {
    val properties = mapOf(
        "version" to project.version.toString(),
        "minecraft" to sc.current.version,
        "legacy4j" to sc.properties["deps.legacy4j_min"],
        "mixin_java" to minOf(javaVersion.toInt(), 21).toString(),
    )
    inputs.properties(properties)
    filesMatching(listOf("fabric.mod.json", "patcher.mixins.json")) { expand(properties) }
}
