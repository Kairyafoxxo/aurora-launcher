package dev.aurora.client.common;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.io.File;
import java.io.FileFilter;

/**
 * Copies new screenshots to the clipboard. Watches the screenshots folder instead of
 * hooking the game, so it works the same on every version.
 */
public final class ScreenshotCopier {
	private final File dir;
	private long newestSeen;
	private long lastPoll;
	private File pending;
	private long pendingSize = -1;

	public ScreenshotCopier(File screenshotsDir) {
		this.dir = screenshotsDir;
		this.newestSeen = newest() == null ? System.currentTimeMillis() : newest().lastModified();
	}

	public static boolean supported() {
		String os = System.getProperty("os.name", "").toLowerCase();
		// AWT and the game's window library don't mix on macOS.
		return !os.contains("mac") && !Boolean.getBoolean("java.awt.headless");
	}

	/** Call every tick. Returns the file name when a screenshot was copied. */
	public String poll(boolean enabled) {
		long now = System.currentTimeMillis();
		if (!enabled || !supported() || now - lastPoll < 500) return null;
		lastPoll = now;
		if (pending != null) {
			// Wait until the file stops growing (the game writes it on another thread).
			long size = pending.length();
			if (size > 0 && size == pendingSize) {
				File f = pending;
				pending = null;
				pendingSize = -1;
				return copy(f) ? f.getName() : null;
			}
			pendingSize = size;
			return null;
		}
		File n = newest();
		if (n != null && n.lastModified() > newestSeen) {
			newestSeen = n.lastModified();
			pending = n;
			pendingSize = n.length();
		}
		return null;
	}

	private File newest() {
		File[] files = dir.listFiles(new FileFilter() {
			public boolean accept(File f) {
				return f.isFile() && f.getName().toLowerCase().endsWith(".png");
			}
		});
		if (files == null) return null;
		File best = null;
		for (File f : files) if (best == null || f.lastModified() > best.lastModified()) best = f;
		return best;
	}

	private static boolean copy(File file) {
		try {
			final Image img = javax.imageio.ImageIO.read(file);
			if (img == null) return false;
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new Transferable() {
				public DataFlavor[] getTransferDataFlavors() {
					return new DataFlavor[] {DataFlavor.imageFlavor};
				}

				public boolean isDataFlavorSupported(DataFlavor f) {
					return DataFlavor.imageFlavor.equals(f);
				}

				public Object getTransferData(DataFlavor f) {
					return img;
				}
			}, null);
			return true;
		} catch (Throwable t) {
			System.err.println("[Aurora] Couldn't copy screenshot: " + t);
			return false;
		}
	}
}
