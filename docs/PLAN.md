# Paper Image Plugin + HD Client Mod – Build Plan for Claude Code

Nov 20, 2026 · @Erik

## Progress: where work stands (2026-11-20, evening)

Phases 0–6 are implemented, the handshake bug below has been diagnosed and fixed, and `./gradlew build` is green with all unit tests passing. Ready for end-to-end in-game verification using [docs/TESTING.md](TESTING.md).

### Status per phase

| Phase | Code | Seen working in game |
| --- | --- | --- |
| 0 Setup | Done | Yes: server and client load and log their version |
| 1 Handshake, storage, commands | Done | Partly: handshake ordering race fixed; SQLite persistence and URL import verified |
| 2 HD static images | Done (incl. per-block lighting subdivision, loading/error placeholders, WebP server decoding) | Ready to test |
| 3 HD GIFs | Done (incl. LogicalScreenDescriptor canvas probing & preview decoding) | Ready to test |
| 4 Vanilla fallback | Done (PacketEvents `MapViewer`, `MapRender`, `MapPalette` + tests, position-independent map sharing & spawn-order fixes) | Ready to test with a vanilla client |
| 5 Uploads, library, wand, editor | Done (SDL3 file dialog, WebP upload support, web drag-and-drop, wand particle outline + `/xcf wand clear` + wand pass-through in editor raycast, debounced library picker, `/xcf resize/move/rotate/fit/light/set`, permissions, per-group limits) | Ready to test |
| 6 Polish and release | Done (`/xcf reload`, messages en/de, optional HTTP `/media/<hash>` serving with plugin-channel fallback, client texture eviction, config screen + Mod Menu entry, docs & README updated) | Sodium/Iris check and 100-frame performance check still to run in game |
| 7 Video | Not started (spike only, as planned) | - |

### Resolved bug: server → client packets never arrived on join

Root cause (verified in `debug-3.log.gz` and 26.3 bytecode):
- Fabric's `ClientPlayNetworkAddon.onServerReady()` fires `ClientPlayConnectionEvents.JOIN` *before* calling `sendInitialChannelRegistrationPacket()` (`minecraft:register`).
- `XCFrameClient` sent `xcframe:hello` inside `JOIN` / `REGISTER`, so `hello` arrived on Paper before the client's `minecraft:register`.
- Paper's `CraftPlayer.sendPluginMessage` silently dropped `welcome` and `frame_sync` because the client hadn't registered those channels yet. Later `frame_add` packets did arrive, but `server.active()` stayed `false` on the client so `FrameRenderer` returned early.

Fix (both sides):
- Client (`XCFrameClient`): defer `hello` to the first `END_CLIENT_TICK` after `JOIN`, so `minecraft:register` always precedes `xcframe:hello`.
- Server (`SessionManager` + `Network`): if `hello` still arrives before `welcome`/`frame_sync` are registered, complete the handshake on `PlayerRegisterChannelEvent`, and log a warning if `Network.send` ever targets an unregistered channel.

### Fixed 2026-11-21: no HD after rejoining (stuck on `state=VANILLA`)

Seen on the live server: the first join of a game session worked, every later rejoin stayed on the map version (`/xcf debug` showed `state=VANILLA, mod=`), and the client log never showed "sending hello" again.

Cause (checked in the 10:33 client jar): `JOIN` set `joined = true` directly, but `DISCONNECT` queued `reset()` with `client.execute`. Fabric can report the old connection's disconnect late, so that queued reset ran after the next join and cleared `joined`; `hello` was never sent.

Fix (`XCFrameClient`): `JOIN` now resets and arms the handshake inside the same queue (already in the 12:02 source), and `DISCONNECT` only resets if it belongs to the current connection (`connection == listener`), so a late disconnect of an old connection is ignored. The server side needed no change: a late `hello` still switches the player from maps to HD. Not yet verified in game: install the new client jar and rejoin twice.

### How to run the local test

