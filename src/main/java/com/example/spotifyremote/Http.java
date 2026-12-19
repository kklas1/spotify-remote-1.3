package com.example.spotifyremote;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Minimal HTTP helper (plain java.base so it works in Mojang's trimmed Java runtime). */
final class Http {
	private Http() {}

	static String text(String method, String url, Map<String, String> headers, String body) throws IOException {
		return new String(raw(method, url, headers, body), StandardCharsets.UTF_8);
	}

	static byte[] bytes(String url) throws IOException {
		return raw("GET", url, Map.of("User-Agent", "SpotifyRemote-Minecraft-Mod"), null);
	}

	private static byte[] raw(String method, String url, Map<String, String> headers, String body) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setRequestMethod(method);
		c.setConnectTimeout(8000);
		c.setReadTimeout(10000);
		for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
		if (body != null) {
			c.setDoOutput(true);
			try (OutputStream o = c.getOutputStream()) {
				o.write(body.getBytes(StandardCharsets.UTF_8));
			}
		}
		int code = c.getResponseCode();
		if (code >= 400) throw new IOException("HTTP " + code);
		try (InputStream in = c.getInputStream()) {
			return in.readAllBytes();
		}
	}
}
