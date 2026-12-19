package com.example.spotifyremote.player;

/**
 * Snapshot of what is playing right now.
 * repeat: 0 = off, 1 = repeat track, 2 = repeat playlist/all.
 * cover: a file path, file: URL or http(s) URL (empty if none).
 */
public record Track(boolean active, boolean playing, String title, String artist,
					long posMs, long endMs, String cover, String source,
					boolean shuffle, int repeat, long fetchedAt) {

	public static final Track NONE = new Track(false, false, "", "", 0, 0, "", "", false, 0, 0);

	/** Position now, extrapolated since the snapshot was taken. */
	public long elapsed() {
		long e = posMs + (playing ? System.currentTimeMillis() - fetchedAt : 0);
		if (endMs > 0) e = Math.min(e, endMs);
		return Math.max(0, e);
	}
}
