package dev.aurora.client.common.map;

/** A player or mob near you, for the minimap and world map. */
public final class MapEntity {
	public static final int PLAYER = 0, HOSTILE = 1, PASSIVE = 2;

	public final int kind;
	/** "minecraft:zombie" on modern versions, the old entity name ("Zombie") on 1.8.9. */
	public final String type;
	/** What's shown under the icon: the player's or mob's name. */
	public final String name;
	public final double x, y, z;
	/** Players: the version's skin texture id. Null for mobs. */
	public final Object skin;

	public MapEntity(int kind, String type, String name, double x, double y, double z, Object skin) {
		this.kind = kind;
		this.type = type;
		this.name = name;
		this.x = x;
		this.y = y;
		this.z = z;
		this.skin = skin;
	}
}
