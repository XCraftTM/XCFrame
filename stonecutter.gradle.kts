plugins {
    id("dev.kikugie.stonecutter")
    // Versions live in settings.gradle.kts; declared here so both plugins share one classloader.
    id("net.fabricmc.fabric-loom") apply false
    id("com.gradleup.shadow") apply false
}

stonecutter.active("26.3")

subprojects {
    group = "dev.xcrafttm"
    version = rootProject.property("mod_version") as String

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }
        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.release.set(25)
            // Deprecated API must not creep in: every use shows up as a warning.
            options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:removal"))
        }
        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }
}
