# Aurora Launcher

> **Aurora is an independent, third-party launcher. Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.** You need your own Minecraft: Java Edition account to play.

A Minecraft: Java Edition launcher and in-game client, built with Tauri, Rust and Fabric. Like OneClient, it's two halves: a launcher with full-window art and a big Launch button, and **Aurora Client**, a mod that adds HUD widgets, Aurora menus, zoom, fullbright and toggle sprint in game. It also imports Modrinth modpacks (`.mrpack`) and has more ways to make it yours.

## Features

- **Home**: the selected instance's art fills the window, with its name, a Launch button, and your recent instances as large art cards underneath. Click a card to switch, double-click to launch.
- **Instances**: separate game folders with their own version, mods, worlds and settings. Group them, favorite them, give them one of 13 pixel icons or your own image, duplicate or delete them. Each one gets its own generated aurora scene as banner art, or any image you choose.
- **Mod loaders**: Fabric, Quilt, Forge, NeoForge and Legacy Fabric, any loader version, or vanilla. Forge and NeoForge are installed by their official installers the first time you play (old Forge such as 1.8.9 is unpacked directly). Old versions such as 1.8.9 pick Legacy Fabric automatically when you choose Fabric.
- **Aurora Client**: the in-game client (below), installed and kept up to date by the launcher, with a curated set of mods you pick by category.
- **Modpacks**: import Modrinth `.mrpack` files and CurseForge modpack `.zip` files (button, or drag the file onto the window), or install packs straight from Modrinth or CurseForge. Fabric, Quilt, Forge and NeoForge packs all work. Files are checked against their SHA-512/SHA-1 hashes, and paths and download hosts are validated so a pack can't write outside its instance or download from arbitrary servers.
- **CurseForge**: with a free CurseForge API key (Settings → Launcher), the Browse page can switch to CurseForge for mods, modpacks, resource packs and shaders. Files whose authors block other launchers are listed so you can download them yourself.
- **Servers**: your favorite servers plus every server saved in your instances, with live player counts, ping, version and MOTD. Join one and the instance launches straight into it.
- **Crash reporter**: when the game crashes, Aurora explains the likely cause (missing mod dependencies, out of memory, wrong Java, two mods conflicting, graphics drivers) and what to do, with the important part of the crash report.
- **Repair and backups**: repair re-checks every game file and downloads anything damaged. Settings backups save mod configs, options and the server list, automatically once a day and whenever you ask, and restore in one click.
- **Discord**: shows what you're playing on your Discord profile (needs a Discord application ID, see Settings → Launcher).
- **Settings search**: find any launcher setting by typing.
- **Modrinth browser**: search mods, modpacks, resource packs and shaders. Results are filtered to the target instance's Minecraft version. Required dependencies install automatically; pick older versions from the Versions list. Filter by Modrinth's categories, or use **For builders**: a hand-picked list of 44 building mods in five groups (tools like Axiom and WorldEdit, schematics like Litematica, building blocks, Macaw's mods, and furniture like Handcrafted). The list is `BUILDER_GROUPS` in `crates/launcher-core/src/modrinth.rs`. Results you already have are marked Installed, even ones that came from a modpack or were added by hand, and the page lists what's already in the instance.
- **Mod lists with icons**: an instance's mods, resource packs and shaders show their real names, icons and versions. Aurora reads them from each file and matches the file's hash on Modrinth, and caches the result.
- **Updates for mods and packs**: each mods, resource packs and shaders tab checks Modrinth for newer versions for the instance's Minecraft version and loader, including files from modpacks or added by hand. Update one, or all at once; new files are downloaded and verified before the old ones are replaced, and turned-off files stay off.
- **Mod management**: turn mods, resource packs and shaders on or off, delete them, or drop `.jar`/`.zip` files onto an instance.
- **Per-instance settings**: memory, Java path, JVM arguments, game arguments, window size, fullscreen, Minecraft and loader version.
- **Automatic Java**: downloads the exact Java runtime each Minecraft version asks for (Mojang's runtimes, with Adoptium as a fallback, e.g. for Linux on ARM). Or point at your own.
- **Accounts**: Microsoft sign-in with a short code (device-code flow, no browser redirect). Playing needs a Microsoft account that owns Minecraft: Java Edition. Offline profiles (a different name for singleplayer and LAN) are only available once such an account is added, and every launch with one first re-checks that account with Microsoft and Minecraft; if the check fails, the game doesn't start. There is no way to play without an account that owns the game. Tokens never reach the UI and are redacted from logs.
- **Skins**: a library of skins you upload yourself (64×64 or 64×32 PNGs), with a 3D preview you can turn and wide or slim arms. Applying one changes your account's skin through Minecraft's official profile API, so it shows everywhere. You can also switch between capes your account owns (or hide your cape). Aurora has no skins or capes of its own.
- **Live logs**: the game's output in the Logs tab, with warnings and errors highlighted.
- **Look**: a deep-space theme. A live starfield sits behind everything, with three depth layers that drift and follow your mouse, twinkling stars and the occasional shooting star (Settings → Appearance → Moving stars, and it holds still if your system asks for reduced motion). Instance art is a generated planet scene, and the text is set in Unbounded and Manrope. Aurora Client's title screen, settings and HUD use the same style. On 26.4 and 1.21.11, vanilla and modded menus follow too: buttons, sliders, text boxes and lists come from the built-in "Aurora Style" resource pack (on by default, switchable under Resource Packs), and out of a world each menu gets its own scene behind the starfield: an eclipse for Options, a constellation network for Multiplayer, a home world for Select World, and a solar system for Mods.
- **Customization**: three palettes (Space, Midnight, Deepslate) in dark, light or follow-system mode; 9 accent presets or any color; per-instance banner art or one background image for everything, with dim and blur; art on every page or only Home; corner roundness; compact layout; optional block bevels; Aurora's fonts, your system font or any installed font; and a Custom CSS box.

## Build and run

1. Install Rust: https://rustup.rs
2. Install Tauri's system prerequisites for your OS: https://v2.tauri.app/start/prerequisites/
   (Windows: WebView2 and the MSVC build tools. Linux: `libwebkit2gtk-4.1-dev` and friends.)
3. Install the Tauri CLI:
   ```
   cargo install tauri-cli --version "^2" --locked
   ```
4. From this folder:
   ```
   cargo tauri dev      # run with hot reload of the UI
   cargo tauri build    # make an installer in target/release/bundle/
   ```

The UI is plain HTML, CSS and JavaScript in `ui/`, with no Node build step. Edit and reload.

## Updates

- **The launcher** checks GitHub Releases when it opens and shows a card when a new version is out. **Update and restart** downloads it, checks its signature and installs it. You can also check from **Settings → About**, or turn the check off under **Settings → Launcher**. Close Minecraft first.
- **Aurora Client** checks for a newer mod (at most once an hour) right before you launch an instance that uses it, and installs it automatically. If GitHub can't be reached, the installed version is used.

Both read from this repository's releases, so the repository has to be public. Launcher updates are signed: the workflow needs a repository secret named `TAURI_SIGNING_PRIVATE_KEY` holding the private updater key (the matching public key is in `src-tauri/tauri.conf.json`). Without it, builds still work but installed launchers can't update themselves from them. Keep a backup of the private key: if it's lost, existing installs can't verify new updates.

**Don't want to set up a build machine?** Push to `main` on GitHub. The workflow (`.github/workflows/build.yml`) builds both Aurora Client mods and the Windows, macOS and Linux installers, then publishes them as a new GitHub Release, with notes listing the changes. Each build is versioned from its run number: the launcher as `0.1.<number>` (tag `v0.1.<number>`) and Aurora Client as `1.0.<number>`. The newest one is always under **Releases → Latest**.

## Aurora Client (in game)

Aurora Client is a Fabric mod built into the launcher. It's on in every instance that supports it, imported modpacks included, and you can switch it off per instance. In a modpack, mods the pack already has (Fabric API, for example) are left alone rather than installed twice.

| Minecraft | Loader | Build |
| --- | --- | --- |
| 26.4 and 26.4.x | Fabric | `aurora-client-modern` |
| 1.21.11 | Fabric | `aurora-client-121` |
| 1.8.9 | Legacy Fabric | `aurora-client-legacy` |

**In game**

- **Right Shift** opens Aurora settings, with tabs for HUD, Features, PvP, Visuals, Chat, Crosshair, Map, Waypoints and Theme.
- **C** zooms (hold). Zoom level and smooth zoom are in settings.
- **V** toggles sprint and **G** toggles sneak, once they're turned on in settings.
- **B** drops a waypoint where you're standing.
- **M** opens the world map; **Z** changes the minimap zoom.
- **Left Alt** (hold) is freelook, once it's turned on in settings.
- All of these keys can be changed in Minecraft's Controls settings, under "Aurora Client".

**Features**

- HUD widgets: FPS, coordinates and facing, sprint status, clicks per second, keystrokes (WASD, mouse buttons with CPS, space bar), armor durability with item icons, potion effects, a compass bar and a minimap. Drag them anywhere with **Edit HUD layout**, scroll over a widget to resize it, and right-click a widget to show or hide it. Positions are saved as fractions of the screen, so they survive resizing.
- More widgets: ping, memory use, biome, clock, world time and day, speed, server address, session time, and for PvP: combo counter, reach, target (name, health, distance), and held item, arrow and potion counts.
- PvP: toggle sneak, freelook (off by default, and switched off automatically on servers that ban it, such as Hypixel), always-on hit particles, and AutoGG for Hypixel-style minigames (off by default). Aurora Client has no x-ray, reach, auto-clicker or other combat automation.
- No custom capes or cosmetics: players appear with the skin and cape on their Minecraft account.
- Visuals: hide the pumpkin overlay, vignette, portal swirl (26.4), boss bar, scoreboard and titles (26.4); no hurt camera; low fire.
- Death waypoints mark where you last died in each dimension.
- Friends, messages and cosmetics other players can see come from Essential, which you can add as a curated category on 26.4 (Essential needs Forge on 1.8.9).
- Minimap, in the style of Xaero's: square or round, turning with you or north-up, three sizes and five zoom levels. Slopes are lit like terrain, water shows its depth, grass, leaves and water take their biome's color, and in the Nether it shows the floor around you instead of the roof. Compass letters sit on the edge, with coordinates and biome underneath.
- World map (**M**): everything you've explored in the current dimension. Drag to move, scroll to zoom around the cursor, right-click to add a waypoint. Explored areas are saved, so the map remembers them between sessions.
- Both maps show players as their skin's head and mobs as their face (cut from the game's own mob textures), with names above them. Choose which kinds show and whose names appear on the Map tab.
- Waypoints: press **B** to drop one; rename, recolor, hide or delete them on the Waypoints tab. They're saved with each world (inside a singleplayer world's own save folder, or per server) and per dimension, so a new world never shows another world's waypoints, even one with the same name. They show on the compass, minimap and world map.
- Custom crosshair: cross, dot, cross with dot, T or square, with size, gap, thickness, color and outline. Replaces the vanilla crosshair in first person.
- Chat: timestamps (12 or 24 hour) and repeat handling. On 1.8.9, a message repeated within a minute collapses into one line with a count, like "(x3)". On 26.4, repeats are hidden instead.
- Aurora title screen and pause menu, styled like the launcher. **Classic menu** on the title screen switches back to vanilla until the game restarts, and **Aurora menus** in settings turns them off for good.
- Fullbright, smooth zoom, toggle sprint.
- Copy screenshots: new screenshots (F2) go straight to your clipboard (Windows and Linux).
- The in-game accent color follows the launcher's theme. Aurora writes it to `config/aurora-client/theme.json` before each launch.

