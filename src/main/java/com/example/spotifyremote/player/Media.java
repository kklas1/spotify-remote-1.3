package com.example.spotifyremote.player;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Single entry point for the rest of the mod. Picks the right backend for this OS. */
public final class Media {
	private static final Backend B = create();
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SpotifyRemote-Worker");
		t.setDaemon(true);
		return t;
	});

	private Media() {}

	private static Backend create() {
		String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		if (os.contains("win")) return new WindowsBackend();
		if (os.contains("mac")) return new MacBackend();
		return new LinuxBackend();
	}

	public static void start() { B.start(); }

	public static Track get() { return B.get(); }

	public static void send(Cmd cmd) { send(cmd, 0); }

	/** Runs off the game thread so Minecraft never stutters. */
	public static void send(Cmd cmd, long arg) {
		B.start();
		WORKER.execute(() -> B.send(cmd, arg));
	}
}
