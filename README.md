# Spotify Remote (Fabric, Minecraft 1.21.1)

Control your music from inside Minecraft — **Spotify app, Spotify Web, YouTube Music** or any media player.

## Features
- Now-playing glass panel (press **U**): cover, title, artist, source app
- Click the progress bar to **seek**
- Play/Pause, Next, Previous, **Shuffle**, **Repeat**, **Volume −/+**
- Small **now-playing HUD** capsule on the game screen (toggle with **H**; `hudCorner` in config: top-left / top-center / top-right / bottom-left / bottom-center / bottom-right)
- Lavender glass UI (capsules, glowing rim, sparkles). All colours live in `Glass.java`.
- Keys: `\` play/pause, `]` next, `[` previous (all rebindable)
- **In-game search** for Spotify and YouTube Music (needs free API keys, see below)

## Platform support
| OS | How it works | Needs |
|----|--------------|-------|
| Windows | System media session (SMTC) via PowerShell. Sees Spotify app and any browser tab (YouTube Music, Spotify Web). | nothing |
| Linux | `playerctl` (MPRIS). Sees Spotify and Chrome/Firefox tabs. | `sudo apt install playerctl` |
| macOS | `nowplaying-cli` if installed (any app incl. browsers), otherwise Spotify desktop via AppleScript. | optional: `brew install nowplaying-cli` |

Shuffle/Repeat only work if the player exposes them (Spotify app does; browser tabs usually don't).

## In-game search setup
A config file is created at `config/spotifyremote.json` on first launch.

- **Spotify**: create a free app at https://developer.spotify.com/dashboard, copy *Client ID* and *Client secret* into `spotifyClientId` / `spotifyClientSecret`.
- **YouTube Music**: create a YouTube Data API v3 key in Google Cloud Console and put it in `youtubeApiKey`.

Clicking a result opens it in the Spotify app (`spotifyOpenMode: "app"`) or on open.spotify.com (`"web"`), or on music.youtube.com.
Without keys, pressing Enter opens the normal Spotify / YouTube Music search instead.

## Build
GitHub: push this folder to a repo. The **build** workflow compiles it; download the jar from
*Actions → latest run → Artifacts*. Push a tag like `v2.0.0` to attach the jar to a GitHub Release.

Local: install JDK 21 and Gradle 8.8, then
```
gradle build
```
The mod jar is `build/libs/spotify-remote-2.0.0.jar` (the `-sources` jar is not the one to install).

Requires Fabric Loader ≥ 0.16 and Fabric API.

## License
MIT
