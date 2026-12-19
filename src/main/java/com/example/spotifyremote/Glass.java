package com.example.spotifyremote;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * "Lavender glass" look (see the HUD reference): capsule panels, glowing lilac rim,
 * top-light to bottom-dark violet body, white text, pink accent and four-point sparkles.
 * Every colour is respected through Glass.alpha (used for the pop animation).
 * To retheme the whole mod, change the constants below.
 */
public final class Glass {
	/** Global opacity multiplier, 0..1. Set by the screen while animating. */
	public static float alpha = 1f;

	// ---- palette ----
	public static final int WHITE = 0xFFFFFF;
	public static final int DIM = 0xE3D9FF;      // secondary text
	public static final int SOFT = 0xB9A8E8;     // hints
	public static final int PINK = 0xFF7BE5;     // accent (active toggles, knob, sparkle core)
	public static final int RIM = 0xE6D4C6FF;
	public static final int BODY_TOP = 0xDCB59BF4;
	public static final int BODY_BOT = 0xDC7656C8;
	public static final int GLOW = 0x0A9D75FF;

	private Glass() {}

	public static int a(int argb) {
		int al = (int) (((argb >>> 24) & 0xFF) * alpha);
		return (al << 24) | (argb & 0xFFFFFF);
	}

	private static int lerp(int c1, int c2, float t) {
		int a = (int) (((c1 >>> 24) & 0xFF) * (1 - t) + ((c2 >>> 24) & 0xFF) * t);
		int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
		int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
		int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int inset(int i, int h, int r) {
		int dy = i < r ? r - i : (i >= h - r ? i - (h - r - 1) : 0);
		if (dy <= 0) return 0;
		double d = dy - 0.5;
		return r - (int) Math.round(Math.sqrt(Math.max(0, r * r - d * d)));
	}

	public static void rounded(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
		roundedV(ctx, x, y, w, h, r, argb, argb);
	}

	/** Rounded rectangle with a vertical colour gradient. */
	public static void roundedV(DrawContext ctx, int x, int y, int w, int h, int r, int top, int bot) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		for (int i = 0; i < h; i++) {
			int c = a(lerp(top, bot, h <= 1 ? 0 : i / (float) (h - 1)));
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

	// ---- text ----
	public static void text(DrawContext ctx, TextRenderer tr, String s, int x, int y, int rgb) {
		int al = (int) (255 * alpha);
		if (al < 12) return;
		ctx.drawTextWithShadow(tr, s, x, y, (al << 24) | (rgb & 0xFFFFFF));
	}

	public static void textCentered(DrawContext ctx, TextRenderer tr, String s, int cx, int y, int rgb) {
		text(ctx, tr, s, cx - tr.getWidth(s) / 2, y, rgb);
	}

	/** Smaller text (scale < 1), x/y are the top-left of the scaled text. */
	public static void textScaled(DrawContext ctx, TextRenderer tr, String s, int x, int y, int rgb, float scale) {
		var m = ctx.getMatrices();
		m.push();
		m.translate(x, y, 0f);
		m.scale(scale, scale, 1f);
		text(ctx, tr, s, 0, 0, rgb);
		m.pop();
	}

	// ---- shapes ----
	/** Capsule / card: soft lilac glow, bright rim, violet body, top sheen. */
	public static void panel(DrawContext ctx, int x, int y, int w, int h, int r) {
		for (int i = 8; i >= 1; i--) {
			rounded(ctx, x - i, y - i, w + i * 2, h + i * 2, r + i, GLOW);
		}
		rounded(ctx, x, y, w, h, r, RIM);
		roundedV(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, BODY_TOP, BODY_BOT);
		roundedV(ctx, x + 3, y + 2, w - 6, Math.max(4, h * 2 / 5), Math.max(2, r - 3), 0x40FFFFFF, 0x00FFFFFF);
	}

	public static void button(DrawContext ctx, int x, int y, int size, boolean hovered) {
		int r = size / 2;
		rounded(ctx, x, y, size, size, r, hovered ? 0xFFFFFFFF : 0xCCE0D3FF);
		roundedV(ctx, x + 1, y + 1, size - 2, size - 2, r - 1,
			hovered ? 0xE8C2A9FA : 0xB89A78E2, hovered ? 0xE88A66D8 : 0xB86B4BC0);
	}

	public static void pill(DrawContext ctx, int x, int y, int w, int h, boolean active, boolean hovered) {
		int r = h / 2;
		rounded(ctx, x, y, w, h, r, active ? 0xFFFFFFFF : (hovered ? 0xCCE0D3FF : 0x99D7C8FF));
		roundedV(ctx, x + 1, y + 1, w - 2, h - 2, r - 1,
			active ? 0xF0CDB8FF : (hovered ? 0x90B096F3 : 0x60A58AF0),
			active ? 0xF09A78E6 : (hovered ? 0x907555CB : 0x606A4BBF));
	}

	/** Four-point star (concave), like the sparkles around the HUD capsules. */
	public static void sparkle(DrawContext ctx, int cx, int cy, int r, int argb) {
		rounded(ctx, cx - r - 1, cy - r - 1, r * 2 + 3, r * 2 + 3, r + 1, 0x14C9AEFF);
		for (int dy = -r; dy <= r; dy++) {
			double t = Math.abs(dy) / (double) r;
			int hw = (int) Math.round(r * Math.pow(1 - Math.pow(t, 2.0 / 3.0), 1.5));
			fill(ctx, cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, argb);
		}
		fill(ctx, cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
	}

	// ---- icons ----
	public static void triangleRight(DrawContext ctx, int x, int cy, int halfH, int len, int rgb) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, x, cy + dy, x + w, cy + dy + 1, 0xFF000000 | rgb);
		}
	}

