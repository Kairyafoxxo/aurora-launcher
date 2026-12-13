package dev.aurora.client.common;

/** Things only version-specific code can do (opening vanilla screens, quitting...). */
public interface Host {
	void openSettings();

	void openHudEditor();

	/** Closes the current Aurora screen, returning to whatever was open before it. */
	void back();

	void openSingleplayer();

	void openMultiplayer();

	void openOptions();

	/** Null when no mod list mod (Mod Menu) is installed. */
	Runnable modsAction();

	void openVanillaTitle();

	void quit();

	/** Sends a chat message as the player (AutoGG). */
	void sendChat(String message);
}
