package dev.aurora.client.common;

import java.util.Locale;

/** Features some servers don't allow, turned off automatically while you're on them. */
public final class ServerRules {
	/** Servers whose rules ban freelook (perspective mods). */
	private static final String[] NO_FREELOOK = {"hypixel.net", "hypixel.io"};

	private ServerRules() {
	}

	public static boolean freelookAllowed(String address) {
		return !matches(address, NO_FREELOOK);
	}

	static boolean matches(String address, String[] domains) {
		if (address == null) return false;
		String host = address.trim().toLowerCase(Locale.ROOT);
		int colon = host.lastIndexOf(':');
		if (colon > 0 && host.indexOf(':') == colon) host = host.substring(0, colon);
		if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
		for (String d : domains) if (host.equals(d) || host.endsWith("." + d)) return true;
		return false;
	}
}