	public static void triangleLeft(DrawContext ctx, int xRight, int cy, int halfH, int len, int rgb) {
		for (int dy = -halfH; dy <= halfH; dy++) {
			int w = (int) Math.round(len * (1.0 - Math.abs(dy) / (double) (halfH + 1)));
			fill(ctx, xRight - w, cy + dy, xRight, cy + dy + 1, 0xFF000000 | rgb);
		}
	}

	/** Two crossing arrows. */
	public static void iconShuffle(DrawContext ctx, int cx, int cy, int rgb) {
		int c = 0xFF000000 | rgb;
		for (int t = 0; t <= 8; t++) {
			int yy = (int) Math.round(t * 6 / 8.0);
			fill(ctx, cx - 4 + t, cy + 3 - yy, cx - 3 + t, cy + 4 - yy, c);
			fill(ctx, cx - 4 + t, cy - 3 + yy, cx - 3 + t, cy - 2 + yy, c);
		}
		fill(ctx, cx + 2, cy - 4, cx + 5, cy - 3, c);
		fill(ctx, cx + 4, cy - 4, cx + 5, cy - 1, c);
		fill(ctx, cx + 2, cy + 4, cx + 5, cy + 5, c);
		fill(ctx, cx + 4, cy + 2, cx + 5, cy + 5, c);
	}

	/** Loop arrow; one = true adds the "1" dot for repeat-one. */
	public static void iconRepeat(DrawContext ctx, int cx, int cy, int rgb, boolean one) {
		int c = 0xFF000000 | rgb;
		fill(ctx, cx - 4, cy - 3, cx + 4, cy - 2, c);
		fill(ctx, cx - 4, cy + 2, cx + 4, cy + 3, c);
		fill(ctx, cx - 5, cy - 2, cx - 4, cy + 3, c);
		fill(ctx, cx + 4, cy - 2, cx + 5, cy + 3, c);
		fill(ctx, cx + 2, cy - 5, cx + 3, cy, c);   // arrow head
		fill(ctx, cx + 3, cy - 4, cx + 4, cy - 1, c);
		if (one) fill(ctx, cx - 1, cy - 1, cx + 1, cy + 2, c);
	}

	public static void iconMinus(DrawContext ctx, int cx, int cy, int rgb) {
		fill(ctx, cx - 4, cy, cx + 4, cy + 1, 0xFF000000 | rgb);
	}

	public static void iconPlus(DrawContext ctx, int cx, int cy, int rgb) {
		fill(ctx, cx - 4, cy, cx + 4, cy + 1, 0xFF000000 | rgb);
		fill(ctx, cx, cy - 4, cx + 1, cy + 5, 0xFF000000 | rgb);
	}
}
