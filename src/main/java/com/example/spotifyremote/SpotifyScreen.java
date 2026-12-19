package com.example.spotifyremote;

import com.example.spotifyremote.player.Cmd;
import com.example.spotifyremote.player.Media;
import com.example.spotifyremote.player.Track;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * Glass music panel: now playing, seek bar, transport / shuffle / repeat / volume, and in-game search.
 *
 * LAYOUT NOTE (for restyling): every position is computed in the small geometry helpers and in
 * drawPanel(). To match a new design, edit those two places plus the colours in Glass.java.
 */
public class SpotifyScreen extends Screen {
	private static final int W = 300, TOP = 8, PW = 200;
	private static final long ANIM_NS = 230_000_000L;

	// button indices in the control row
	private static final int B_SHUFFLE = 0, B_PREV = 1, B_PLAY = 2, B_NEXT = 3, B_REPEAT = 4, B_VOL_DN = 5, B_VOL_UP = 6;
	private static final Cmd[] BTN_CMD = {
		Cmd.SHUFFLE, Cmd.PREV, Cmd.PLAY_PAUSE, Cmd.NEXT, Cmd.REPEAT, Cmd.VOL_DOWN, Cmd.VOL_UP
	};
	private static final String[] BTN_MSG = {
		"Shuffle", "Previous track", "Play / Pause", "Next track", "Repeat", "Volume -", "Volume +"
	};

	private static Search.Source source = Search.Source.SPOTIFY;
	private static volatile List<Search.Result> results = List.of();
	private static volatile String status = "Type a song and press Enter";

	private TextFieldWidget field;
	private long openAt = 0, closeAt = 0;
	private boolean closing = false, animDone = false;

	public SpotifyScreen() {
		super(Text.literal("Music"));
	}

	@Override
	public boolean shouldPause() { return false; }

	/** No blur and no darkening, the game stays fully visible behind the glass. */
	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

	// ------------------------------------------------------------------ lifecycle
	@Override
	protected void init() {
		Media.start();
		String old = field != null ? field.getText() : "";
		field = new TextFieldWidget(this.textRenderer, px() + 18, TOP + 104, W - 36, 10, Text.empty());
		field.setDrawsBackground(false);
		field.setMaxLength(64);
		field.setPlaceholder(Text.literal("Search songs..."));
		field.setText(old);
		this.addSelectableChild(field);
		if (openAt == 0) openAt = System.nanoTime();
	}

	@Override
	public void close() {
		if (closing) return;
		closing = true;
		closeAt = System.nanoTime();
	}

	// ------------------------------------------------------------------ geometry
	private int px() { return (this.width - W) / 2; }
	private int tx() { return px() + 80; }
	private int btnX(int i) { return tx() + 7 + i * 28; }
	private int btnY() { return TOP + 62; }
	private int tabX(int i) { return px() + 10 + i * 64; }
	private int tabY() { return TOP + 88; }
	private int resultY(int i) { return TOP + 122 + i * 14; }

	private int panelH() {
		int n = results.size();
		return n == 0 ? 138 : 122 + n * 14 + 8;
	}

	private boolean inCircle(double mx, double my, int x, int y, int size) {
		return Math.hypot(mx - (x + size / 2.0), my - (y + size / 2.0)) <= size / 2.0;
	}

	private boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ------------------------------------------------------------------ rendering
	private static float easeOutBack(float t) {
		float c1 = 1.70158f, c3 = c1 + 1f, u = t - 1f;
		return 1f + c3 * u * u * u + c1 * u * u;
	}

	@Override
	public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		float scale, alpha;
		if (!closing) {
			float p = Math.min(1f, (now - openAt) / (float) ANIM_NS);
			scale = 0.6f + 0.4f * easeOutBack(p);
			alpha = Math.min(1f, p * 1.6f);
			animDone = p >= 1f;
		} else {
			float q = Math.min(1f, (now - closeAt) / (float) ANIM_NS);
			if (q >= 1f) { this.client.setScreen(null); return; }
			scale = 1f - 0.18f * q * q;
			alpha = 1f - q;
			animDone = false;
		}

