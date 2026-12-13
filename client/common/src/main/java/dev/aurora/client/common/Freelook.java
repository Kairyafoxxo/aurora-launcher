package dev.aurora.client.common;

/**
 * Look around without turning: while active, mouse movement turns the camera instead of
 * the player. Version code switches to third person and points the camera here.
 */
public final class Freelook {
	private boolean active;
	private float yaw, pitch;

	public boolean active() {
		return active;
	}

	public float yaw() {
		return yaw;
	}

	public float pitch() {
		return pitch;
	}

	/** Starts from where the player is looking. */
	public void start(float playerYaw, float playerPitch) {
		active = true;
		yaw = playerYaw;
		pitch = playerPitch;
	}

	public void stop() {
		active = false;
	}

	/** Degrees to turn the camera (already scaled from mouse movement); pitch down is positive. */
	public void turn(float dYaw, float dPitch) {
		yaw += dYaw;
		pitch = Math.max(-90f, Math.min(90f, pitch + dPitch));
	}
}
