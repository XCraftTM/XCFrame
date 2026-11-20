# Manual test checklist

Updated each phase. Local test server: `testserver/` (Paper 26.3), deploy with `./gradlew :paper:deployTestServer`.

## Phase 0

- [x] Server starts with `XCFrame-Paper-<version>.jar`; log shows `XCFrame <version> enabled (protocol 1)`.
- [x] Client starts with `XCFrame-Fabric-<version>.jar` + Fabric API; log shows `XCFrame <version> loaded (protocol 1)`; mod list shows the icon (icon not checked visually in game yet).

## Later phases (fill in as they land)

- Modded client, vanilla client, both online at once
- Relog, server restart, world change
- Large GIF, broken URL