		Glass.alpha = alpha;
		var m = ctx.getMatrices();
		m.push();
		m.translate(this.width / 2f, TOP, 0f);
		m.scale(scale, scale, 1f);
		m.translate(-this.width / 2f, -TOP, 0f);
		try {
			drawPanel(ctx, mouseX, mouseY, delta);
		} finally {
			m.pop();
			Glass.alpha = 1f;
		}
	}

	private static String fmt(long ms) {
		long s = Math.max(0, ms / 1000);
		return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
	}

	private static String niceSource(String raw) {
		String l = raw.toLowerCase(Locale.ROOT);
		if (l.isEmpty()) return "";
		if (l.contains("spotify")) return "Spotify";
		if (l.contains("chrome")) return "Chrome";
		if (l.contains("msedge") || l.contains("edge")) return "Edge";
		if (l.contains("firefox")) return "Firefox";
		if (l.contains("brave")) return "Brave";
		if (l.contains("opera")) return "Opera";
		return raw.replace(".exe", "");
	}

	private void drawPanel(DrawContext ctx, int mx, int my, float delta) {
		int px = px(), py = TOP, tx = tx();
		boolean ready = animDone && !closing;
		Track s = Media.get();
		List<Search.Result> rs = results;
		int ph = panelH();

		Glass.panel(ctx, px, py, W, ph, 18);
		Glass.sparkle(ctx, px + W + 9, py + 16, 5, 0xB0E7DBFF);
		Glass.sparkle(ctx, px - 8, py + ph - 14, 4, 0x90E7DBFF);

		// cover
		Glass.rounded(ctx, px + 12, py + 12, 58, 58, 6, 0xCCE9DEFF);
		Identifier cover = s.active() ? Cover.get(s.cover()) : null;
		if (cover != null) {
			RenderSystem.enableBlend();
			RenderSystem.setShaderColor(1f, 1f, 1f, Glass.alpha);
			ctx.drawTexture(cover, px + 14, py + 14, 54, 54, 0f, 0f, 128, 128, 128, 128);
			RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		} else {
			Glass.roundedV(ctx, px + 14, py + 14, 54, 54, 5, 0x80C2A9FA, 0x806B4BC0);
			Glass.rounded(ctx, px + 31, py + 31, 20, 20, 10, 0xFF000000 | Glass.PINK);
		}

		// title / artist
		String title, artist;
		if (s.active()) {
			title = s.title().isEmpty() ? "Unknown" : s.title();
			artist = s.artist();
		} else {
			title = "Nothing playing";
			artist = "Play something in Spotify or YouTube Music";
		}
		Glass.text(ctx, textRenderer, textRenderer.trimToWidth(title, 208), tx, py + 13, Glass.WHITE);
		Glass.text(ctx, textRenderer, textRenderer.trimToWidth(artist, 208), tx, py + 26, Glass.DIM);

		// progress bar (click to seek)
		long total = s.endMs();
		long elapsed = s.elapsed();
		boolean overBar = ready && s.active() && total > 0 && inRect(mx, my, tx, py + 38, PW, 13);
		Glass.rounded(ctx, tx, py + 42, PW, 5, 2, overBar ? 0x70FFFFFF : 0x4CFFFFFF);
		if (s.active() && total > 0) {
			int fw = Math.max(4, (int) (PW * elapsed / total));
			Glass.rounded(ctx, tx, py + 42, fw, 5, 2, 0xFFFFFFFF);
			Glass.rounded(ctx, tx + fw - 3, py + 41, 7, 7, 3, 0xFF000000 | Glass.PINK);
			Glass.text(ctx, textRenderer, fmt(elapsed), tx, py + 51, Glass.DIM);
			String tot = fmt(total);
			Glass.text(ctx, textRenderer, tot, tx + PW - textRenderer.getWidth(tot), py + 51, Glass.DIM);
		}
		if (s.active()) {
			Glass.textCentered(ctx, textRenderer, niceSource(s.source()), tx + PW / 2, py + 51, Glass.SOFT);
		}

		// control row
		int by = btnY();
		for (int i = 0; i < 7; i++) {
			Glass.button(ctx, btnX(i), by, 18, ready && inCircle(mx, my, btnX(i), by, 18));
		}
		int cy = by + 9, wh = 0xFFFFFF;
		int c1 = btnX(B_PREV) + 9, c2 = btnX(B_PLAY) + 9, c3 = btnX(B_NEXT) + 9;
		Glass.fill(ctx, c1 - 5, cy - 3, c1 - 3, cy + 4, 0xFFFFFFFF);
		Glass.triangleLeft(ctx, c1 + 5, cy, 3, 8, wh);
		if (s.active() && s.playing()) {
			Glass.fill(ctx, c2 - 4, cy - 4, c2 - 2, cy + 5, 0xFFFFFFFF);
			Glass.fill(ctx, c2 + 2, cy - 4, c2 + 4, cy + 5, 0xFFFFFFFF);
		} else {
			Glass.triangleRight(ctx, c2 - 3, cy, 4, 8, wh);
		}
		Glass.triangleRight(ctx, c3 - 5, cy, 3, 8, wh);
		Glass.fill(ctx, c3 + 3, cy - 3, c3 + 5, cy + 4, 0xFFFFFFFF);

		int shOn = s.shuffle() ? Glass.PINK : wh;
		int rpOn = s.repeat() != 0 ? Glass.PINK : wh;
		Glass.iconShuffle(ctx, btnX(B_SHUFFLE) + 9, cy, shOn);
		Glass.iconRepeat(ctx, btnX(B_REPEAT) + 9, cy, rpOn, s.repeat() == 1);
		Glass.iconMinus(ctx, btnX(B_VOL_DN) + 9, cy, wh);
		Glass.iconPlus(ctx, btnX(B_VOL_UP) + 9, cy, wh);
		if (s.shuffle()) Glass.rounded(ctx, btnX(B_SHUFFLE) + 7, by + 20, 4, 3, 1, 0xFF000000 | Glass.PINK);
		if (s.repeat() != 0) Glass.rounded(ctx, btnX(B_REPEAT) + 7, by + 20, 4, 3, 1, 0xFF000000 | Glass.PINK);

		// source tabs
		Search.Source[] srcs = Search.Source.values();
		for (int i = 0; i < srcs.length; i++) {
			boolean hov = ready && inRect(mx, my, tabX(i), tabY(), 60, 12);
			Glass.pill(ctx, tabX(i), tabY(), 60, 12, srcs[i] == source, hov);
			Glass.textCentered(ctx, textRenderer, srcs[i].label, tabX(i) + 30, tabY() + 2, Glass.WHITE);
		}

		// search box
		Glass.rounded(ctx, px + 10, py + 100, W - 20, 17, 8, 0x99E0D3FF);
		Glass.roundedV(ctx, px + 11, py + 101, W - 22, 15, 7, 0x8A3C2486, 0x8A2E1B6B);
		if (Glass.alpha > 0.95f) field.render(ctx, mx, my, delta);

		// status or results
		if (rs.isEmpty()) {
			Glass.text(ctx, textRenderer, textRenderer.trimToWidth(status, W - 24), px + 12, py + 123, Glass.DIM);
		} else {
			for (int i = 0; i < rs.size(); i++) {
				Search.Result r = rs.get(i);
				int ry = resultY(i);
				boolean hov = ready && inRect(mx, my, px + 10, ry, W - 20, 14);
				if (hov) Glass.rounded(ctx, px + 10, ry, W - 20, 14, 7, 0x55FFFFFF);
				String line = r.subtitle().isEmpty() ? r.title() : r.title() + " - " + r.subtitle();
				Glass.text(ctx, textRenderer, textRenderer.trimToWidth(line, W - 34), px + 16, ry + 3, Glass.WHITE);
			}
		}
	}

	// ------------------------------------------------------------------ search
	private void runSearch() {
		String q = field.getText().trim();
		if (q.isEmpty()) return;
		Search.Source src = source;
		if (!Search.hasKey(src)) {
			Search.openExternalSearch(src, q);
			status = "No API key in config/spotifyremote.json, opened the normal search instead";
			return;
		}
		status = "Searching...";
		results = List.of();
		Search.run(src, q, r -> {
			if (src != source) return;
			results = r;
			status = r.isEmpty() ? "No results" : "";
		}, e -> {
			if (src == source) status = e;
		});
	}

	// ------------------------------------------------------------------ input
	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (closing || !animDone) return true;
		super.mouseClicked(mx, my, button);
		if (button != 0) return true;
		if (!inRect(mx, my, px(), TOP, W, panelH())) { close(); return true; }

		for (int i = 0; i < 7; i++) {
			if (inCircle(mx, my, btnX(i), btnY(), 18)) {
				SpotifyRemoteClient.act(BTN_CMD[i], BTN_MSG[i]);
				return true;
			}
		}

		Track s = Media.get();
		if (s.active() && s.endMs() > 0 && inRect(mx, my, tx(), TOP + 38, PW, 13)) {
			double ratio = Math.max(0, Math.min(1, (mx - tx()) / PW));
			Media.send(Cmd.SEEK, (long) (ratio * s.endMs()));
			return true;
		}

		Search.Source[] srcs = Search.Source.values();
		for (int i = 0; i < srcs.length; i++) {
			if (inRect(mx, my, tabX(i), tabY(), 60, 12)) {
				source = srcs[i];
				results = List.of();
				status = "Type a song and press Enter";
				return true;
			}
		}

		List<Search.Result> rs = results;
		for (int i = 0; i < rs.size(); i++) {
			if (inRect(mx, my, px() + 10, resultY(i), W - 20, 14)) {
				Search.open(rs.get(i).url());
				Hud.toast("Opening " + rs.get(i).title());
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean keyPressed(int key, int scan, int mods) {
		if (closing) return true;
		if (key == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
		boolean typing = field.isFocused();
		if (typing && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
			runSearch();
			return true;
		}
		if (!typing && SpotifyRemoteClient.openPanel.matchesKey(key, scan)) { close(); return true; }
		return super.keyPressed(key, scan, mods);
	}
}
