package com.example.spotifyremote;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Lavender glass capsules with a soft glow and twinkling sparkles. Everything respects Glass.alpha. */
public final class Glass {
	public static float alpha = 1f;

	public static final int WHITE = 0xFFFFFF;
	public static final int SOFT = 0xEDE4FF;   // secondary text
	public static final int MUTED = 0xCDBDF7;  // hint text

	private Glass() {}

	public static int a(int argb) {
		int al = (int) (((argb >>> 24) & 0xFF) * alpha);
		return (al << 24) | (argb & 0xFFFFFF);
	}

	private static int lerp(int c1, int c2, float t) {
		int a = (int) (((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
		int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
		int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
		int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int inset(int i, int h, int r) {
		int dy = i < r ? r - i : (i >= h - r ? i - (h - r - 1) : 0);
		if (dy <= 0) return 0;
		double d = dy - 0.5;
		return r - (int) Math.round(Math.sqrt(Math.max(0, r * r - d * d)));
	}

	public static void rounded(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
		roundedGrad(ctx, x, y, w, h, r, argb, argb);
	}

	public static void roundedGrad(DrawContext ctx, int x, int y, int w, int h, int r, int top, int bottom) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		for (int i = 0; i < h; i++) {
			int c = a(lerp(top, bottom, h <= 1 ? 0f : i / (float) (h - 1)));
			if ((c >>> 24) == 0) continue;
			int in = inset(i, h, r);
			ctx.fill(x + in, y + i, x + w - in, y + i + 1, c);
		}
	}

	public static void fill(DrawContext ctx, int x1, int y1, int x2, int y2, int argb) {
		argb = a(argb);
		if ((argb >>> 24) == 0) return;
		ctx.fill(x1, y1, x2, y2, argb);
	}

	public static void text(DrawContext ctx, TextRenderer tr, String s, int x, int y, int rgb) {
		int al = (int) (255 * alpha);
		if (al < 12) return;
		ctx.drawTextWithShadow(tr, s, x, y, (al << 24) | (rgb & 0xFFFFFF));
	}

	public static void textCentered(DrawContext ctx, TextRenderer tr, String s, int cx, int y, int rgb) {
		text(ctx, tr, s, cx - tr.getWidth(s) / 2, y, rgb);
	}

	// ------------------------------------------------------------------ shapes
	private static void glow(DrawContext ctx, int x, int y, int w, int h, int r) {
		for (int i = 5; i >= 1; i--) {
			rounded(ctx, x - i, y - i, w + i * 2, h + i * 2, r + i, 0x12B79CFF);
		}
	}

	/** Big glass card (the panel). */
	public static void panel(DrawContext ctx, int x, int y, int w, int h, int r) {
		glow(ctx, x, y, w, h, r);
		rounded(ctx, x, y, w, h, r, 0xE6D8CCFF);                                   // bright lavender rim
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, 0xC6B59BF6, 0xC46A4CCB); // body
		rounded(ctx, x + 5, y + 2, w - 10, Math.max(4, h / 7), Math.max(2, r - 5), 0x24FFFFFF); // sheen
		sparkles(ctx, x, y, w, h);
	}

	/** Small capsule (HUD, toast). Fully rounded ends. */
	public static void capsule(DrawContext ctx, int x, int y, int w, int h) {
		int r = h / 2;
		glow(ctx, x, y, w, h, r);
		rounded(ctx, x, y, w, h, r, 0xE6D8CCFF);
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, 0xC8B59BF6, 0xC66A4CCB);
		rounded(ctx, x + 6, y + 2, w - 12, Math.max(3, h / 3), Math.max(2, r - 5), 0x26FFFFFF);
		sparkles(ctx, x, y, w, h);
	}

	public static void button(DrawContext ctx, int x, int y, int size, boolean hovered) {
		int r = size / 2;
		rounded(ctx, x, y, size, size, r, hovered ? 0xFFF3ECFF : 0xB8DDD0FF);
		roundedGrad(ctx, x + 1, y + 1, size - 2, size - 2, r - 1,
			hovered ? 0xE8BBA2F8 : 0xC8A68CF0, hovered ? 0xE8825FDB : 0xC8694BC9);
	}

	public static void pill(DrawContext ctx, int x, int y, int w, int h, boolean active, boolean hovered) {
		int r = h / 2;
		rounded(ctx, x, y, w, h, r, active ? 0xFFF3ECFF : (hovered ? 0xD0E4D8FF : 0x90D4C4FF));
		roundedGrad(ctx, x + 1, y + 1, w - 2, h - 2, r - 1,
			active ? 0xF4C7ADFF : (hovered ? 0xB0A68CF0 : 0x80A08AE6),
			active ? 0xF49873E8 : (hovered ? 0xB06A4BC9 : 0x806045BD));
	}

	/** Inset dark-violet text field background. */
	public static void field(DrawContext ctx, int x, int y, int w, int h) {
		int r = h / 2;
		rounded(ctx, x, y, w, h, r, 0x8CD4C4FF);
		rounded(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, 0x80301A66);
	}

	// ------------------------------------------------------------------ sparkles
	public static void sparkles(DrawContext ctx, int x, int y, int w, int h) {
		double t = System.currentTimeMillis() / 450.0;
		star(ctx, x - 9, y + h / 2, 4, (float) (0.75 + 0.25 * Math.sin(t)));
		star(ctx, x + w + 9, y + h / 2 - 2, 4, (float) (0.75 + 0.25 * Math.sin(t + 1.9)));
		star(ctx, x + w + 4, y + h / 2 + 9, 2, (float) (0.7 + 0.3 * Math.sin(t + 3.3)));
	}

	private static void star(DrawContext ctx, int cx, int cy, int r, float k) {
		int al = Math.max(0, Math.min(255, (int) (255 * k)));
		int core = (al << 24) | 0xF3EBFF;
		int halo = ((int) (al * 0.25f) << 24) | 0xB79CFF;
		fill(ctx, cx - 2, cy - 2, cx + 3, cy + 3, halo);
		fill(ctx, cx - r, cy, cx + r + 1, cy + 1, core);
		fill(ctx, cx, cy - r, cx + 1, cy + r + 1, core);
		fill(ctx, cx - 1, cy - 1, cx + 2, cy + 2, core);
	}

	// ------------------------------------------------------------------ icons
	public static void triangleRight(DrawContext ctx, int x, int cy, int halfH, int len) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, x, cy + dy, x + w, cy + dy + 1, 0xFFFFFFFF);
		}
	}

	public static void triangleLeft(DrawContext ctx, int xRight, int cy, int halfH, int len) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, xRight - w, cy + dy, xRight, cy + dy + 1, 0xFFFFFFFF);
		}
	}
}
