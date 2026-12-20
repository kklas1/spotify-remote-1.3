package com.example.spotifyremote;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Lavender glass music panel: now playing + song search (YT Music / Spotify). Pops in at the top, no blur. */
public class SpotifyScreen extends Screen {
	private static final int W = 300, H = 218, TOP = 8;
	private static final int ROWS = 4, ROW_H = 22;
	private static final long ANIM_NS = 230_000_000L;

	private static MusicSearch.Source source = MusicSearch.Source.YTMUSIC;
	private static volatile List<MusicSearch.Result> ytResults = List.of();
	private static volatile List<MusicSearch.Result> spResults = List.of();
	private volatile String note = "";

	private TextFieldWidget field;
	private long openAt = 0, closeAt = 0;
	private boolean closing = false, animDone = false;
	private int scroll = 0;

	public SpotifyScreen() {
		super(Text.literal("Music"));
	}

	@Override
	public boolean shouldPause() { return false; }

	/** No blur, no darkening. */
	@Override
	public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}

	@Override
	protected void init() {
		NowPlaying.start();
		String old = field != null ? field.getText() : "";
		field = new TextFieldWidget(this.textRenderer, px() + 20, TOP + 102, W - 40, 10, Text.empty());
		field.setDrawsBackground(false);
		field.setMaxLength(80);
		field.setPlaceholder(Text.literal("Search songs, press Enter"));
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
	private int btnX(int i) { return tx() + 64 + i * 32; }
	private int btnY() { return TOP + 52; }
	private int listY() { return TOP + 124; }

	private boolean inCircle(double mx, double my, int x, int y, int size) {
		return Math.hypot(mx - (x + size / 2.0), my - (y + size / 2.0)) <= size / 2.0;
	}

	private boolean inRect(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private List<MusicSearch.Result> current() {
		return source == MusicSearch.Source.YTMUSIC ? ytResults : spResults;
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
		return (s / 60) + ":" + String.format("%02d", s % 60);
	}

	private void drawPanel(DrawContext ctx, int mx, int my, float delta) {
		int px = px(), py = TOP, tx = tx();
		boolean ready = animDone && !closing;
		NowPlaying.State s = NowPlaying.get();

		Glass.panel(ctx, px, py, W, H, 16);

		// ---- cover
		Glass.rounded(ctx, px + 10, py + 10, 60, 60, 6, 0xCCF3ECFF);
		Images.Tex cover = Images.cover(s);
		if (cover != null) {
			Images.drawSquare(ctx, cover, px + 13, py + 13, 54);
		} else {
			Glass.rounded(ctx, px + 28, py + 28, 24, 24, 12, 0xFFEBDDFF);
		}

		// ---- title / artist
		String title, artist;
		if (!NowPlaying.supported()) {
			title = "Music"; artist = "Song info needs Windows (search still works)";
		} else if (s.active() && !s.title().isEmpty()) {
			title = s.title(); artist = s.artist();
		} else {
			title = "Nothing playing"; artist = "Play something in Spotify or YT Music";
		}
		Glass.text(ctx, textRenderer, textRenderer.trimToWidth(title, 210), tx, py + 13, Glass.WHITE);
		Glass.text(ctx, textRenderer, textRenderer.trimToWidth(artist, 210), tx, py + 26, Glass.SOFT);

		// ---- progress
		long total = s.endMs();
		long elapsed = s.posMs() + (s.playing() ? System.currentTimeMillis() - s.fetchedAt() : 0);
		elapsed = Math.max(0, Math.min(elapsed, total));
		Glass.rounded(ctx, tx, py + 42, 210, 4, 2, 0x55FFFFFF);
		if (s.active() && total > 0) {
			Glass.rounded(ctx, tx, py + 42, Math.max(4, (int) (210L * elapsed / total)), 4, 2, 0xFFF3E9FF);
			Glass.text(ctx, textRenderer, fmt(elapsed), tx, py + 57, Glass.SOFT);
			String tot = fmt(total);
			Glass.text(ctx, textRenderer, tot, tx + 210 - textRenderer.getWidth(tot), py + 57, Glass.SOFT);
		}

		// ---- transport
		int by = btnY();
		for (int i = 0; i < 3; i++) Glass.button(ctx, btnX(i), by, 18, ready && inCircle(mx, my, btnX(i), by, 18));
		int cy = by + 9, c0 = btnX(0) + 9, c1 = btnX(1) + 9, c2 = btnX(2) + 9;
		Glass.fill(ctx, c0 - 5, cy - 3, c0 - 3, cy + 4, 0xFFFFFFFF);
		Glass.triangleLeft(ctx, c0 + 5, cy, 3, 8);
		if (s.active() && s.playing()) {
			Glass.fill(ctx, c1 - 4, cy - 4, c1 - 2, cy + 5, 0xFFFFFFFF);
			Glass.fill(ctx, c1 + 2, cy - 4, c1 + 4, cy + 5, 0xFFFFFFFF);
		} else {
			Glass.triangleRight(ctx, c1 - 3, cy, 4, 8);
		}
		Glass.triangleRight(ctx, c2 - 5, cy, 3, 8);
		Glass.fill(ctx, c2 + 3, cy - 3, c2 + 5, cy + 4, 0xFFFFFFFF);

		// ---- source tabs
		int ty = py + 78;
		boolean yt = source == MusicSearch.Source.YTMUSIC;
		Glass.pill(ctx, px + 10, ty, 64, 16, yt, ready && inRect(mx, my, px + 10, ty, 64, 16));
		Glass.pill(ctx, px + 78, ty, 64, 16, !yt, ready && inRect(mx, my, px + 78, ty, 64, 16));
		Glass.textCentered(ctx, textRenderer, "YT Music", px + 42, ty + 4, Glass.WHITE);
		Glass.textCentered(ctx, textRenderer, "Spotify", px + 110, ty + 4, Glass.WHITE);

		// ---- search field
		Glass.field(ctx, px + 10, py + 98, W - 20, 18);
		if (Glass.alpha > 0.95f) field.render(ctx, mx, my, delta);

		// ---- results
		drawResults(ctx, mx, my, ready);

		String n = note;
		if (!n.isEmpty()) Glass.text(ctx, textRenderer, textRenderer.trimToWidth(n, W - 28), px + 14, py + H - 12, 0xFFE3F0);
	}

	private void drawResults(DrawContext ctx, int mx, int my, boolean ready) {
		int px = px(), ly = listY();
		List<MusicSearch.Result> list = current();
		if (list.isEmpty()) {
			boolean yt = source == MusicSearch.Source.YTMUSIC;
			Glass.text(ctx, textRenderer, "Type a song, press Enter", px + 14, ly + 6, Glass.SOFT);
			Glass.text(ctx, textRenderer, yt ? "Click a result: plays in YouTube Music (browser)"
				: "Click a result: opens Spotify Web (Shift = app)", px + 14, ly + 20, Glass.MUTED);
			return;
		}
		scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - ROWS)));
		for (int i = 0; i < ROWS; i++) {
			int idx = scroll + i;
			if (idx >= list.size()) break;
			MusicSearch.Result r = list.get(idx);
			int y = ly + i * ROW_H;
			boolean hov = ready && inRect(mx, my, px + 10, y, W - 20, ROW_H - 1);
			if (hov) Glass.rounded(ctx, px + 10, y, W - 20, ROW_H - 1, 8, 0x40FFFFFF);

			// thumbnail
			Glass.rounded(ctx, px + 13, y + 1, 19, 19, 4, 0xB0F3ECFF);
			Images.Tex t = Images.thumb(r.thumbUrl());
			if (t != null) Images.drawSquare(ctx, t, px + 14, y + 2, 17);

			int durW = r.duration().isEmpty() ? 0 : textRenderer.getWidth(r.duration()) + 6;
			int textW = W - 20 - 28 - 10 - durW;
			Glass.text(ctx, textRenderer, textRenderer.trimToWidth(r.title(), textW), px + 38, y + 3, Glass.WHITE);
			Glass.text(ctx, textRenderer, textRenderer.trimToWidth(r.artist(), textW), px + 38, y + 12, Glass.SOFT);
			if (durW > 0) Glass.text(ctx, textRenderer, r.duration(), px + W - 14 - (durW - 6), y + 7, Glass.MUTED);
		}
	}

	// ------------------------------------------------------------------ input
	private void runSearch() {
		String q = field.getText().trim();
		if (q.isEmpty()) return;
		MusicSearch.Source src = source;
		note = "Searching...";
		Thread t = new Thread(() -> {
			try {
				List<MusicSearch.Result> res = MusicSearch.search(src, q);
				if (src == MusicSearch.Source.YTMUSIC) ytResults = res; else spResults = res;
				scroll = 0;
				note = res.isEmpty() ? "No results" : "";
			} catch (Exception e) {
				note = "Search failed: " + e.getMessage();
			}
		}, "SpotifyRemote-Search");
		t.setDaemon(true);
		t.start();
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (closing || !animDone) return true;
		super.mouseClicked(mx, my, button);
		if (button != 0) return true;
		int px = px(), py = TOP;
		if (!inRect(mx, my, px, py, W, H)) { close(); return true; }

		MediaControl.Action[] acts = { MediaControl.Action.PREVIOUS, MediaControl.Action.PLAY_PAUSE, MediaControl.Action.NEXT };
		String[] msgs = { "Previous track", "Play / Pause", "Next track" };
		for (int i = 0; i < 3; i++) {
			if (inCircle(mx, my, btnX(i), btnY(), 18)) {
				SpotifyRemoteClient.act(acts[i], msgs[i]);
				return true;
			}
		}

		int ty = py + 78;
		if (inRect(mx, my, px + 10, ty, 64, 16)) { source = MusicSearch.Source.YTMUSIC; scroll = 0; note = ""; return true; }
		if (inRect(mx, my, px + 78, ty, 64, 16)) { source = MusicSearch.Source.SPOTIFY; scroll = 0; note = ""; return true; }

		List<MusicSearch.Result> list = current();
		for (int i = 0; i < ROWS; i++) {
			int idx = scroll + i;
			if (idx >= list.size()) break;
			if (inRect(mx, my, px + 10, listY() + i * ROW_H, W - 20, ROW_H - 1)) {
				MusicSearch.Result r = list.get(idx);
				try {
					MusicSearch.open(source, r, Screen.hasShiftDown());
					SpotifyRemoteClient.toast(source == MusicSearch.Source.YTMUSIC ? "Opening in YouTube Music..." : "Opening in Spotify...");
				} catch (Exception e) {
					SpotifyRemoteClient.toast("Could not open browser");
				}
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
		scroll = Math.max(0, Math.min(scroll - (int) Math.signum(vAmount), Math.max(0, current().size() - ROWS)));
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