Settings are saved in each instance at `config/aurora-client/settings.json`. Aurora puts your real gamma back when the game closes or when you open Minecraft's options, so fullbright never sticks in `options.txt`.

**Curated mods.** Like OneClient's setup, you pick categories and Aurora keeps those mods installed and updated from Modrinth (checked at most every 6 hours, and right away when you change the selection):

| Category | Mods (26.4 and 1.21.11) |
| --- | --- |
| Performance | Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast |
| Mod menu | Mod Menu (adds a Mods button to the Aurora title screen) |
| Shaders and visuals | Iris, Continuity |
| Quality of life | AppleSkin, Mouse Tweaks |

Fabric API (26.4 and 1.21.11) or Legacy Fabric API (1.8.9) is always installed, since Aurora Client needs it. A mod with no build for the instance's version yet is skipped and noted in the Logs tab. If you turn one of these mods off on the Mods tab, it stays off through updates. Edit the lists in `crates/launcher-core/src/client.rs`.

**Building the mod**

The GitHub workflow builds both mods and bundles them into the launcher automatically. To build them yourself:

```
cd client/modern && ./gradlew build     # needs JDK 25
cd client/legacy && ./gradlew build     # needs JDK 17 or newer
```

Then copy the jars from `build/libs/` (not the `-sources` ones) into `src-tauri/resources/client/` before building the launcher. Or drop them into the launcher's data folder under `client-jars/` to use them without rebuilding.

