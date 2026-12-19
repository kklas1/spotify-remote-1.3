package com.example.spotifyremote;

import com.example.spotifyremote.player.Media;
import com.example.spotifyremote.player.Track;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

/** On-screen overlays in the lavender-glass style: action toast and the now-playing capsule. */
public final class Hud {
	private static volatile String toastText = "";
	private static volatile long toastUntil = 0;

	private Hud() {}

	public static void toast(String message) {
		toastText = message;
		toastUntil = System.currentTimeMillis() + 1800;
	}

	public static void render(DrawContext ctx, RenderTickCounter tick) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options.hudHidden || mc.currentScreen instanceof SpotifyScreen) return;
		drawToast(ctx, mc);
		if (Config.get().hud) drawNowPlaying(ctx, mc);
	}

	private static void drawToast(DrawContext ctx, MinecraftClient mc) {
		long left = toastUntil - System.currentTimeMillis();
		if (left <= 0) return;
		TextRenderer tr = mc.textRenderer;
		String text = toastText;
		int w = tr.getWidth(text) + 40, h = 20;
		int x = (ctx.getScaledWindowWidth() - w) / 2;
		int y = 44;
		Glass.alpha = left < 300 ? left / 300f : 1f;
		Glass.panel(ctx, x, y, w, h, 10);
		Glass.rounded(ctx, x + 10, y + 7, 6, 6, 3, 0xFF000000 | Glass.PINK);
		Glass.text(ctx, tr, text, x + 22, y + 6, Glass.WHITE);
		Glass.sparkle(ctx, x + w + 6, y + 10, 4, 0xB0E7DBFF);
		Glass.alpha = 1f;
	}

	private static void drawNowPlaying(DrawContext ctx, MinecraftClient mc) {
		Track t = Media.get();
		if (!t.active() || t.title().isEmpty()) return;
		TextRenderer tr = mc.textRenderer;

		String title = tr.trimToWidth(t.title(), 150);
		String artist = tr.trimToWidth(t.artist(), 190); // drawn at 0.75 scale
		int textW = Math.max(tr.getWidth(title), (int) (tr.getWidth(artist) * 0.75f));
		int h = 28, w = 34 + textW + 16;
		int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
		String corner = Config.get().hudCorner.toLowerCase();
		int x = corner.endsWith("right") ? sw - w - 12 : corner.endsWith("center") ? (sw - w) / 2 : 12;
		int y = corner.startsWith("bottom") ? sh - h - 12 : 8;

		Glass.alpha = t.playing() ? 1f : 0.7f;
		Glass.panel(ctx, x, y, w, h, h / 2);

		// cover with its own rim
		Glass.rounded(ctx, x + 6, y + 4, 20, 20, 4, 0xCCE9DEFF);
		Identifier cover = Cover.get(t.cover());
		if (cover != null) {
			RenderSystem.enableBlend();
			RenderSystem.setShaderColor(1f, 1f, 1f, Glass.alpha);
			ctx.drawTexture(cover, x + 7, y + 5, 18, 18, 0f, 0f, 128, 128, 128, 128);
			RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		} else {
			Glass.rounded(ctx, x + 11, y + 9, 10, 10, 5, 0xFF000000 | Glass.PINK);
		}

		Glass.text(ctx, tr, title, x + 32, y + 4, Glass.WHITE);
		if (!artist.isEmpty()) Glass.textScaled(ctx, tr, artist, x + 32, y + 15, Glass.DIM, 0.75f);

		// thin progress line along the bottom edge of the capsule
		if (t.endMs() > 0) {
			int bx = x + 32, bw = w - 32 - 14;
			int fw = (int) (bw * t.elapsed() / t.endMs());
			Glass.rounded(ctx, bx, y + h - 5, bw, 2, 1, 0x50FFFFFF);
			if (fw > 1) Glass.rounded(ctx, bx, y + h - 5, fw, 2, 1, 0xFF000000 | Glass.PINK);
		}

		Glass.sparkle(ctx, x + w + 7, y + h / 2, 5, 0xB0E7DBFF);
		Glass.sparkle(ctx, x - 6, y + 5, 3, 0x90E7DBFF);
		Glass.alpha = 1f;
	}
}
