# Decisions

One line per non-obvious choice and why.

- Java package `dev.xcrafttm.xcframe.<module>`, same scheme as the other XC plugins.
- Pure Paper plugin (`paper-plugin.yml` only), no Spigot `plugin.yml`.
- Loom 1.19.4 + Gradle 9.9.2 (latest stable) instead of Loom 1.18.4 used in FramedBlocks; Loom 1.19 needs Gradle ≥ 9.8.
- Fabric side uses `implementation` + `include(project(":common"))`: 26.x is unobfuscated, so there is no remapping and no `modImplementation`.
- Icon PNGs are exported once from `assets/icon/xcframe.svg` (with `rsvg-convert`) and committed; both modules copy `xcframe-128.png` in `processResources`, so the SVG stays the single source.
- SQLite: not shaded. Paper 26.3 bundles `sqlite-jdbc` 3.49.1.0 on the server classpath; opened with WAL, `synchronous=NORMAL`, and `busy_timeout=5000`.
- PacketEvents (phase 4): soft dependency (`required: false`, `join-classpath: true`) rather than shaded, so it is never injected twice next to other plugins; without it, XCFrame runs in HD-only mode.
- Handshake ordering: Fabric fires `ClientPlayConnectionEvents.JOIN` before sending `minecraft:register`. The client defers `hello` to the first tick after `JOIN`, and Paper also defers `welcome`/`frame_sync` until `PlayerRegisterChannelEvent` if `hello` ever arrives first.
- Native file picker uses LWJGL SDL3 (`SDLDialog.SDL_ShowOpenFileDialog`) because Minecraft 26.3 runs on SDL3 and no longer ships tinyfd.
- WebP support: shade pure-Java `com.twelvemonkeys.imageio:imageio-webp` into `paper` and register `WebPImageReaderSpi` explicitly in `onEnable` (Paper's plugin classloader is invisible to `ImageIO`'s default scan); stored library files stay PNG/JPEG/GIF so the Fabric jar needs no extra image codec dependencies.
- HD frame quads and placeholders render with `RenderTypes.text(texture)` (matching vanilla `MapRenderer`), avoiding directional mob-side shading so walls stay bright while still respecting world lightmaps and Sodium/Iris.
- World-lit HD frames larger than 1×1 are subdivided per block (up to 32×32) in `FrameRenderer` so torches and shadows illuminate large posters smoothly; `fullBright` frames remain a single quad.
- Opening the frame editor requires **Shift + Right-Click** (plain right-click passes through to blocks behind the frame). Modded clients open the centered `EditScreen`; vanilla players open a native Paper 26.3 Dialog (`FrameEditDialog`) via PacketEvents `INTERACT_ENTITY` or `PlayerInteractEvent` (or `/xcf edit`).
- Optional direct HTTP media serving (`/media/<sha256>` on `UploadWebServer`, off by default via `web.serve-media`) advertises a base URL in `WelcomePacket`; modded clients verify SHA-256 and automatically fall back to plugin-channel chunks if HTTP is unreachable.
- Vanilla fallback (`MapViewer`) keys rendered map caches by visual shape (anchor-independent relative tile offsets) with per-viewer entity instances, so identical frames share map renders and map IDs across the server.
- Wand right-clicks pass through `FrameInteraction` when holding the XCFrame wand, and `Wand` renders a subtle aqua dust outline for the holder with a 10-minute auto-expiry and `/xcf wand clear`.
