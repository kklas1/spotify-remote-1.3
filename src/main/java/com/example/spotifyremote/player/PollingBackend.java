package com.example.spotifyremote.player;

import com.example.spotifyremote.SpotifyRemoteClient;

/** Shared loop for backends that poll a command-line tool once per second (macOS, Linux). */
abstract class PollingBackend extends Backend {
	private volatile boolean running;
	private volatile boolean kick;
	private Thread thread;

	protected abstract Track poll();

	protected abstract void exec(Cmd cmd, long arg);

	@Override
	public synchronized void start() {
		if (running) return;
		running = true;
		thread = new Thread(this::loop, "SpotifyRemote-Poll");
		thread.setDaemon(true);
		thread.start();
	}

	@Override
	public synchronized void stop() {
		running = false;
		if (thread != null) thread.interrupt();
		thread = null;
		state = Track.NONE;
	}

	@Override
	public void send(Cmd cmd, long arg) {
		try {
			exec(cmd, arg);
		} catch (Throwable e) {
			SpotifyRemoteClient.LOGGER.warn("Could not send {}: {}", cmd, e.toString());
		}
		kick = true;
	}

	private void loop() {
		try {
			while (running) {
				try {
					state = poll();
				} catch (Throwable e) {
					state = Track.NONE;
				}
				for (int i = 0; i < 10 && running; i++) {
					Thread.sleep(100);
					if (kick) {
						kick = false;
						Thread.sleep(250); // let the player apply the command
						break;
					}
				}
			}
		} catch (InterruptedException ignored) {
		}
	}

	protected static long ms(String seconds) {
		try {
			return (long) (Double.parseDouble(seconds.trim().replace(',', '.')) * 1000);
		} catch (Exception e) {
			return 0;
		}
	}
}
