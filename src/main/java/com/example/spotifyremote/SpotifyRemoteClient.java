package com.example.spotifyremote;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SpotifyRemoteClient implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("spotifyremote");
	private static final String CATEGORY = "key.categories.spotifyremote";

	private static KeyBinding playPause, next, prev, toggleHud;
	public static KeyBinding openPanel;

	private static volatile String toastText = "";
	private static volatile long toastUntil = 0;

	@Override
	public void onInitializeClient() {
		System.setProperty("java.awt.headless", "true"); // for thumbnail decoding (ImageIO)
		Config.load();
		playPause = reg("key.spotifyremote.playpause", GLFW.GLFW_KEY_BACKSLASH);
		next = reg("key.spotifyremote.next", GLFW.GLFW_KEY_RIGHT_BRACKET);
		prev = reg("key.spotifyremote.prev", GLFW.GLFW_KEY_LEFT_BRACKET);
		openPanel = reg("key.spotifyremote.panel", GLFW.GLFW_KEY_U);
		toggleHud = reg("key.spotifyremote.hud", GLFW.GLFW_KEY_H);

		NowPlaying.start();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (playPause.wasPressed()) act(MediaControl.Action.PLAY_PAUSE, "Play / Pause");
			while (next.wasPressed()) act(MediaControl.Action.NEXT, "Next track");
			while (prev.wasPressed()) act(MediaControl.Action.PREVIOUS, "Previous track");
			while (toggleHud.wasPressed()) {
				Config.hud = !Config.hud;
				Config.save();
				toast("Now-playing HUD: " + (Config.hud ? "on" : "off"));
			}
			while (openPanel.wasPressed()) {
				if (client.currentScreen == null) client.setScreen(new SpotifyScreen());
			}
		});

		HudRenderCallback.EVENT.register((ctx, tick) -> {
			Hud.render(ctx);
			renderToast(ctx);
		});
	}

	private static KeyBinding reg(String id, int key) {
		return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
	}

	public static void toast(String message) {
		toastText = message;
		toastUntil = System.currentTimeMillis() + 1800;
	}

	/** Sends the OS media key: controls Spotify, Spotify Web and YouTube Music alike. */
	public static void act(MediaControl.Action action, String message) {
		toast(message);
		MediaControl.send(action);
	}

	private static void renderToast(DrawContext ctx) {
		long left = toastUntil - System.currentTimeMillis();
		if (left <= 0) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.currentScreen instanceof SpotifyScreen) return;
		String text = toastText;
		int w = mc.textRenderer.getWidth(text) + 30, h = 20;
		int x = (ctx.getScaledWindowWidth() - w) / 2, y = 42;
		Glass.alpha = left < 300 ? left / 300f : 1f;
		Glass.capsule(ctx, x, y, w, h);
		Glass.text(ctx, mc.textRenderer, text, x + 15, y + 6, Glass.WHITE);
		Glass.alpha = 1f;
	}
}