- Test server: `testserver/` (Paper 26.3-257, port 25572, offline mode, flat world, whitelist off, RCON on port 25576, password in `server.properties`). Deploy with `./gradlew :paper:deployTestServer`.
- Client: `./gradlew :fabric:runClient --args="--quickPlayMultiplayer localhost:25572"` joins automatically (player name changes each launch, e.g. `Player974`; op it via RCON).
- Test wall: `fill -12 -60 5 10 -52 5 minecraft:white_concrete`, player at `8.5 -60 -2` facing south, then `execute as <player> at @s run xcf place <url> 8x6`.

## How to use this plan

Paste this whole plan into a new Claude Code session in an empty repo and say: "Build this, phase by phase. Stop after each phase for my review." The working name is **XCFrame** (mod id and channel namespace `xcframe`).

Rules for Claude Code:

- Work one phase at a time (see Milestones). At the end of each phase: build both jars, list what works, what is untested, and what you assumed. Then stop and wait.
- Minecraft 26.x changed a lot (unobfuscated code, Mojang names, new rendering and networking APIs). **Do not trust memory for APIs.** Check current Paper docs/javadocs, Fabric docs, Fabric API source and example mods before writing code that touches them. Note every verified version number in `docs/VERSIONS.md`.
- Prefer small, readable classes. Java 21+ (or whatever 26.3 requires), Gradle Kotlin DSL.
- Keep a running `docs/DECISIONS.md`: one line per non-obvious choice and why.
- Never commit secrets or test images you don't have rights to.
- If a design point here turns out to be impossible or clearly worse than an alternative, stop and explain before changing it.

## Goal and scope

Build a Paper 26.3 plugin plus a Fabric 26.3 client mod that put images and GIFs on any wall without item frames. Players with the mod see them in native resolution. Players without the mod see a map-quality fallback, the way Yamipa does it.

Main selling points (v1):

- **No item frames to place.** Look at a wall, run one command or use a wand, done.
- **True HD for modded clients.** The image is drawn as a textured quad at its real resolution (capped by config), not as 128×128 maps.
- **HD GIFs.** Decoded and animated on the client, synced to a server start time so everyone sees the same frame.
- **Vanilla fallback.** Packet-only fake item frames with map data. No real entities on the server.
- **Images from URLs or uploads.** Upload from the client mod (file picker) or through a one-time web link for players without the mod.

Non-goals for v1:

- Video playback (planned as a later phase, see Milestones).
- Forge/NeoForge clients, Bedrock/Geyser players, Folia.
- Multi-server sync (BungeeCord/Velocity).

## Architecture

The server is the single source of truth; each client type gets the best version it can show.

&#91;embedded content: architecture · 1 plugin, 3 kinds of client\]

- **Modded client:** after the `hello` handshake, the plugin sends frame positions and the media files (over the plugin channel). The mod caches media by hash and draws each frame as a textured quad on the wall. No entities, no maps.
- **Vanilla client:** no handshake arrives, so the plugin sends packet-only fake item frames holding map tiles, rendered from the same media. Nothing is saved in the world.
- **Uploads:** modded players upload through a screen in the mod; everyone else gets a one-time link to a small web page served by the plugin.
- **Gradle layout:** `common` (packets, models) is shared by `paper` and `fabric`.

## Tech stack

Everything is Java in one Gradle multi-project. Claude Code must verify each version before using it and write the result to `docs/VERSIONS.md`.

| Module | Role | Key dependencies (verify versions) |
| --- | --- | --- |
| `common` | Packet definitions, codecs, shared constants, image metadata model | Plain Java, no Minecraft classes |
| `paper` | Server plugin | Paper API 26.3, PacketEvents (for fake entities and map packets), a small embedded HTTP server (JDK `HttpServer` or Javalin), SQLite (via JDBC) for placements |
| `fabric` | Client mod | Fabric Loader, Fabric API 26.3 (networking, rendering events, client commands), Mod Menu (optional, for config) |

Notes:

- Use PacketEvents instead of ProtocolLib unless PacketEvents has no 26.3 build; record the choice in `DECISIONS.md`.
- GIF decoding: start with the JDK `ImageIO` GIF reader plus correct frame disposal handling. Add a dedicated decoder library only if ImageIO mishandles real-world GIFs. WebP support is a nice-to-have.
- `common` is shaded into both jars (Shadow plugin on the Paper side, Loom `include` on the Fabric side).
- CI: a GitHub Actions workflow that builds both jars on push.

## Protocol

All packets use custom payload channels under the namespace `xcframe:` and are defined once in `common`. Every packet starts with a protocol version so old clients get a clear "please update" message instead of a crash.

| Packet | Direction | Contents |
| --- | --- | --- |
| `hello` | client → server | Mod version, protocol version, max texture size the client accepts |
| `welcome` | server → client | Protocol version, server limits (max size, chunk size), whether uploads are allowed for this player |
| `frame_sync` | server → client | Full list of frames in the player's world within view range (sent on join, world change, teleport) |
| `frame_add` / `frame_update` | server → client | Frame id, world, anchor block, facing (6 directions), rotation, width × height in blocks, media hash, media type, animation start time, fit mode |
| `frame_remove` | server → client | Frame id |
| `media_request` | client → server | Media hash the client does not have cached |
| `media_chunk` | server → client | Media hash, chunk index, total chunks, bytes |
| `upload_begin` / `upload_chunk` / `upload_end` | client → server | Upload id, file name, total size, SHA-256; chunks; final confirm |
| `upload_result` | server → client | Upload id, ok or error message, resulting media hash |

Editing adds two packets: `frame_edit` (client → server: frame id plus the changed fields: media, size, offset, rotation, fit mode, lighting, or delete) and `edit_result` (server → client: ok or an error message). The server checks permissions and limits again, saves, and broadcasts `frame_update` (or `frame_remove`) to everyone who can see the frame. `frame_add`/`frame_update` also carry an `editable` flag per player so the client knows whether right-click should open the editor.

Rules:

- Media is addressed by SHA-256 of the processed file. Clients cache by hash, so each image is downloaded once per client, ever.
- Verify the real payload size limits for 26.3 (server→client is large, client→server is small). Pick chunk sizes well under both and put them in `common`.
- Server rate-limits `media_chunk` sending per player (config: KiB/s) so a big GIF never stalls the connection.
- Modded vs vanilla: after join the server waits for `hello` (config, default 3 s). No `hello` → vanilla fallback. `hello` arrives after the fallback was sent → remove the fake frames for that player.
- Optional later: serve media over the embedded HTTP server instead of chunks (`/media/<hash>`), behind a config switch.

## Server plugin (Paper)

**Media library.** Every image or GIF is stored once in `plugins/XCFrame/media/<sha256>.<ext>`, with metadata in SQLite: hash, type, pixel size, frame count, total duration, uploader, created date, original URL or file name. On import the plugin downloads or receives the file, checks it, downscales to the configured max (default 2048 px on the longer side), re-encodes, and hashes the result. The library is global: every image and GIF is visible to and usable by all players. There is no private media.

**Placements.** Stored in SQLite: frame id, world, anchor block, facing, rotation, width × height, media hash, fit mode (stretch / fit / fill), animation start time, owner, created date. Loaded at startup; only frames in loaded chunks near a player are synced to them.

**Vanilla fallback (Yamipa-style).** For players without the mod, send fake item frame entities per block via PacketEvents, each holding a filled map with a fake map id. Render each 128×128 tile with dithering to map colours and cache the result per media hash. GIFs: send all tiles for every frame once, then cycle map ids on a timer. No real entities ever exist, nothing is saved in the world.

**Placing.**

The main command is `/xcf` with the aliases `/image` and `/img`. Every subcommand works under all three (`/img place …` = `/xcf place …`); tab completion too. Examples below use `/xcf`.