Most of the client (HUD, menus, editor, config, zoom and fullbright logic) is plain Java in `client/common`, shared by both builds. Each version only adapts drawing, input and game data (`client/modern`, `client/legacy`). The title background and logo are original art made by `client/art/make_art.py`.

## Set up Microsoft sign-in (one time)

Minecraft only accepts sign-ins from registered Azure apps, so you need your own app ID. It's free.

1. Go to https://portal.azure.com and open **App registrations**, then **New registration**.
2. Name it (e.g. "Aurora Launcher"). Under supported account types choose **Personal Microsoft accounts only**. No redirect URI is needed. Click **Register**.
3. On the app's **Authentication** page, set **Allow public client flows** to **Yes** and save. (Aurora uses the device-code flow, which needs this.)
4. Copy the **Application (client) ID** from the Overview page.
5. **Ask Mojang for Minecraft API access.** New Azure apps must be approved before they can sign in to Minecraft; until then sign-in fails with "Sign-in isn't available yet". The form is linked from Mojang's help article: https://help.minecraft.net/hc/en-us/articles/16254801392141
6. In Aurora, open **Settings → Microsoft sign-in** and paste the ID. Or bake it into your build:
   ```
   AURORA_AZURE_CLIENT_ID=your-id cargo tauri build
   ```

