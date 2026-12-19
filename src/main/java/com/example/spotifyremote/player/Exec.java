package com.example.spotifyremote.player;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Tiny helper to run a command and read its output. Returns "" on any failure. */
final class Exec {
	private Exec() {}

	static String run(long timeoutMs, String... cmd) {
		try {
			Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
			p.getOutputStream().close();
			if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
				p.destroyForcibly();
				return "";
			}
			if (p.exitValue() != 0) return "";
			return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
		} catch (Exception e) {
			return "";
		}
	}

	/** Fire and forget. */
	static void fire(String... cmd) {
		try {
			Process p = new ProcessBuilder(cmd).start();
			p.getOutputStream().close();
		} catch (Exception ignored) {
		}
	}
}
