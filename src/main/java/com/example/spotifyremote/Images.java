package com.example.spotifyremote;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Loads the now-playing cover (from a local PNG) and search thumbnails (from the web) as GUI textures. */
public final class Images {
	public record Tex(Identifier id, int w, int h) {}

	private static final ExecutorService IO = Executors.newFixedThreadPool(3, r -> {
		Thread t = new Thread(r, "SpotifyRemote-Images");
		t.setDaemon(true);
		return t;
	});
	private static final AtomicInteger COUNTER = new AtomicInteger();

	// now-playing cover
	private static Tex coverTex;
	private static String loadedPath = "";
	private static volatile String loadingPath = "";

	// search thumbnails (touched on the render thread only, except the sets)
	private static final Map<String, Tex> thumbs = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Tex> e) {
			if (size() > 40) {
				MinecraftClient.getInstance().getTextureManager().destroyTexture(e.getValue().id());
				return true;
			}
			return false;
		}
	};
	private static final Set<String> loading = ConcurrentHashMap.newKeySet();
	private static final Set<String> failed = new HashSet<>();

	private Images() {}

	public static Tex cover(NowPlaying.State s) {
		if (!s.active() || s.coverPath().isEmpty()) return null;
		String path = s.coverPath();
		if (path.equals(loadedPath)) return coverTex;
		if (!path.equals(loadingPath)) {
			loadingPath = path; // cleared only when the render thread has finished with this load
			IO.execute(() -> {
				Path p = Path.of(path);
				NativeImage ni = null;
				try {
					ni = NativeImage.read(new ByteArrayInputStream(Files.readAllBytes(p)));
				} catch (Throwable e) {
					SpotifyRemoteClient.LOGGER.warn("Cover load failed: {}", e.toString());
				}
				NativeImage img = ni;
				MinecraftClient mc = MinecraftClient.getInstance();
				mc.execute(() -> {
					Tex old = coverTex;
					coverTex = img == null ? null : register(mc, img, "cover/");
					loadedPath = path;
					loadingPath = "";
					if (old != null) mc.getTextureManager().destroyTexture(old.id());
					try { Files.deleteIfExists(p); } catch (Exception ignored) {}
				});
			});
		}
		return null;
	}

	/** Returns the thumbnail if it is loaded, otherwise starts loading it and returns null. */
	public static Tex thumb(String url) {
		if (url == null || url.isEmpty()) return null;
		Tex t = thumbs.get(url);
		if (t != null) return t;
		if (!failed.contains(url) && loading.add(url)) {
			IO.execute(() -> {
				try {
					NativeImage ni = decode(download(url));
					MinecraftClient mc = MinecraftClient.getInstance();
					mc.execute(() -> {
						thumbs.put(url, register(mc, ni, "thumb/"));
						loading.remove(url);
					});
				} catch (Throwable e) {
					SpotifyRemoteClient.LOGGER.warn("Thumbnail failed: {}", e.toString());
					MinecraftClient.getInstance().execute(() -> { failed.add(url); loading.remove(url); });
				}
			});
		}
		return null;
	}

	private static Tex register(MinecraftClient mc, NativeImage ni, String prefix) {
		Identifier id = Identifier.of("spotifyremote", prefix + COUNTER.incrementAndGet());
		int w = ni.getWidth(), h = ni.getHeight();
		mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(ni));
		return new Tex(id, w, h);
	}

	private static byte[] download(String url) throws Exception {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setRequestProperty("User-Agent", "Mozilla/5.0 SpotifyRemote");
		c.setConnectTimeout(8000);
		c.setReadTimeout(10000);
		try (InputStream in = c.getInputStream()) { return in.readAllBytes(); }
	}

	/** PNG decodes directly; JPEG (YouTube thumbnails) goes through ImageIO and is re-encoded as PNG. */
	private static NativeImage decode(byte[] bytes) throws Exception {
		try {
			return NativeImage.read(new ByteArrayInputStream(bytes));
		} catch (Throwable ignored) {}
		BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
		BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
		dst.getGraphics().drawImage(src, 0, 0, null);
		ByteArrayOutputStream bo = new ByteArrayOutputStream();
		ImageIO.write(dst, "png", bo);
		return NativeImage.read(new ByteArrayInputStream(bo.toByteArray()));
	}

	/** Draws the centre square of the texture into a size x size box. */
	public static void drawSquare(DrawContext ctx, Tex t, int x, int y, int size) {
		int side = Math.min(t.w(), t.h());
		float u = (t.w() - side) / 2f, v = (t.h() - side) / 2f;
		RenderSystem.enableBlend();
		RenderSystem.setShaderColor(1f, 1f, 1f, Glass.alpha);
		ctx.drawTexture(t.id(), x, y, size, size, u, v, side, side, t.w(), t.h());
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
	}
}
