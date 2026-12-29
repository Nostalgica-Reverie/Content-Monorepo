import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import com.gtnewhorizons.retrofuturagradle.mcp.JSTTransformerTask
import com.gtnewhorizons.retrofuturagradle.modutils.ModUtils
import org.embeddedt.embeddium.gradle.build.conventions.ShadowHelper
import org.embeddedt.embeddium.gradle.mdg.remapper.ReobfuscateCodeAndMixinsTask

plugins {
    id("com.gtnewhorizons.retrofuturagradle")
    id("com.gradleup.shadow")
    id("embeddium-mdg-remapper")
}

group = "org.embeddedt"
version = rootProject.version

java {
    withSourcesJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(8))
    }
}

base.archivesName = "reveritas-forge-mc1.12.2"

val modCompileOnly = configurations.create("modCompileOnly")
configurations.compileOnly.get().extendsFrom(modCompileOnly)
val modRuntimeOnly = configurations.create("modRuntimeOnly")
configurations.runtimeOnly.get().extendsFrom(modRuntimeOnly)

val celeritasLwjglVersion = "3.3.3"

minecraft {
    mcVersion.set("1.12.2")
}

repositories {
    exclusiveContent {
        forRepository { maven("https://maven.cleanroommc.com") }
        filter {
            includeGroup("zone.rong")
        }
    }
    exclusiveContent {
        forRepository {
            maven {
                url = uri("https://cursemaven.com")
            }
        }
        filter {
            includeGroup("curse.maven")
        }
    }
    exclusiveContent {
        forRepository {
            maven {
                name = "Modrinth"
                url = uri("https://api.modrinth.com/maven")
            }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
    exclusiveContent {
        forRepository { maven("https://nexus.gtnewhorizons.com/repository/public/") }
        filter {
            includeGroupAndSubgroups("com.gtnewhorizons")
            includeGroup("com.github.GTNewHorizons")
        }
    }
    exclusiveContent {
        forRepository { maven("https://maven.taumc.org/releases") }
        filter {
            includeGroupAndSubgroups("org.taumc")
        }
    }
    mavenCentral()
}

val forgePatchDeps = configurations.create("forgePatchDeps") {
    isCanBeResolved = true
    isCanBeConsumed = false
}

val vulkanRenderer = configurations.create("vulkanRenderer") {
    isCanBeConsumed = false
}

configurations {
    named("shadow") {
        attributes {
            attribute(ModUtils.DEOBFUSCATOR_TRANSFORMED, true)
        }
    }
}

// RFG swaps in arm64 LWJGL 2 and jinput natives on Apple Silicon, but not these, which only ship x86 natives in the
// versions Minecraft pins. The replacements are the ones Prism Launcher uses. Upstream java-objc-bridge 1.1 is
// universal but built for Java 11, so this is MinecraftMachina's Java 8 build of it.
if (System.getProperty("os.name").startsWith("Mac") && System.getProperty("os.arch") == "aarch64") {
    repositories {
        exclusiveContent {
            forRepository {
                ivy {
                    name = "java-objc-bridge-mmachina"
                    url = uri("https://github.com/MinecraftMachina/Java-Objective-C-Bridge/releases/download/")
                    patternLayout { artifact("[revision]/[module]-1.1.[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeVersion("ca.weblite", "java-objc-bridge", "1.1.0-mmachina.1") }
        }
    }

    configurations.all {
        resolutionStrategy.dependencySubstitution {
            substitute(module("net.java.dev.jna:jna")).using(module("net.java.dev.jna:jna:5.13.0"))
                .because("JNA 4.4.0 has no darwin-aarch64 native")
            substitute(module("ca.weblite:java-objc-bridge")).using(module("ca.weblite:java-objc-bridge:1.1.0-mmachina.1"))
                .because("java-objc-bridge 1.0.0 has no arm64 native")
        }
    }
}

dependencies {
    val lombokVersion = rootProject.findProperty("lombok_version").toString()
    compileOnly("org.projectlombok:lombok:${lombokVersion}")
    annotationProcessor("org.projectlombok:lombok:${lombokVersion}")

    val jabelVersion = rootProject.findProperty("jabel_version").toString()

    annotationProcessor("com.github.GTNewHorizons:jabel-javac-plugin:${jabelVersion}")
    compileOnly("com.github.GTNewHorizons:jabel-javac-plugin:${jabelVersion}")

    implementation(project(":common", configuration = "downgraded")) {
        isTransitive = false
    }
    shadow(project(":common", configuration = "downgraded")) {
        isTransitive = false
    }
    vulkanRenderer(project(":vulkan", configuration = "bundled"))
    "shadow"("org.joml:joml:1.10.5")
    implementation("org.joml:joml:1.10.5")
    implementation("zone.rong:mixinbooter:10.5")
    compileOnly("com.gtnewhorizons.retrofuturabootstrap:RetroFuturaBootstrap:1.0.11") {
        exclude(group = "org.apache.logging.log4j")
    }
    "modRuntimeOnly"("curse.maven:ae2-223794:2747063")
    modCompileOnly("maven.modrinth:fluidlogged-api:3.0.6")
}

tasks.named<JavaCompile>("compileJava") {
    sourceCompatibility = "21"
    options.release = 8

    javaCompiler = javaToolchains.compilerFor {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

// Under another licence than Celeritas, so these are in the vulkan and subsystems folders. See their READMEs.
val tweaks = sourceSets.create("tweaks") {
    java.setSrcDirs(listOf("../vulkan/src/tweaks/java"))
    resources.setSrcDirs(listOf("../vulkan/src/tweaks/resources"))
    compileClasspath += sourceSets.main.get().compileClasspath.filter { !it.name.startsWith("jabel") }
}

val subsystems = sourceSets.create("subsystems") {
    java.setSrcDirs(listOf("../subsystems/src/main/java"))
    resources.setSrcDirs(listOf("../subsystems/src/main/resources"))
    compileClasspath += sourceSets.main.get().compileClasspath.filter { !it.name.startsWith("jabel") } + sourceSets.main.get().output
}

tasks.named("reobfJar").configure {
    enabled = false
}

tasks.register<ReobfuscateCodeAndMixinsTask>("celeritasRemapJar") {
    tsrgMappings = mcpTasks.srgFile("mcp-srg.srg")
    deobfMinecraftJar = mcpTasks.taskPackagePatchedMc.flatMap { it.archiveFile }
    classpath = sourceSets.main.get().compileClasspath
    archiveBaseName.set(base.archivesName)
    archiveClassifier.set("reobf")
    input = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    dependsOn(mcpTasks.taskGenerateForgeSrgMappings)
}

ShadowHelper.createShadowRemapJar(project, "celeritasRemapJar")

tasks.named<JSTTransformerTask>("applyJST") {
    accessTransformerFiles.from("src/main/resources/META-INF/celeritas_at.cfg")
}

tasks.named<Jar>("jar") {
    from(tweaks.output)
    from(subsystems.output)
    manifest {
        attributes["FMLAT"] = "celeritas_at.cfg"
        attributes["FMLCorePlugin"] = "org.taumc.celeritas.core.CeleritasLoadingPlugin"
        attributes["FMLCorePluginContainsFMLMod"] = "true"
        attributes["ForceLoadAsMod"] = "true"
    }
}

tasks.register("packageJar", Copy::class) {
    from(tasks.named<ShadowJar>("shadowRemapJar").get().archiveFile)
    into("${rootProject.layout.buildDirectory.get()}/libs/${project.version}")
    dependsOn(tasks.named("shadowRemapJar"))
}

tasks.processResources.configure {
    inputs.property("version", version)
    from(vulkanRenderer) { into("vulkan") }
    from("../vulkan/LICENSE.md") {
        into("licenses")
        rename { "vulkan.md" }
    }
    from("../subsystems/LICENSE.md") {
        into("licenses")
        rename { "subsystems.md" }
    }

    filesMatching("mcmod.info") {
        expand(mapOf("version" to inputs.properties["version"]))
    }
}
