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
