# Verified versions

Checked on 2026-11-20 against the live repositories, not from memory. Update this file whenever a version changes.

| What | Version | Where it was checked |
| --- | --- | --- |
| Minecraft | 26.3 (latest release; 26.4 is in snapshots) | meta.fabricmc.net `/v2/versions/game` |
| Java | 25 (toolchain and `release`) | 26.x requires Java 25; local JDK 25.0.1 |
| Gradle | 9.9.2 | services.gradle.org `/versions/current` |
| Paper server | 26.3 build 257 (STABLE, 2026-11-20) | fill.papermc.io `/v3/projects/paper/versions/26.3/builds/latest` |
| Paper API | `26.3.build.257-stable` | repo.papermc.io maven-metadata |
| Fabric Loader | 0.20.1 | meta.fabricmc.net `/v2/versions/loader` |
| Fabric API | 0.166.2+26.3 | maven.fabricmc.net maven-metadata |
| Fabric Loom | 1.19.4 (needs Gradle ≥ 9.8; plugin id `net.fabricmc.fabric-loom`, no remapping on 26.x) | maven.fabricmc.net, module metadata |
| Shadow | `com.gradleup.shadow` 9.6.1 | plugins.gradle.org |
| PacketEvents | 2.14.0 (release notes: "Add support for 26.3") | GitHub releases retrooper/packetevents, repo.codemc.io |
| SQLite JDBC | 3.49.1.0, bundled in the Paper 26.3 server jar (`META-INF/libraries/org/xerial/sqlite-jdbc`) | Paper 26.3-257 jar listing |
| Mod Menu | 21.0.1 for 26.3 (optional, not used yet) | Modrinth API |
| JUnit | 5.13.4 | same as the other XC projects |
| GitHub Actions | checkout v7, setup-java v6, gradle/actions v6, upload-artifact v7 | GitHub releases |

## Still to verify in later phases

- Custom payload size limits on 26.3 (server→client and client→server), before picking chunk sizes (phase 1/2).
- Fabric API networking: current payload registration API for 26.3 (phase 1).
- Fabric API world rendering event for 26.3 and Sodium/Iris compatibility (phase 2).
