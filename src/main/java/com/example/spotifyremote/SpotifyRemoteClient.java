package com.example.spotifyremote;

import com.example.spotifyremote.player.Cmd;
import com.example.spotifyremote.player.Media;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SpotifyRemoteClient implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("spotifyremote");
	private static final String CATEGORY = "key.categories.spotifyremote";

	private static KeyBinding playPause, next, prev, hud;
	public static KeyBinding openPanel;

	@Override
	public void onInitializeClient() {
		playPause = reg("key.spotifyremote.playpause", GLFW.GLFW_KEY_BACKSLASH);
		next = reg("key.spotifyremote.next", GLFW.GLFW_KEY_RIGHT_BRACKET);
		prev = reg("key.spotifyremote.prev", GLFW.GLFW_KEY_LEFT_BRACKET);
		openPanel = reg("key.spotifyremote.panel", GLFW.GLFW_KEY_U);
		hud = reg("key.spotifyremote.hud", GLFW.GLFW_KEY_H);

		if (Config.get().hud) Media.start();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (playPause.wasPressed()) act(Cmd.PLAY_PAUSE, "Play / Pause");
			while (next.wasPressed()) act(Cmd.NEXT, "Next track");
			while (prev.wasPressed()) act(Cmd.PREV, "Previous track");
			while (hud.wasPressed()) {
				Config c = Config.get();
				c.hud = !c.hud;
				if (c.hud) Media.start();
				Hud.toast(c.hud ? "Now-playing HUD on" : "Now-playing HUD off");
			}
			while (openPanel.wasPressed()) {
				if (client.currentScreen == null) client.setScreen(new SpotifyScreen());
			}
		});

		HudRenderCallback.EVENT.register(Hud::render);
	}

	private static KeyBinding reg(String id, int key) {
		return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
	}

	public static void act(Cmd cmd, String message) {
		Hud.toast(message);
		Media.send(cmd);
	}
}