Then click the account button in the top bar and choose **Sign in with Microsoft**.

**How sign-in works.** Aurora uses Microsoft's device-code flow: it shows a short code, you enter it at microsoft.com/link, and Aurora exchanges the result for Xbox Live and then Minecraft tokens (`crates/launcher-core/src/auth.rs`). It then reads your Minecraft profile; an account without one (it doesn't own Java Edition) is refused. Refresh tokens are stored only in `accounts.json` on your computer and are sent nowhere except Microsoft and Minecraft's own services. Skin and cape changes call `api.minecraftservices.com` with your token (`crates/launcher-core/src/skins.rs`).

## Customizing the look

Settings → Appearance covers most things. For anything else, use **Custom CSS**. Every color, radius and font is a variable:

```css
:root {
  --page: #0d1117;        /* page background */
  --page-elevated: #121821; /* dialogs, menus */
  --card: #161d27;        /* cards and panels */
  --component: #1c2531;   /* buttons, inputs */
  --border: rgb(255 255 255 / .08);
  --text: #e6edff;
  --muted: #7b8194;
  --radius: 4px;          /* nearly square everything */
  --font: "Minecraftia", sans-serif;
}

/* Even bigger Home title */
.hero h1 { font-size: 72px; }

/* Taller recent cards on Home */
.recents { height: 260px; }

/* Glass panels over the art */
.card, .list, .form-section, .result { backdrop-filter: blur(14px); background: rgb(20 26 34 / .6); }
```

Useful class names: `.navbar`, `.nav-link`, `.hero`, `.recents`, `.recent`, `.card`, `.inst-banner`, `.tile`, `.btn.primary`, `.seg`, `.list-row`, `.console`, `.result`, `.modal`, `.toast`.

## Where things are stored

| OS | Data folder |
| --- | --- |
| Windows | `%APPDATA%\Aurora Launcher` |
| macOS | `~/Library/Application Support/Aurora Launcher` |
| Linux | `~/.local/share/aurora-launcher` |

Inside: `instances/<id>/minecraft` is each game folder; `versions`, `libraries`, `assets` and `java` are shared between instances. `skins/` holds the skins you uploaded. `accounts.json` holds Microsoft refresh tokens (readable only by your user on macOS and Linux), so don't share it.

## Project layout

```
crates/launcher-core/   Rust library, no Tauri dependency (installs, launches, auth, mrpack, Modrinth)
  src/install.rs        version JSON, client jar, libraries, natives, assets
  src/launch.rs         builds the java command line
  src/auth.rs           Microsoft → Xbox → Minecraft sign-in
  src/mrpack.rs         .mrpack import
  src/modrinth.rs       search and install
  src/content_meta.rs   names, icons and Modrinth projects for files in an instance
  src/updates.rs        update checks and updates for mods, resource packs and shaders
  src/client.rs         Aurora Client: bundled mod install, theme sync, curated pack
  src/skins.rs          skin library and the official skin and cape endpoints
  src/accounts.rs       accounts, and the ownership re-check before offline launches
src-tauri/              the desktop app: commands the UI calls, events, window
  resources/client/     bundled Aurora Client jars (filled by the workflow)
ui/                     the interface (index.html, styles.css, js/)
client/common/          in-game client code shared by every Minecraft version
client/modern/          Aurora Client for 26.4 (Fabric, Gradle project)
client/v121/            Aurora Client for 1.21.11 (Fabric, Mojang names remapped at build time)
client/legacy/          Aurora Client for 1.8.9 (Legacy Fabric, Gradle project)
```

Run the core's tests with `cargo test -p launcher-core`.

## Renaming it

Change `productName` and `identifier` in `src-tauri/tauri.conf.json`, `LAUNCHER_NAME` and `user_agent()` in `crates/launcher-core/src/lib.rs` (Modrinth asks that the user agent include a way to contact you), and the titles in `ui/index.html`. The data folder name is in `crates/launcher-core/src/paths.rs`.

## Not included yet

- Aurora Client for other Minecraft versions (each version line needs its own small adapter in `client/`).
- Exporting instances as `.mrpack`.

## License notes

Bundled fonts (Unbounded, Manrope, JetBrains Mono) are under the SIL Open Font License; their licenses are in `ui/fonts/`. Minecraft is a trademark of Mojang. Aurora is an independent project: not an official Minecraft product, and not approved by or associated with Mojang, Microsoft or Polyfrost. The look is inspired by OneClient; no OneClient code or artwork is included, and all banner art is generated by Aurora.

