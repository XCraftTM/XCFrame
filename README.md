# XCFrame

Images and GIFs on any wall, without item frames. Players with the XCFrame Fabric mod see them in full resolution;
everyone else sees a map-quality version.

> Status: phase 0 (project setup). Nothing is usable in game yet. See [docs/PLAN.md](docs/PLAN.md) for the roadmap.

## What you need

| Side | Jar | Requires |
| --- | --- | --- |
| Server | `XCFrame-Paper-<version>.jar` | Paper 26.3, Java 25 |
| Client (optional) | `XCFrame-Fabric-<version>.jar` | Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API |

## Install

1. Drop `XCFrame-Paper-<version>.jar` into the server's `plugins/` folder and restart.
2. Optional, for HD: install the Fabric mod jar and Fabric API into `.minecraft/mods`.

More (commands, permissions, config, web upload port on Pterodactyl) follows as the features land.

## Building

```
./gradlew build
```

Jars end up in `paper/build/libs/` and `fabric/build/libs/`. `./gradlew :paper:deployTestServer` copies the plugin into
`testserver/plugins/`.

## Docs

- [docs/PLAN.md](docs/PLAN.md): build plan and milestones
- [docs/VERSIONS.md](docs/VERSIONS.md): verified dependency versions
- [docs/DECISIONS.md](docs/DECISIONS.md): design choices and why
- [docs/TESTING.md](docs/TESTING.md): manual test checklist

## License

All rights reserved. See [LICENSE](LICENSE).
