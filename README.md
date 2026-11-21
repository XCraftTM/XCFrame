# XCFrame

Images and GIFs on any wall, floor, or ceiling — without item frames. Players with the XCFrame Fabric mod see them in native HD resolution; players without the mod see a packet-only map-quality fallback.

## What you need

| Side | Jar | Requires |
| --- | --- | --- |
| Server | `XCFrame-Paper-<version>.jar` | Paper 26.3, Java 25, optional [PacketEvents](https://github.com/retrooper/packetevents) 2.14+ (for vanilla map fallback) |
| Client (optional) | `XCFrame-Fabric-<version>.jar` | Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API, optional Mod Menu (for config screen button) |

## Install

### Server (Paper 26.3)

1. Drop `XCFrame-Paper-<version>.jar` into `plugins/`.
2. For vanilla players (map-quality fallback), also install `packetevents-spigot-2.14.0+.jar` in `plugins/`. Without PacketEvents, XCFrame still runs in HD-only mode for modded players.
3. Start the server once to generate `plugins/XCFrame/config.yml`, `messages_en.yml`, and `messages_de.yml`.
4. Reload changes any time with `/xcf reload`.

### Client (Fabric 26.3, optional for HD)

1. Install Fabric Loader 0.20.1+ and Fabric API for Minecraft 26.3.
2. Drop `XCFrame-Fabric-<version>.jar` into `.minecraft/mods/`.
3. Press `U` (configurable in Controls → XCFrame) to open the upload screen, **Shift + Right-Click** any frame you may edit to open the centered live-preview editor, or run `/xcfclient config` / `/xcfclient status`. Vanilla players can also **Shift + Right-Click** a frame (or run `/xcf edit`) to edit it through Minecraft's native Paper Dialog UI.

## Commands

`/xcf` has the aliases `/image` and `/img` (all subcommands and tab completions work under all three):

- `/xcf place <name|hash|url> [WxH]` — place an image or GIF on the block face you look at (or fill your wand selection). Supports PNG, JPEG, GIF, BMP, and WebP.
- `/xcf wand [clear]` — get the selection wand (left-click corner 1, right-click corner 2 with an aqua particle outline, then `/xcf place <media>`).
- `/xcf library [search <query> | rename <old> <new> | delete <name>]` — browse and manage the shared media library.
- `/xcf upload` — generate a single-use browser upload link (when `web.enabled: true`).
- `/xcf info` — show dimensions, owner, uploader, source URL/filename, and hash of the looked-at frame.
- `/xcf list [player]` — list placed frames with clickable teleport links.
- `/xcf edit` — open the native Paper Dialog editor for the looked-at frame (vanilla players can also Shift + Right-Click a frame).
- `/xcf resize <WxH>`, `/xcf move <up|down|left|right> [blocks]`, `/xcf rotate [0|90|180|270]`, `/xcf fit <stretch|fit|fill>`, `/xcf light <world|bright>`, `/xcf set <media>` — edit the looked-at frame via commands.
- `/xcf remove [radius <blocks>]` — remove the looked-at frame (or all frames in a radius, admin).
- `/xcf reload` — reload `config.yml`, messages, limits, fallback, and web server.
- `/xcf debug <player>` — show handshake state, registered channels, and visible frame count for troubleshooting.

## Permissions

Game mode never matters (survival, creative, and adventure behave identically); access is controlled purely by permissions:

- `xcframe.use` (default: true) — help, library, info, list
- `xcframe.place` (default: true) — place from library, wand
- `xcframe.place.url` (default: true) — place directly from URLs
- `xcframe.upload` (default: true) — upload via mod screen or web page
- `xcframe.edit.own` / `xcframe.remove.own` (default: true) — edit or remove your own frames
- `xcframe.edit.any` / `xcframe.remove.any` (default: op) — edit or remove any frame, `/xcf remove radius`
- `xcframe.admin` (default: op) — reload, library delete, list other players, debug, bypass all limits
- `xcframe.limit.<group>` — use per-group limits defined under `limits:` in `config.yml` (e.g. `xcframe.limit.vip`)

## Web upload page & optional HTTP media serving (Pterodactyl)

The embedded web server is **off by default** (`web.enabled: false`). To enable browser uploads for vanilla players (and optionally fast HTTP media downloads for modded clients):

1. On Pterodactyl (or similar game panels), allocate an extra port (e.g. `8765`) for your server in **Network → Create Allocation**.
2. In `plugins/XCFrame/config.yml`:
   ```yaml
   web:
     enabled: true
     bind: 0.0.0.0
     port: 8765
     public-url: "http://play.example.com:8765"
     token-minutes: 10
     serve-media: true # optional: lets modded clients download media directly via /media/<sha256>
   ```
3. Run `/xcf reload`. If `serve-media` is enabled and a player's firewall blocks the port, the mod automatically falls back to Minecraft plugin channels.

## Building

```bash
./gradlew build
```

> On Windows, if the repository sits in a path containing `&`, invoke the wrapper jar directly (`java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain build`) or run `./gradlew build` in Git Bash.

Output jars land in `paper/build/libs/` and `fabric/build/libs/`. `./gradlew :paper:deployTestServer` copies the Paper jar into `testserver/plugins/`.

## Docs

- [docs/PLAN.md](docs/PLAN.md): build plan, status, and milestones
- [docs/VERSIONS.md](docs/VERSIONS.md): verified dependency versions and 26.3 API facts
- [docs/DECISIONS.md](docs/DECISIONS.md): design choices and why
- [docs/TESTING.md](docs/TESTING.md): manual test checklist

## License

All rights reserved. See [LICENSE](LICENSE).
