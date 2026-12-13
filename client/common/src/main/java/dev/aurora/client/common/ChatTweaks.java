package dev.aurora.client.common;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Chat timestamps and repeated-message detection. */
public final class ChatTweaks {
	private String last;
	private long lastAt;
	private int count;

	public String timestamp(boolean twentyFourHour) {
		String pattern = twentyFourHour ? "HH:mm" : "h:mm a";
		return "[" + new SimpleDateFormat(pattern, Locale.ROOT).format(new Date()) + "] ";
	}

	/**
	 * Call once per incoming message with its plain text. Returns how many times in a row
	 * it has arrived (1 for a new message). Repeats more than a minute apart start over.
	 */
	/** End-of-game lines on Hypixel-style minigame servers. */
	private static final java.util.regex.Pattern[] GAME_OVER = {
			java.util.regex.Pattern.compile("^\\s*1st Killer - "),
			java.util.regex.Pattern.compile("^\\s*1st Place - "),
			java.util.regex.Pattern.compile("^\\s*Winners?: "),
			java.util.regex.Pattern.compile("^\\s*Winning Team ?: "),
			java.util.regex.Pattern.compile(" - Damage Dealt - "),
			java.util.regex.Pattern.compile("^\\s*Reward Summary\\s*$"),
	};

	/** True for a chat line that means a minigame just ended. */
	public static boolean gameOver(String plain) {
		for (java.util.regex.Pattern p : GAME_OVER) if (p.matcher(plain).find()) return true;
		return false;
	}

	public int repeatCount(String plain) {
		long now = System.currentTimeMillis();
		if (plain.equals(last) && now - lastAt < 60_000L) {
			count++;
		} else {
			last = plain;
			count = 1;
		}
		lastAt = now;
		return count;
	}
}
