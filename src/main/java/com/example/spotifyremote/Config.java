package com.example.spotifyremote;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/spotifyremote.json (created on first launch). */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance;

	/** Show the small now-playing pill on the game screen. */
	public boolean hud = true;
	/** top-left, top-center, top-right, bottom-left, bottom-center or bottom-right. */
	public String hudCorner = "top-center";

	/** In-game search: Spotify (free developer app: https://developer.spotify.com/dashboard). */
	public String spotifyClientId = "";
	public String spotifyClientSecret = "";
	/** "app" opens spotify:track:... in the desktop app, "web" opens open.spotify.com in the browser. */
	public String spotifyOpenMode = "app";

	/** In-game search: YouTube Music uses a YouTube Data API v3 key (Google Cloud Console). */
	public String youtubeApiKey = "";

	/** Linux only: restrict playerctl to one player, e.g. "spotify" or "chromium". Empty = automatic. */
	public String linuxPlayer = "";

	private Config() {}

	public static synchronized Config get() {
		if (instance == null) instance = load();
		return instance;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("spotifyremote.json");
	}

	private static Config load() {
		Path f = file();
		try {
			if (Files.exists(f)) {
				Config c = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Config.class);
				if (c != null) return c;
			}
		} catch (Exception e) {
			SpotifyRemoteClient.LOGGER.warn("Bad config, using defaults: {}", e.toString());
		}
		Config c = new Config();
		try {
			Files.createDirectories(f.getParent());
			Files.writeString(f, GSON.toJson(c), StandardCharsets.UTF_8);
		} catch (Exception ignored) {
		}
		return c;
	}
}
