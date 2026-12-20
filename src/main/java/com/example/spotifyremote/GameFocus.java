package com.example.spotifyremote;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Brings the Minecraft window back to the front if something (e.g. a browser) stole focus. */
public final class GameFocus {
	private static final ScheduledExecutorService EX = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "SpotifyRemote-Focus");
		t.setDaemon(true);
		return t;
	});

	private GameFocus() {}

	public static void restoreSoon() {
		for (long delay : new long[] { 500, 1500 }) {
			EX.schedule(() -> {
				MinecraftClient mc = MinecraftClient.getInstance();
				mc.execute(() -> {
					long h = mc.getWindow().getHandle();
					if (GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_FOCUSED) == 0) GLFW.glfwFocusWindow(h);
				});
			}, delay, TimeUnit.MILLISECONDS);
		}
	}
}
