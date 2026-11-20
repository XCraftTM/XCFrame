# Decisions

One line per non-obvious choice and why.

- Java package `dev.xcrafttm.xcframe.<module>`, same scheme as the other XC plugins.
- Pure Paper plugin (`paper-plugin.yml` only), no Spigot `plugin.yml`.
- Loom 1.19.4 + Gradle 9.9.2 (latest stable) instead of Loom 1.18.4 used in FramedBlocks; Loom 1.19 needs Gradle ≥ 9.8.
- Fabric side uses `implementation` + `include(project(":common"))`: 26.x is unobfuscated, so there is no remapping and no `modImplementation`.
- Icon PNGs are exported once from `assets/icon/xcframe.svg` (with `rsvg-convert`) and committed; both modules copy `xcframe-128.png` in `processResources`, so the SVG stays the single source.
- SQLite: not shaded. Paper 26.3 bundles `sqlite-jdbc` 3.49.1.0 on the server classpath.
- PacketEvents (phase 4): use it, since 2.14.0 supports 26.3. Plan: depend on the PacketEvents plugin being installed rather than shading it, as PacketEvents recommends, so it is not injected twice next to other plugins. Revisit if installing it is a burden for the friends' servers.
- Dependencies are added in the phase that first uses them, so phase 0 jars load with nothing else installed.
