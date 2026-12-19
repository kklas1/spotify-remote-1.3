package com.example.spotifyremote.player;

/** One implementation per operating system. */
public abstract class Backend {
	protected volatile Track state = Track.NONE;

	public Track get() { return state; }

	public abstract void start();

	public abstract void stop();

	public abstract void send(Cmd cmd, long arg);
}
