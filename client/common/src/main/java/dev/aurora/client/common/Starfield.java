package dev.aurora.client.common;

import java.util.Random;

/**
 * The moving starfield behind Aurora's title screen: three depth layers that drift and
 * follow the mouse a little, twinkling stars, and the occasional shooting star.
 * Positions are kept as fractions of the screen so resizing never reshuffles the sky.
 */
public final class Starfield {
	private static final int COUNT = 220;
	/** Per layer: share of stars, parallax depth (gui px), drift (screen widths per second). */
	private static final float[] SHARE = {0.58f, 0.32f, 0.10f};
	private static final float[] DEPTH = {4f, 9f, 18f};
	private static final float[] DRIFT = {0.0012f, 0.0026f, 0.005f};

	private final float[] x = new float[COUNT], y = new float[COUNT], alpha = new float[COUNT], speed = new float[COUNT], phase = new float[COUNT];
	private final int[] layer = new int[COUNT];
	private final boolean[] tinted = new boolean[COUNT];
	private final Random random = new Random(26);
	private final long start = System.nanoTime();

	private float easedX, easedY;
	private long lastFrame;

	// Shooting star
	private boolean shooting;
	private float sx, sy, svx, svy, sLife, sAge;
	private float nextShot = 2.5f;

	public Starfield() {
		for (int i = 0; i < COUNT; i++) {
			float r = random.nextFloat();
			layer[i] = r < SHARE[0] ? 0 : r < SHARE[0] + SHARE[1] ? 1 : 2;
			x[i] = random.nextFloat();
			y[i] = random.nextFloat();
			alpha[i] = 0.3f + random.nextFloat() * 0.5f + layer[i] * 0.1f;
			speed[i] = 0.6f + random.nextFloat() * 1.6f;
			phase[i] = random.nextFloat() * 6.283f;
			tinted[i] = random.nextFloat() < 0.12f;
		}
	}

	/** Draws the sky. Pass the mouse position for parallax; accent tints a few stars and the shooting star's tail. */
	public void draw(Canvas c, int sw, int sh, int mouseX, int mouseY, int accent) {
		long now = System.nanoTime();
		float t = (now - start) / 1e9f;
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;

		float mx = sw > 0 ? mouseX / (float) sw * 2f - 1f : 0, my = sh > 0 ? mouseY / (float) sh * 2f - 1f : 0;
		float k = 1f - (float) Math.pow(0.002, dt);
		easedX += (mx - easedX) * k;
		easedY += (my - easedY) * k;

		// Stars are drawn at half a gui pixel so they stay small on any GUI scale.
		c.pushScale(0.5f);
		int w2 = sw * 2, h2 = sh * 2;
		for (int i = 0; i < COUNT; i++) {
			int l = layer[i];
			float px = (x[i] - t * DRIFT[l]) % 1f;
			if (px < 0) px += 1f;
			float fx = px * (sw + 20) - 10 - easedX * DEPTH[l];
			float fy = y[i] * (sh + 20) - 10 - easedY * DEPTH[l];
			float tw = 0.7f + 0.3f * (float) Math.sin(t * speed[i] + phase[i]);
			int a = Math.round(255 * Math.min(1f, alpha[i] * tw));
			int base = tinted[i] ? accent : 0xFFEBF0FF;
			int color = Colors.withAlpha(base, a);
			int X = Math.round(fx * 2), Y = Math.round(fy * 2);
			int size = l == 2 ? 2 : 1;
			if (X < -4 || Y < -4 || X > w2 + 4 || Y > h2 + 4) continue;
			if (l == 2) c.fill(X - 1, Y - 1, X + size + 1, Y + size + 1, Colors.withAlpha(base, a / 6)); // soft halo
			c.fill(X, Y, X + size, Y + size, color);
		}

		// Shooting star: a bright head with a tail fading into the accent.
		if (!shooting && t > nextShot) {
			shooting = true;
			sAge = 0;
			sLife = 0.8f + random.nextFloat() * 0.4f;
			sx = sw * (0.35f + random.nextFloat() * 0.7f);
			sy = -10;
			double ang = Math.PI * (0.72 + random.nextFloat() * 0.12);
			float spd = sw * (0.7f + random.nextFloat() * 0.4f);
			svx = (float) Math.cos(ang) * spd;
			svy = (float) Math.sin(ang) * spd;
			nextShot = t + 5f + random.nextFloat() * 7f;
		}
		if (shooting) {
			sAge += dt;
			if (sAge > sLife) {
				shooting = false;
			} else {
				float hx = sx + svx * sAge, hy = sy + svy * sAge;
				float fade = Math.min(1f, sAge / 0.12f) * Math.min(1f, (sLife - sAge) / 0.3f);
				float len = (float) Math.hypot(svx, svy);
				int steps = 26;
				for (int s = 0; s < steps; s++) {
					float f = s / (float) steps;
					float tx = hx - svx / len * f * 60, ty = hy - svy / len * f * 60;
					int col = Colors.mix(0xFFFFFFFF, accent, Math.min(1f, f * 2.2f));
					int a = Math.round(255 * fade * (1f - f) * (s == 0 ? 1f : 0.75f));
					int X = Math.round(tx * 2), Y = Math.round(ty * 2);
					int sz = s < 3 ? 2 : 1;
					c.fill(X, Y, X + sz, Y + sz, Colors.withAlpha(col, a));
				}
			}
		}
		c.popScale();
	}
}
