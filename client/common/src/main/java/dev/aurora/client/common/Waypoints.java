package dev.aurora.client.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Waypoints belong to one world (see {@link dev.aurora.client.common.map.WorldStore}, which keeps them in the
 * world's own folder) and each one remembers its dimension.
 */
public final class Waypoints {
	public static final int[] COLORS = {0xFF5B8CFF, 0xFF2FD39A, 0xFFFFB13B, 0xFFEC4899, 0xFFEF4444, 0xFF8B5CF6, 0xFF14B8A6, 0xFFFFFFFF};

	private Waypoints() {
	}

	/** This world's waypoints (empty and unsaved outside a world). */
	public static List<AuroraConfig.Waypoint> all() {
		AuroraCore core = AuroraCore.get();
		dev.aurora.client.common.map.WorldStore w = core == null ? null : core.world();
		return w == null ? new ArrayList<AuroraConfig.Waypoint>() : w.waypoints;
	}

	/** Visible waypoints in the player's current dimension. */
	public static List<AuroraConfig.Waypoint> here(AuroraConfig cfg, GameState s) {
		List<AuroraConfig.Waypoint> out = new ArrayList<AuroraConfig.Waypoint>();
		if (!s.inWorld()) return out;
		for (AuroraConfig.Waypoint w : all()) if (w.visible && s.dimension().equals(w.dimension)) out.add(w);
		return out;
	}

	public static AuroraConfig.Waypoint addHere(AuroraConfig cfg, GameState s) {
		return addAt(s, (int) Math.floor(s.x()), (int) Math.floor(s.y()), (int) Math.floor(s.z()));
	}

	/** Adds "Waypoint n" at a spot in the current dimension (the world map's right-click menu). */
	public static AuroraConfig.Waypoint addAt(GameState s, int x, int y, int z) {
		List<AuroraConfig.Waypoint> list = all();
		int n = list.size() + 1;
		AuroraConfig.Waypoint w = new AuroraConfig.Waypoint("Waypoint " + n, x, y, z, s.dimension(), COLORS[(n - 1) % COLORS.length]);
		list.add(w);
		return w;
	}

	/** Replaces this world's previous "Death" waypoint in the same dimension with one here. */
	public static AuroraConfig.Waypoint addDeath(AuroraConfig cfg, GameState s) {
		List<AuroraConfig.Waypoint> list = all();
		for (java.util.Iterator<AuroraConfig.Waypoint> it = list.iterator(); it.hasNext();) {
			AuroraConfig.Waypoint w = it.next();
			if (DEATH.equals(w.name) && s.dimension().equals(w.dimension)) it.remove();
		}
		AuroraConfig.Waypoint w = new AuroraConfig.Waypoint(DEATH, (int) Math.floor(s.x()), (int) Math.floor(s.y()),
				(int) Math.floor(s.z()), s.dimension(), 0xFFEF4444);
		list.add(w);
		return w;
	}

	public static final String DEATH = "Death";

	public static int nextColor(int color) {
		for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == color) return COLORS[(i + 1) % COLORS.length];
		return COLORS[0];
	}

	public static double distance(GameState s, AuroraConfig.Waypoint w) {
		double dx = w.x + 0.5 - s.x(), dz = w.z + 0.5 - s.z();
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** Yaw (Minecraft convention) the player would face to look at the waypoint. */
	public static float bearing(GameState s, AuroraConfig.Waypoint w) {
		double dx = w.x + 0.5 - s.x(), dz = w.z + 0.5 - s.z();
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/** Wraps an angle to [-180, 180). */
	public static float wrap(float deg) {
		float d = deg % 360f;
		if (d >= 180f) d -= 360f;
		if (d < -180f) d += 360f;
		return d;
	}
}