- `/xcf place <media> [width]x[height]`: the target is the block face the player is looking at. Leaving out the size uses the image's aspect ratio and a default width (config).
- Wand item (`/xcf wand`): left-click corner 1, right-click corner 2 on the same plane, then `/xcf place <media>` fills that rectangle.
- `/xcf remove` (looked-at frame), `/xcf remove radius <n>`, `/xcf info`, `/xcf list [player]`, `/xcf rotate`, `/xcf fit <mode>`.
- `<media>` can be a URL, a hash or a short name from `/xcf library`.

**Uploads.**

- From the client mod: chunked upload over the plugin channel (see Protocol).
- From any player: `/xcf upload` sends a clickable one-time link to the embedded web server (token valid 10 min, single use). The page is one plain HTML form with drag-and-drop. After upload the media appears in the shared library for everyone.
- The web server is off by default; when enabled it needs its own port (on Pterodactyl, an extra allocation). Document this in the README.

**Permissions** (LuckPerms-friendly): `xcframe.place`, `xcframe.place.url`, `xcframe.upload`, `xcframe.remove.own`, `xcframe.remove.any`, `xcframe.admin`. Limits per group in config: max frames per player, max size in blocks, max file size.

Editing permissions: `xcframe.edit.own` (own frames) and `xcframe.edit.any` (all frames).

Game mode never matters: placing, editing, removing and the right-click editor work in survival, creative and adventure alike. Only the permission decides. There is no item cost.

**Config** (`config.yml`): max pixel size, max file size, allowed URL domains (empty = any), allowed formats, handshake timeout, send rate per player, web server on/off + port + public base URL, fallback on/off, default width.

## Client mod (Fabric)

**Frame store.** Keeps the frames the server sent for the current world. Cleared on disconnect and world change.

**Media cache.** Files saved under `.minecraft/xcframe-cache/<sha256>`, shared across servers because content is hash-addressed. Size limit with least-recently-used cleanup (config, default 1 GB). Missing hash → `media_request`; chunks reassembled and hash-checked before use.

**Decoding and textures.** Decode off the render thread. Static image → one GPU texture. GIF → a texture atlas or one texture per frame, plus the frame delay list. Upload to the GPU on the render thread. Free textures of frames far away or unseen for a while; reload from the disk cache when needed.

**Rendering.** Draw each frame as a textured quad slightly in front of the wall (to avoid z-fighting), with world lighting applied (option: full-bright). Hook into the world render pass that Fabric API offers for 26.3; verify which event/API is current, since rendering changed a lot in recent versions. Cull by distance (config) and view frustum. Must work with Sodium and Iris installed; test that early.

**GIF sync.** Current frame = (server time now − animation start time) mod total duration. The `welcome` packet carries the server's clock so the client can compute an offset.

**Upload UI.** A client command or keybind opens a screen: pick a local file (system file dialog), preview it, then upload. Shows progress and the server's error message on failure.

**In-world editing (right-click).** Right-clicking a placed frame opens an edit screen for that frame instead of interacting with the block behind it (sneak + right-click passes through to the block). The mod raycasts against its own quads to find which frame was clicked. The screen offers:

- Change the image (library, URL or upload).
- Resize: width × height in blocks, with a lock-aspect toggle.
- Move: nudge the frame one block (or half a block) up/down/left/right along the wall, plus a fine offset in pixels.
- Rotate (0/90/180/270), fit mode (stretch/fit/fill), lighting (world-lit/full-bright).
- Delete, with a confirm step.
- A live ghost preview in the world while editing; changes are sent only on "Apply".

The screen only opens if the server says the player may edit that frame (owner with `xcframe.edit.own`, or `xcframe.edit.any`). Players without the mod use commands instead: `/xcf resize`, `/xcf move`, `/xcf rotate`, `/xcf fit`, `/xcf remove` on the looked-at frame.

**Config** (via Mod Menu + Cloth Config or a plain JSON file): render distance, cache size limit, full-bright, max textures in memory, show/hide all frames toggle.

## Milestones

