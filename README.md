# XCFrame

Place **HD images and animated GIFs** on any wall, floor, or ceiling in Minecraft — without item frames.

Players using the optional **XCFrame Fabric client mod** see frames rendered in native HD resolution with smooth or crisp pixel filtering. Vanilla players without the mod automatically see a packet-only map-quality fallback powered by PacketEvents and can still edit frames through Minecraft's native Paper Dialog UI.

## Features

- **Native HD rendering & animated GIFs** on any block face (walls, floors, ceilings) — supports **PNG, JPEG, GIF, BMP, and WebP**
- **Vanilla compatibility** via optional packet-only map fallback ([PacketEvents](https://github.com/retrooper/packetevents)) — no extra entities or item frames required
- **Per-frame pixel filtering** (`auto`, `sharp`, `smooth`) so pixel art stays crisp while photos stay smooth
- **In-game editors for everyone:**
  - **Fabric mod:** Live-preview editor (`Shift + Right-Click`) and upload screen (`U`)
  - **Vanilla clients:** Native Paper Dialog UI (`Shift + Right-Click` or `/xcf edit`)
- **Shared media library** with search, rename, delete, and wand-based area selection (`/xcf wand`)
- **Optional embedded web upload server** with single-use tokens and optional direct HTTP media delivery (`/media/<sha256>`) with automatic plugin-channel fallback
- **Permission-based limits** (per-group frame/size limits, independent of game mode) and built-in **English & German** localization

## Requirements

| Side | Jar | Supported Versions & Dependencies |
| --- | --- | --- |
| **Server** | `XCFrame-Paper-<version>.jar` | **Paper 26.3+** (single JAR for 26.3, 26.4 & newer), Java 25, optional [PacketEvents](https://github.com/retrooper/packetevents) 2.15+ (for vanilla map fallback) |
| **Client** *(optional)* | `XCFrame-Fabric-<version>+<mc>.jar` | **Minecraft 26.3 / 26.4 / 26.4.1**, Fabric Loader 0.20.1+, [Fabric API](https://modrinth.com/mod/fabric-api), optional [Mod Menu](https://modrinth.com/mod/modmenu) |

## Installation

### Server (Paper 26.3+)

1. Download `XCFrame-Paper-<version>.jar` from [Releases](https://github.com/XCraftTM/XCFrame/releases) and drop it into `plugins/`.
2. *(Optional, recommended)* Install **PacketEvents 2.15+** in `plugins/` so vanilla players see map-quality fallbacks. Without PacketEvents, XCFrame still runs in HD-only mode for modded clients.
3. Start the server once to generate `plugins/XCFrame/config.yml`, `messages_en.yml`, and `messages_de.yml`.
4. Apply config changes any time with `/xcf reload`.

### Client (Fabric 26.3 / 26.4 / 26.4.1 — optional for HD)

1. Install **Fabric Loader 0.20.1+** and **Fabric API** for your Minecraft version (`26.3`, `26.4`, or `26.4.1`).
2. Download the matching `XCFrame-Fabric-<version>+26.3.jar`, `XCFrame-Fabric-<version>+26.4.jar`, or `XCFrame-Fabric-<version>+26.4.1.jar` from [Releases](https://github.com/XCraftTM/XCFrame/releases) into `.minecraft/mods/`.
3. Press `U` (configurable under *Controls → XCFrame*) to open the upload screen, **Shift + Right-Click** any frame you can edit to open the live-preview editor, or use `/xcfclient config` / `/xcfclient status`.

## Commands

`/xcf` also has the aliases `/image` and `/img` (all subcommands and tab completions work under all three):

| Command | Description |
| --- | --- |
| `/xcf place <name\|hash\|url> [WxH]` | Place an image or GIF on the looked-at block face (or fill your wand selection) |
| `/xcf wand [clear]` | Get the selection wand (left-click corner 1, right-click corner 2, then `/xcf place <media>`) |
| `/xcf library [search <query> \| rename <old> <new> \| delete <name>]` | Browse and manage the shared media library |
| `/xcf upload` | Generate a single-use browser upload link (when `web.enabled: true`) |
| `/xcf edit` | Open the native Paper Dialog editor for the looked-at frame |
| `/xcf info` | Show dimensions, owner, uploader, source, and hash of the looked-at frame |
| `/xcf list [player]` | List placed frames with clickable teleport links |
| `/xcf resize <WxH>` | Resize the looked-at frame |
| `/xcf move <up\|down\|left\|right> [blocks]` | Move the looked-at frame along the wall |
| `/xcf rotate [0\|90\|180\|270]` | Rotate the looked-at frame |
| `/xcf fit <stretch\|fit\|fill>` | Change aspect-ratio fit mode |
| `/xcf filter <auto\|sharp\|smooth>` | Change per-frame texture filtering |
| `/xcf light <world\|bright>` | Switch between world lighting and full-bright |
| `/xcf set <media>` | Replace the image/GIF of the looked-at frame |
| `/xcf remove [radius <blocks>]` | Remove the looked-at frame (or all frames within a radius, admin) |
| `/xcf reload` | Reload config, messages, limits, fallback, and embedded web server |
| `/xcf debug <player>` | Inspect handshake state, registered channels, and visible frames |

## Permissions

Access is controlled purely by permissions (game mode does not matter):

- `xcframe.use` *(default: `true`)* — help, library, info, list
- `xcframe.place` *(default: `true`)* — place from library, wand
- `xcframe.place.url` *(default: `true`)* — place directly from URLs
- `xcframe.upload` *(default: `true`)* — upload via mod screen or web page
- `xcframe.edit.own` / `xcframe.remove.own` *(default: `true`)* — edit or remove your own frames
- `xcframe.edit.any` / `xcframe.remove.any` *(default: `op`)* — edit or remove any frame, `/xcf remove radius`
- `xcframe.admin` *(default: `op`)* — reload, library delete, list other players, debug, bypass limits
- `xcframe.limit.<group>` — apply per-group limits from `limits:` in `config.yml` (e.g. `xcframe.limit.vip`)

## Web Upload Page & Optional HTTP Media Serving

The embedded web server is **disabled by default** (`web.enabled: false`). To enable browser uploads (and optionally faster direct HTTP media downloads for modded clients):

1. Allocate an extra port on your host/panel (e.g. `8765` in Pterodactyl under **Network → Create Allocation**).
2. Configure `plugins/XCFrame/config.yml`:
   ```yaml
   web:
     enabled: true
     bind: 0.0.0.0
     port: 8765
     public-url: "http://play.example.com:8765"
     token-minutes: 10
     serve-media: true # optional: lets modded clients download media directly via /media/<sha256>
   ```
3. Run `/xcf reload`. If a player's firewall blocks the HTTP port, the mod automatically falls back to Minecraft plugin channels.

## Building

Requires **Java 25**. `:common` and `:paper` build as standard modules; `:fabric` uses [Stonecutter](https://stonecutter.kikugie.dev/) for multi-version Fabric builds (`26.3`, `26.4`, and `26.4.1`).

```bash
./gradlew build
```

Output JARs are written to:
- `paper/build/libs/XCFrame-Paper-<version>.jar`
- `fabric/build/libs/XCFrame-Fabric-<version>+26.3.jar`
- `fabric/build/libs/XCFrame-Fabric-<version>+26.4.jar`
- `fabric/build/libs/XCFrame-Fabric-<version>+26.4.1.jar`

`./gradlew :paper:deployTestServer` copies the Paper JAR into `testserver/plugins/`.

> **Windows note:** If the project path contains `&`, invoke the Gradle wrapper directly via Java (`java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain build`) or run `./gradlew build` in Git Bash.

## Documentation

- [docs/PLAN.md](docs/PLAN.md) — build plan, status, and milestones
- [docs/VERSIONS.md](docs/VERSIONS.md) — dependency versions and API notes
- [docs/DECISIONS.md](docs/DECISIONS.md) — architectural decisions
- [docs/TESTING.md](docs/TESTING.md) — manual test checklist

## License

All rights reserved. See [LICENSE](LICENSE).
