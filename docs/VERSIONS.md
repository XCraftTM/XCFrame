# Verified versions

Checked on 2026-11-20 against the live repositories and decompiled 26.3 bytecode, not from memory. Update this file whenever a version changes.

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
| PacketEvents | 2.14.0 (soft dependency, `join-classpath: true`; release notes: "Add support for 26.3") | GitHub releases retrooper/packetevents, repo.codemc.io |
| TwelveMonkeys WebP | `com.twelvemonkeys.imageio:imageio-webp` 3.15.3 (pure Java, shaded into `paper`) | Maven Central |
| SQLite JDBC | 3.49.1.0, bundled in the Paper 26.3 server jar (`META-INF/libraries/org/xerial/sqlite-jdbc`) | Paper 26.3-257 jar listing |
| Mod Menu | 21.0.1 for 26.3 (`compileOnly`, optional config button) | Modrinth API |
| JUnit | 5.13.4 | same as the other XC projects |
| GitHub Actions | checkout v7, setup-java v6, gradle/actions v6, upload-artifact v7 | GitHub releases |

## Verified 26.3 API & protocol facts

- **Custom payload limits** (verified in 26.3 bytecode): `ClientboundCustomPayloadPacket` allows **1 048 576 bytes** (1 MiB); `ServerboundCustomPayloadPacket` allows **32 767 bytes**. Chunk sizes live in `XCFrameConstants` (`64 KiB` clientbound, `24 KiB` serverbound).
- **Fabric networking (`fabric-networking-api-v1` 6.4.1)**: `PayloadTypeRegistry.clientboundPlay()` / `serverboundPlay()` + `ClientPlayNetworking.registerGlobalReceiver(...)`. Note: `ClientPlayNetworkAddon.onServerReady()` fires `ClientPlayConnectionEvents.JOIN` *before* sending `minecraft:register`, so clients must wait until after `onServerReady()` before sending `hello` (and the server also handles `PlayerRegisterChannelEvent` if `hello` arrives early).
- **Fabric rendering (`fabric-rendering-v1` 27.3.1)**: `LevelRenderEvents.COLLECT_SUBMITS` with `context.submitNodeCollector().submitCustomGeometry(...)` and `RenderTypes.entityCutout` / `RenderTypes.entityTranslucent` + RenderPearl `GpuDevice` / `MediaTexture` with full mipmap chains.
- **Minecraft 26.3 GUI & windowing**: Screens override `extractRenderState` / `extractBackground` with `GuiGraphicsExtractor`, open via `minecraft.gui.setScreen(...)`, and use LWJGL SDL3 (`SDLDialog.SDL_ShowOpenFileDialog`) for the native file picker because 26.3 runs on SDL3 and ships no tinyfd.
- **ItemFrame synched entity data (26.3)**: `Entity` uses indices 0–7, `HangingEntity.DATA_DIRECTION` is 8, `ItemFrame.DATA_ITEM` is **9**, `ItemFrame.DATA_ROTATION` is **10**.
