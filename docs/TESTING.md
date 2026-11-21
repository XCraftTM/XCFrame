# Manual test checklist

Local test server: `testserver/` (Paper 26.3, port `25572`, RCON `25576`). Deploy with `./gradlew :paper:deployTestServer`.
Launch client: `./gradlew :fabric:runClient --args="--quickPlayMultiplayer localhost:25572"`.

## Phase 0 – Setup

- [x] Server starts with `XCFrame-Paper-<version>.jar`; log shows `XCFrame <version> enabled (protocol 1)`.
- [x] Client starts with `XCFrame-Fabric-<version>.jar` + Fabric API; log shows `XCFrame <version> loaded (protocol 1)`; mod list shows the icon.

## Phase 1 & 2 – Handshake, persistence, HD static images

- [x] Client joins server: client log shows `XCFrame is active on this server` and `Received N frames`; server log shows `<player> uses the XCFrame mod <version>`.
- [ ] `/xcf place <png-or-jpg-url> 8x4.5` shows a sharp HD image on a wall, floor, and ceiling (all 6 facings) *(visual check)*.
- [ ] Loading placeholder (dark panel + aqua progress bar) appears briefly while downloading, then switches to the image *(visual check)*.
- [ ] Large world-lit frame responds smoothly to a torch placed in the middle vs dark corners; `/xcf light bright` switches to full-bright *(command + packet verified; visual check open)*.
- [ ] `/xcf fit stretch|fit|fill` and `/xcf rotate 0|90|180|270` render accurately *(command + `frame_update` verified; visual check open)*.
- [x] Relog: frames load from `.minecraft/xcframe-cache/` without re-downloading.
- [x] Server restart: placements persist in `xcframe.db` and reappear on rejoin.
- [x] Broken URL, disallowed format, and private IP (`http://127.0.0.1/...`) are rejected cleanly with a chat error.
- [x] WebP decoding to PNG verified via unit test (`MediaProcessorTest#webpDecodesToPng`).

## Phase 3 – HD GIFs

- [x] GIF downloaded via plugin channels (`1 001 718` bytes), hash-verified, cached, and decoded with zero client errors *(visual smoothness & 2-client sync still to check visually)*.
- [ ] Two modded clients online at once see the same GIF frame in sync.

## Phase 4 – Vanilla fallback (with PacketEvents installed)

- [ ] Vanilla client (no mod) joins: after `handshake-timeout-ms` (3 s), sees all static images and animated GIFs at map quality.
- [ ] Modded client and vanilla client online at once: modded sees HD only, vanilla sees maps only.
- [x] `execute if entity @e[type=item_frame]` confirms zero real item frames exist in the world.
- [x] World change (Overworld ↔ Nether) and teleport resync cleanly (`Received 0 frames for minecraft:the_nether` → `Received 2 frames for minecraft:overworld`) for modded clients *(vanilla client check open)*.

## Phase 5 – Uploads, library, wand, editor

- [ ] Modded player presses `U` (or `/xcfclient upload`), picks a local PNG, GIF, and WebP via the SDL3 file dialog, sees preview (or WebP ready message), and uploads with progress bar.
- [x] `/xcf upload` (with `web.enabled: true`) generates clickable single-use token link; `/favicon.png` returns `200 image/png`; invalid token returns `410 Gone` *(browser drag-and-drop visual check open)*.
- [x] `/xcf wand` and `/xcf wand clear` work via command *(in-game corner clicks & particle outline visual check open)*.
- [ ] Modded player right-clicks an editable frame → edit screen opens with live world preview; test resize (with aspect lock), move (1 block / ½ block / 1 pixel), rotate, fit, lighting, swap image from Library (with search), and Delete (2-click confirm). Sneak + right-click passes through to the block behind.
- [x] `/xcf move`, `/xcf rotate`, `/xcf fit`, `/xcf light`, `/xcf info`, `/xcf list`, `/xcf library`, `/xcf library delete` (in-use guard) verified via RCON.
- [ ] Permissions & group limits (`xcframe.place`, `xcframe.edit.own`, `xcframe.limit.vip`, etc.) work in survival, creative, and adventure mode alike.

## Phase 6 – Polish, HTTP media, performance & shaders

- [x] `/xcf reload` updates language (`en` ↔ `de`), re-sends `WelcomePacket` limits to modded clients, reloads web server and fallback.
- [x] With `web.enabled: true` and `web.serve-media: true`, `/media/<sha256>` returns `200 image/png` with `Cache-Control: public, max-age=31536000, immutable` and modded client downloads directly over HTTP with zero `media_chunk` packets (bad hash returns `404`).
- [ ] Client Mod Menu / `/xcfclient config` screen saves changes; toggle keybind hides/shows all frames.
- [ ] Test with Sodium and Iris shaders installed.
- [ ] Performance check with ~100 placed frames (FPS, GPU memory eviction, server TPS).
