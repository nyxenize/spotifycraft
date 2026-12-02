# SpotifyCraft (Fabric, Minecraft Java 26.3)

**This zip is SOURCE CODE. Do not put it in `mods/` or `resourcepacks/`.**
You build it into a `.jar` first (see below), and the `.jar` goes in `.minecraft/mods/`.

## Features
Press **P** to open the Spotify panel: album art, now playing, play/pause/skip, volume,
song search, 8 themes (Classic, Christmas, Halloween, Ocean, Sunset, Sakura, Nether, Cyberpunk).
Press the **Lyrics** button (or **K**) to toggle a top-right overlay: album cover next to the title
and artist, with the lyrics underneath following the song. It stays on screen while you play.
Lyrics come from lrclib.net. Both keys can be changed in Options > Controls.

## One-time Spotify setup
1. https://developer.spotify.com/dashboard with a Premium account, create an app (Web API).
2. Add the Redirect URI `http://127.0.0.1:8888/callback`.
3. In game press P, paste the Client ID, click Connect Spotify, approve in the browser.
4. Keep the Spotify app open on a device: it plays the audio, the mod controls it.

## Build the jar, option A: GitHub (no installs)
1. Make a free GitHub repo and upload this folder's contents (keep the `.github` folder).
2. Open the **Actions** tab, wait for the "build" run to finish, open it, download the
   **spotifycraft-jar** artifact, unzip it. Use `spotifycraft-1.0.0.jar` (not the `-sources` one).

## Build the jar, option B: on your PC
Needs JDK 25 and Gradle 9.x. Generate a 26.3 template at https://fabricmc.net/develop/template/
(it includes the Gradle wrapper), copy this project's `src/` over its `src/`, run `./gradlew build`,
and take `build/libs/spotifycraft-1.0.0.jar`.

## Install
Put the jar in `.minecraft/mods/` with Fabric Loader 0.19.5+ and Fabric API for 26.3.
