package com.example.spotifyremote;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Small lavender capsule at the top centre: cover + song title + artist while music is playing. */
public final class Hud {
	public static boolean enabled = true;
	private static float fade = 0f;
	private static long last = System.nanoTime();

	private Hud() {}

	public static void render(DrawContext ctx) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;

		MinecraftClient mc = MinecraftClient.getInstance();
		NowPlaying.State s = NowPlaying.get();
		boolean show = enabled && s.active() && s.playing() && !s.title().isEmpty()
			&& !(mc.currentScreen instanceof SpotifyScreen);
		fade = show ? Math.min(1f, fade + dt * 5f) : Math.max(0f, fade - dt * 5f);
		if (fade <= 0.01f) return;

		String title = mc.textRenderer.trimToWidth(s.title(), 150);
		String artist = mc.textRenderer.trimToWidth(s.artist(), 150);
		int tw = Math.max(mc.textRenderer.getWidth(title), mc.textRenderer.getWidth(artist));
		int h = 30, w = 8 + 24 + 6 + tw + 16;
		int x = (ctx.getScaledWindowWidth() - w) / 2, y = 6;

		Glass.alpha = fade;
		Glass.capsule(ctx, x, y, w, h);

		// cover in a little frame
		Glass.rounded(ctx, x + 8, y + 3, 24, 24, 5, 0xCCF3ECFF);
		Images.Tex cover = Images.cover(s);
		if (cover != null) {
			Images.drawSquare(ctx, cover, x + 10, y + 5, 20);
		} else {
			Glass.rounded(ctx, x + 14, y + 9, 12, 12, 6, 0xFFEBDDFF);
		}

		Glass.text(ctx, mc.textRenderer, title, x + 38, y + 5, Glass.WHITE);
		Glass.text(ctx, mc.textRenderer, artist, x + 38, y + 16, Glass.SOFT);
		Glass.alpha = 1f;
	}
}
