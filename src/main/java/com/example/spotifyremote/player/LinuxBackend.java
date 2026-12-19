package com.example.spotifyremote.player;

import com.example.spotifyremote.Config;
import com.example.spotifyremote.SpotifyRemoteClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Linux: uses playerctl (MPRIS). Spotify, Chrome/Chromium/Firefox tabs (YouTube Music, Spotify Web)
 * and most media players are visible to it.  Install with: sudo apt install playerctl
 */
public final class LinuxBackend extends PollingBackend {
	private static final String FORMAT =
		"{{status}}\t{{title}}\t{{artist}}\t{{position}}\t{{mpris:length}}\t{{mpris:artUrl}}\t{{playerName}}";
	private boolean warned = false;

	private String[] cmd(String... args) {
		List<String> l = new ArrayList<>();
		l.add("playerctl");
		String pref = Config.get().linuxPlayer;
		if (pref != null && !pref.isBlank()) l.add("--player=" + pref.trim());
		for (String a : args) l.add(a);
		return l.toArray(new String[0]);
	}

	@Override
	protected Track poll() {
		String out = Exec.run(2000, cmd("metadata", "--format", FORMAT));
		if (out.isEmpty()) {
			if (!warned) {
				warned = true;
				SpotifyRemoteClient.LOGGER.info("No player found (is playerctl installed and something playing?)");
			}
			return Track.NONE;
		}
		String[] p = out.split("\t", -1);
		if (p.length < 7 || p[1].isEmpty()) return Track.NONE;
		boolean playing = p[0].equalsIgnoreCase("Playing");
		long pos = micros(p[3]) / 1000;
		long end = micros(p[4]) / 1000;
		boolean shuffle = Exec.run(1500, cmd("shuffle")).equalsIgnoreCase("On");
		int repeat = switch (Exec.run(1500, cmd("loop")).toLowerCase(Locale.ROOT)) {
			case "track" -> 1;
			case "playlist" -> 2;
			default -> 0;
		};
		return new Track(true, playing, p[1], p[2], pos, end, p[5], p[6], shuffle, repeat, System.currentTimeMillis());
	}

	private static long micros(String s) {
		try {
			return Long.parseLong(s.trim());
		} catch (Exception e) {
			return 0;
		}
	}

	@Override
	protected void exec(Cmd c, long arg) {
		switch (c) {
			case PLAY_PAUSE -> Exec.fire(cmd("play-pause"));
			case NEXT -> Exec.fire(cmd("next"));
			case PREV -> Exec.fire(cmd("previous"));
			case SEEK -> Exec.fire(cmd("position", String.format(Locale.ROOT, "%.2f", arg / 1000.0)));
			case SHUFFLE -> Exec.fire(cmd("shuffle", "Toggle"));
			case REPEAT -> {
				String next = switch (state.repeat()) {
					case 0 -> "Playlist";
					case 2 -> "Track";
					default -> "None";
				};
				Exec.fire(cmd("loop", next));
			}
			case VOL_UP -> Exec.fire(cmd("volume", "0.05+"));
			case VOL_DOWN -> Exec.fire(cmd("volume", "0.05-"));
		}
	}
}
