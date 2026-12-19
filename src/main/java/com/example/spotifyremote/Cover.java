package com.example.spotifyremote;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Loads the album cover (file or URL, any image format) into a 128x128 Minecraft texture. */
public final class Cover {
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SpotifyRemote-Cover");
		t.setDaemon(true);
		return t;
	});
	private static final AtomicInteger COUNTER = new AtomicInteger();

	private static Identifier id;
	private static String loaded = "";
	private static volatile String loading = "";
	private static volatile String failed = "";

	private Cover() {}

	/** Returns the texture if it is ready, otherwise starts loading and returns null. Render thread only. */
	public static Identifier get(String ref) {
		if (ref == null || ref.isEmpty() || ref.equals(failed)) return null;
		if (ref.equals(loaded)) return id;
		if (!ref.equals(loading)) load(ref);
		return null;
	}

	private static void load(String ref) {
		loading = ref;
		IO.execute(() -> {
			try {
				byte[] raw = read(ref);
				BufferedImage src = ImageIO.read(new ByteArrayInputStream(raw));
				if (src == null) throw new IllegalStateException("unsupported image");
				BufferedImage out = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = out.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				g.drawImage(src, 0, 0, 128, 128, null);
				g.dispose();
				ByteArrayOutputStream bo = new ByteArrayOutputStream();
				ImageIO.write(out, "png", bo);
				NativeImage ni = NativeImage.read(new ByteArrayInputStream(bo.toByteArray()));
				MinecraftClient mc = MinecraftClient.getInstance();
				mc.execute(() -> {
					Identifier nid = Identifier.of("spotifyremote", "cover/" + COUNTER.incrementAndGet());
					mc.getTextureManager().registerTexture(nid, new NativeImageBackedTexture(ni));
					Identifier old = id;
					id = nid;
					loaded = ref;
					if (old != null) mc.getTextureManager().destroyTexture(old);
				});
			} catch (Throwable e) {
				failed = ref;
				SpotifyRemoteClient.LOGGER.warn("Cover load failed: {}", e.toString());
			} finally {
				loading = "";
			}
		});
	}

	private static byte[] read(String ref) throws Exception {
		if (ref.startsWith("http://") || ref.startsWith("https://")) return Http.bytes(ref);
		Path p = ref.startsWith("file:") ? Path.of(URI.create(ref)) : Path.of(ref);
		byte[] b = Files.readAllBytes(p);
		if (p.getFileName().toString().startsWith("cover_")) Files.deleteIfExists(p); // temp file from the Windows reader
		return b;
	}
}
