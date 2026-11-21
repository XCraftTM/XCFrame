plugins {
    java
    id("com.gradleup.shadow")
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/") {
        content { includeGroup("com.github.retrooper") }
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:${property("paper_api_version")}")
    implementation(project(":common"))
    // Pure-Java WebP reader for ImageIO so WebP URLs and uploads decode out of the box.
    implementation("com.twelvemonkeys.imageio:imageio-webp:${property("twelvemonkeys_version")}")
    // Map fallback for vanilla clients. Installed as its own plugin; only the fallback package touches it.
    compileOnly("com.github.retrooper:packetevents-spigot:${property("packetevents_version")}")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("paper-plugin.yml") { expand(props) }
    // Favicon for the upload page (phase 5), exported from assets/icon.
    from(rootProject.file("assets/icon/xcframe-128.png")) {
        into("web")
        rename { "favicon.png" }
    }
}

tasks.jar {
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("XCFrame-Paper")
    archiveClassifier.set("")
    filesMatching("META-INF/services/**") {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
    mergeServiceFiles()
    exclude("META-INF/maven/**")
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}

tasks.register<Copy>("deployTestServer") {
    group = "xcframe"
    description = "Copies the plugin jar into testserver/plugins."
    from(tasks.shadowJar)
    into(rootProject.layout.projectDirectory.dir("testserver/plugins"))
}
