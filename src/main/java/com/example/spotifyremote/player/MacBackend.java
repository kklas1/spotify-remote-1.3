package com.example.spotifyremote.player;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * macOS.
 *  - If `nowplaying-cli` is installed (brew install nowplaying-cli) any app is supported,
 *    including browser tabs (YouTube Music, Spotify Web).
 *  - Otherwise the Spotify desktop app is controlled through AppleScript.
 */
public final class MacBackend extends PollingBackend {
	private static final String[] CLI_PATHS = {
		"/opt/homebrew/bin/nowplaying-cli", "/usr/local/bin/nowplaying-cli"
	};
	private final String cli = findCli();

	private static String findCli() {
		for (String p : CLI_PATHS) if (Files.isExecutable(Path.of(p))) return p;
		return null;
	}

	private static final String SPOTIFY_STATE = """
		if application "Spotify" is running then
			tell application "Spotify"
				if player state is stopped then return "NONE"
				set st to player state as string
				set t to name of current track
				set a to artist of current track
				set d to duration of current track
				set p to player position
				set u to artwork url of current track
				set sh to shuffling
				set rp to repeating
				return st & "||" & t & "||" & a & "||" & d & "||" & p & "||" & u & "||" & sh & "||" & rp
			end tell
		end if
		return "NONE"
		""";

	@Override
	protected Track poll() {
		if (cli != null) return pollCli();
		String out = Exec.run(2500, "osascript", "-e", SPOTIFY_STATE);
		if (out.isEmpty() || out.equals("NONE")) return Track.NONE;
		String[] p = out.split("\\|\\|", -1);
		if (p.length < 8) return Track.NONE;
		return new Track(true, p[0].equalsIgnoreCase("playing"), p[1], p[2],
			ms(p[4]), (long) Double.parseDouble(p[3].replace(',', '.')), p[5], "Spotify",
			p[6].equals("true"), p[7].equals("true") ? 2 : 0, System.currentTimeMillis());
	}

	private Track pollCli() {
		String out = Exec.run(2500, cli, "get", "title", "artist", "duration", "elapsedTime", "playbackRate");
		String[] l = out.split("\n");
		if (l.length < 5 || l[0].equals("null") || l[0].isBlank()) return Track.NONE;
		boolean playing;
		try {
			playing = Double.parseDouble(l[4].trim().replace(',', '.')) > 0;
		} catch (Exception e) {
			playing = false;
		}
		return new Track(true, playing, l[0], l[1].equals("null") ? "" : l[1],
			ms(l[3]), ms(l[2]), "", "Media", false, 0, System.currentTimeMillis());
	}

	private static void osa(String script) {
		Exec.fire("osascript", "-e", script);
	}

	@Override
	protected void exec(Cmd c, long arg) {
		switch (c) {
			case PLAY_PAUSE -> { if (cli != null) Exec.fire(cli, "togglePlayPause"); else osa("tell application \"Spotify\" to playpause"); }
			case NEXT -> { if (cli != null) Exec.fire(cli, "next"); else osa("tell application \"Spotify\" to next track"); }
			case PREV -> { if (cli != null) Exec.fire(cli, "previous"); else osa("tell application \"Spotify\" to previous track"); }
			case SEEK -> {
				String secs = String.format(Locale.ROOT, "%.2f", arg / 1000.0);
				if (cli != null) Exec.fire(cli, "seek", secs);
				else osa("tell application \"Spotify\" to set player position to " + secs);
			}
			case SHUFFLE -> osa("tell application \"Spotify\" to set shuffling to not shuffling");
			case REPEAT -> osa("tell application \"Spotify\" to set repeating to not repeating");
			case VOL_UP -> osa("set volume output volume ((output volume of (get volume settings)) + 6)");
			case VOL_DOWN -> osa("set volume output volume ((output volume of (get volume settings)) - 6)");
		}
	}
}
