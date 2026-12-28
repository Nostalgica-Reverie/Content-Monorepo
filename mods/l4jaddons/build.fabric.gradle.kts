plugins {
    id("net.fabricmc.fabric-loom") version "1.19.7"
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
group = "creepereater.l4jaddons"
base.archivesName = "l4jaddons-fabric"

val minecraft = sc.current.version
val java = sc.properties["java"].toInt()

repositories {
    mavenCentral()
    maven("https://maven.terraformersmc.com/")
    maven("https://raw.githubusercontent.com/Kyubion-Studios/Mod-Resources/main/maven/")
    maven("https://maven.isxander.dev/releases")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraft")
    implementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    implementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
    implementation("wily.legacy:legacy-fabric:$minecraft-${sc.properties["deps.legacy4j"]}")
    compileOnly("wily.factory_api:factory_api-fabric:$minecraft-${sc.properties["deps.factory_api"]}")
    listOf(
        "io.github.mightguy:symspell-lib:6.6.154",
        "com.sangupta:murmur:1.0.0",
        "org.apache.commons:commons-collections4:4.5.0",
    ).forEach { include(implementation(it)!!) }
    compileOnly("org.apache.commons:commons-lang3:3.11")
    compileOnly("org.slf4j:slf4j-api:1.7.25")
}

java {
    withSourcesJar()
    toolchain.languageVersion = JavaLanguageVersion.of(java)
}

tasks.withType<JavaCompile>().configureEach { options.release = java }

tasks.jar {
    from(rootProject.files("LICENSE", "LICENSE-selawik.txt", "LICENSE-symspell.txt", "THIRD_PARTY_NOTICES.md"))
}

tasks.processResources {
    val properties = mapOf(
        "version" to version.toString(),
        "minecraft_version" to minecraft,
        "fabric_loader_version" to sc.properties["deps.fabric_loader"],
        "fabric_api_version" to sc.properties["deps.fabric_api"],
        "factory_api_version" to sc.properties["deps.factory_api"],
        "legacy4j_version" to sc.properties["deps.legacy4j"],
    )
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
}