Each phase ends with both jars building and a short report. "Done when" is the acceptance test Erik runs on a local Paper 26.3 server.

1. **Phase 0 – Project setup.** Gradle multi-project (`common`, `paper`, `fabric`), version research written to `docs/VERSIONS.md`, empty plugin and mod that load, GitHub Actions build, README skeleton, and the icon: design an original XCFrame icon (a picture frame with an image inside, flat style, aqua accent on a dark background). Keep the source as SVG in `assets/icon/`, export a 512×512 PNG and a 128×128 PNG for `fabric.mod.json`, and use it for the plugin's web upload page favicon too.
   - Done when: the server starts with the plugin, the client starts with the mod, both log their version.
2. **Phase 1 – Handshake and placement data.** `hello`/`welcome`, SQLite storage, `/xcf place <url> WxH` on the looked-at face, `/xcf remove`, `/xcf info`, URL download with size/format checks.
   - Done when: placements survive a restart and the client logs the frames it receives.
3. **Phase 2 – HD static images (modded clients).** Media transfer in chunks, client cache, texture upload, quad rendering on all 6 facings with rotation and fit modes.
   - Done when: a 1920×1080 PNG on a 8×4.5 wall looks sharp, survives relog, and is not downloaded twice.
4. **Phase 3 – HD GIFs.** Server-side GIF processing (frame count, delays, size cap), client decoding, animation synced to server time.
   - Done when: two modded clients see the same GIF frame at the same moment.
5. **Phase 4 – Vanilla fallback.** Packet-only fake item frames + map tiles for players without the mod, dithering, GIF map cycling, handshake timeout logic, view-range sync on move/teleport/world change.
   - Done when: a vanilla client sees every image and GIF (map quality), a modded client sees only the HD version, no entities exist in the world.
6. **Phase 5 – Uploads and placement comfort.** Client upload screen and chunked upload, web upload page with one-time tokens, media library with short names, wand selection, the right-click edit screen (resize, move, rotate, swap image, delete) plus the matching commands for vanilla players, permissions and per-group limits.
   - Done when: a vanilla player uploads via the link, a modded player uploads via the screen, both place their image with the wand, and a modded player resizes and moves it by right-clicking it.
7. **Phase 6 – Polish and release.** Config reload command, messages file (English + German), memory cleanup on the client, Sodium/Iris check, performance check with 100 frames, README with install steps (incl. Pterodactyl port allocation), release jars.
8. **Phase 7 (later, optional) – Video.** Evaluate WATERMeDIA as the client-side player versus a custom FFmpeg route. Decide in a short spike before writing code.

## Testing, security and decisions

**Testing.**

- Unit tests in `common` for every packet codec (encode → decode round trip) and for chunk reassembly.
- Unit tests on the server for size/aspect calculation, face/rotation math, and map-colour dithering.
- Manual test checklist in `docs/TESTING.md`, updated each phase: modded client, vanilla client, both online at once, relog, restart, world change, large GIF, broken URL.

**Security.**

- URL downloads: only http/https, follow at most 3 redirects, block private and local IP ranges (stops players from probing the server's network), timeout and max bytes enforced while streaming.
- Decode every file in a size-limited way before accepting it (reject "decompression bombs" with huge pixel sizes).
- Uploads: max size, allowed formats, per-player rate limit; web tokens single-use and short-lived.
- Client: never trust server-sent sizes blindly; enforce the client's own max texture size and frame count.
- Admin audit: `/xcf info` shows who placed a frame and where the media came from.

**Decisions (settled, do not ask again):**

- Name: **XCFrame**. Commands `/xcf`, `/image`, `/img`. Ids and permission prefix `xcframe`.
- Any game mode; access is controlled only by permissions.
- All media is shared and visible to everyone.
- Release: private use with friends for now, maybe uploaded manually to XC Conduit later. No Modrinth/CurseForge publishing setup needed; README written for Erik and friends. License: all rights reserved until Erik decides otherwise.
