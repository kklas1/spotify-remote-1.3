package com.example.spotifyremote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** In-game song search for Spotify and YouTube Music. Results are opened in the matching app/site. */
public final class Search {
	public enum Source {
		SPOTIFY("Spotify"), YT_MUSIC("YT Music");
		public final String label;
		Source(String label) { this.label = label; }
	}

	public record Result(String title, String subtitle, String url) {}

	private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SpotifyRemote-Search");
		t.setDaemon(true);
		return t;
	});

	private static String spToken = "";
	private static long spExpires = 0;

	private Search() {}

	public static boolean hasKey(Source s) {
		Config c = Config.get();
		return s == Source.SPOTIFY
			? !c.spotifyClientId.isBlank() && !c.spotifyClientSecret.isBlank()
			: !c.youtubeApiKey.isBlank();
	}

	public static void run(Source s, String q, Consumer<List<Result>> ok, Consumer<String> fail) {
		EX.execute(() -> {
			try {
				ok.accept(s == Source.SPOTIFY ? spotify(q) : youtube(q));
			} catch (Exception e) {
				fail.accept("Search failed: " + e.getMessage());
			}
		});
	}

	/** Opens a result (this may bring Spotify / the browser to the front). */
	public static void open(String url) {
		try {
			Util.getOperatingSystem().open(URI.create(url));
		} catch (Exception e) {
			SpotifyRemoteClient.LOGGER.warn("Could not open {}: {}", url, e.toString());
		}
	}

	/** Used when no API key is configured: let the real app/site do the search. */
	public static void openExternalSearch(Source s, String q) {
		String enc = enc(q);
		open(s == Source.SPOTIFY ? "spotify:search:" + enc : "https://music.youtube.com/search?q=" + enc);
	}

	private static String enc(String q) {
		return URLEncoder.encode(q, StandardCharsets.UTF_8).replace("+", "%20");
	}

	// ------------------------------------------------------------------ Spotify
	private static synchronized String spotifyToken(Config c) throws Exception {
		if (!spToken.isEmpty() && System.currentTimeMillis() < spExpires) return spToken;
		String basic = Base64.getEncoder().encodeToString(
			(c.spotifyClientId + ":" + c.spotifyClientSecret).getBytes(StandardCharsets.UTF_8));
		String res = Http.text("POST", "https://accounts.spotify.com/api/token",
			Map.of("Authorization", "Basic " + basic, "Content-Type", "application/x-www-form-urlencoded"),
			"grant_type=client_credentials");
		JsonObject j = JsonParser.parseString(res).getAsJsonObject();
		spToken = j.get("access_token").getAsString();
		spExpires = System.currentTimeMillis() + (j.get("expires_in").getAsLong() - 60) * 1000;
		return spToken;
	}

	private static List<Result> spotify(String q) throws Exception {
		Config c = Config.get();
		String token = spotifyToken(c);
		String res = Http.text("GET", "https://api.spotify.com/v1/search?type=track&limit=6&q=" + enc(q),
			Map.of("Authorization", "Bearer " + token), null);
		JsonArray items = JsonParser.parseString(res).getAsJsonObject()
			.getAsJsonObject("tracks").getAsJsonArray("items");
		boolean web = c.spotifyOpenMode.equalsIgnoreCase("web");
		List<Result> out = new ArrayList<>();
		for (JsonElement e : items) {
			JsonObject o = e.getAsJsonObject();
			StringBuilder artists = new StringBuilder();
			for (JsonElement a : o.getAsJsonArray("artists")) {
				if (artists.length() > 0) artists.append(", ");
				artists.append(a.getAsJsonObject().get("name").getAsString());
			}
			String id = o.get("id").getAsString();
			out.add(new Result(o.get("name").getAsString(), artists.toString(),
				web ? "https://open.spotify.com/track/" + id : "spotify:track:" + id));
		}
		return out;
	}

	// ------------------------------------------------------------------ YouTube Music
	private static List<Result> youtube(String q) throws Exception {
		Config c = Config.get();
		String res = Http.text("GET",
			"https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoCategoryId=10&maxResults=6"
				+ "&q=" + enc(q) + "&key=" + enc(c.youtubeApiKey), Map.of(), null);
		JsonArray items = JsonParser.parseString(res).getAsJsonObject().getAsJsonArray("items");
		List<Result> out = new ArrayList<>();
		for (JsonElement e : items) {
			JsonObject o = e.getAsJsonObject();
			JsonObject sn = o.getAsJsonObject("snippet");
			String id = o.getAsJsonObject("id").get("videoId").getAsString();
			out.add(new Result(unescape(sn.get("title").getAsString()),
				unescape(sn.get("channelTitle").getAsString()), "https://music.youtube.com/watch?v=" + id));
		}
		return out;
	}

	private static String unescape(String s) {
		return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
			.replace("&lt;", "<").replace("&gt;", ">");
	}
}
