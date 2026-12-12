package dev.aurora.client.common;

import java.util.ArrayDeque;

/** Clicks per second and frames per second, counted from polled state. */
public final class Counters {
	private final ArrayDeque<Long> leftClicks = new ArrayDeque<Long>();
	private final ArrayDeque<Long> rightClicks = new ArrayDeque<Long>();
	private boolean leftWasDown;
	private boolean rightWasDown;

	private long fpsWindowStart = System.nanoTime();
	private int framesInWindow;
	private int fps;

	/** Call once per rendered frame with the current attack/use key state. */
	public void onFrame(boolean leftDown, boolean rightDown) {
		long now = System.currentTimeMillis();
		if (leftDown && !leftWasDown) leftClicks.addLast(now);
		if (rightDown && !rightWasDown) rightClicks.addLast(now);
		leftWasDown = leftDown;
		rightWasDown = rightDown;
		prune(leftClicks, now);
		prune(rightClicks, now);

		framesInWindow++;
		long t = System.nanoTime();
		if (t - fpsWindowStart >= 1_000_000_000L) {
			fps = Math.round(framesInWindow * 1e9f / (t - fpsWindowStart));
			framesInWindow = 0;
			fpsWindowStart = t;
		}
	}

	private static void prune(ArrayDeque<Long> q, long now) {
		while (!q.isEmpty() && now - q.peekFirst() > 1000) q.removeFirst();
	}

	public int leftCps() {
		prune(leftClicks, System.currentTimeMillis());
		return leftClicks.size();
	}

	public int rightCps() {
		prune(rightClicks, System.currentTimeMillis());
		return rightClicks.size();
	}

	public int fps() {
		return fps;
	}
}
