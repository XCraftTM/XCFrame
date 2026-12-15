plugins {
    id("net.fabricmc.fabric-loom")
    id("dev.kikugie.stonecutter")
}

val mcVersion = stonecutter.current.version
val modVersion = rootProject.property("mod_version").toString()

version = "$modVersion+$mcVersion"

base {
    archivesName.set("XCFrame-Fabric")
}

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    // 26.x ships unobfuscated with Mojang names: no mappings line, plain implementation instead of modImplementation.
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")

    implementation(project(":common"))
    include(project(":common"))

    // Optional: config button in Mod Menu. Only the entrypoint class touches it.
    compileOnly("maven.modrinth:modmenu:${property("modmenu_version")}")
}

loom {
    runs {
        named("client") {
            runDir = "../../../run/client/$mcVersion"
        }
        named("server") {
            ideConfigGenerated(false)
        }
    }
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft_version" to project.property("minecraft_version").toString(),
        "loader_version" to project.property("loader_version").toString(),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
    from(rootProject.file("assets/icon/xcframe-128.png")) {
        into("assets/xcframe")
        rename { "icon.png" }
    }
}

val copyToModuleLibs = tasks.register<Copy>("copyToModuleLibs") {
    from(tasks.jar)
    into(parent!!.layout.buildDirectory.dir("libs"))
}

tasks.assemble {
    dependsOn(copyToModuleLibs)
}
