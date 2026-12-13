package dev.aurora.client.common.map;

import dev.aurora.client.common.Canvas;

import java.util.HashMap;
import java.util.Map;

/**
 * Mob faces for the minimap and world map, cut from the game's own mob textures
 * (nothing is copied into Aurora). Each entry gives the face's place in the texture on 26.4 and on 1.8.9.
 * Players use their skin's face and hat layer.
 */
public final class MobFaces {
	private MobFaces() {
	}

	static final class Tex {
		final String path;
		final int u, v, w, h, texW, texH;
		/** Draw the hat/outer layer (+32 across) on top, like player heads. */
		final boolean hat;
		/** A second texture drawn on top at the same spot (enderman eyes). */
		final String overlay;

		Tex(String path, int u, int v, int w, int h, int texW, int texH, boolean hat, String overlay) {
			this.path = path;
			this.u = u;
			this.v = v;
			this.w = w;
			this.h = h;
			this.texW = texW;
			this.texH = texH;
			this.hat = hat;
			this.overlay = overlay;
		}
	}

	private static final Map<String, Tex[]> FACES = new HashMap<String, Tex[]>();
	/** 1.8.9 entity names to the ids above. */
	private static final Map<String, String> LEGACY = new HashMap<String, String>();
	/** Set by the 1.8.9 mod: use the 1.8.9 texture layout. */
	public static boolean legacy;

	private static void put(String id, Tex modern, Tex old) {
		FACES.put(id, new Tex[] {modern, old});
	}

	static {
		put("player", new Tex("player/wide/steve.png", 8, 8, 8, 8, 64, 64, true, null), new Tex("steve.png", 8, 8, 8, 8, 64, 64, true, null));
		put("zombie", new Tex("zombie/zombie.png", 8, 8, 8, 8, 64, 64, true, null), new Tex("zombie/zombie.png", 8, 8, 8, 8, 64, 64, true, null));
		put("husk", new Tex("zombie/husk.png", 8, 8, 8, 8, 64, 64, true, null), null);
		put("drowned", new Tex("zombie/drowned.png", 8, 8, 8, 8, 64, 64, true, null), null);
		put("giant", new Tex("zombie/zombie.png", 8, 8, 8, 8, 64, 64, true, null), new Tex("zombie/zombie.png", 8, 8, 8, 8, 64, 64, true, null));
		put("skeleton", new Tex("skeleton/skeleton.png", 8, 8, 8, 8, 64, 32, false, null), new Tex("skeleton/skeleton.png", 8, 8, 8, 8, 64, 32, false, null));
		put("stray", new Tex("skeleton/stray.png", 8, 8, 8, 8, 64, 32, false, null), null);
		put("wither_skeleton", new Tex("skeleton/wither_skeleton.png", 8, 8, 8, 8, 64, 32, false, null), new Tex("skeleton/wither_skeleton.png", 8, 8, 8, 8, 64, 32, false, null));
		put("bogged", new Tex("skeleton/bogged.png", 8, 8, 8, 8, 64, 32, false, null), null);
		put("parched", new Tex("skeleton/parched.png", 8, 8, 8, 8, 64, 64, false, null), null);
		put("creeper", new Tex("creeper/creeper.png", 8, 8, 8, 8, 64, 32, false, null), new Tex("creeper/creeper.png", 8, 8, 8, 8, 64, 32, false, null));
		put("spider", new Tex("spider/spider.png", 40, 12, 8, 8, 64, 32, false, null), new Tex("spider/spider.png", 40, 12, 8, 8, 64, 32, false, null));
		put("cave_spider", new Tex("spider/cave_spider.png", 40, 12, 8, 8, 64, 32, false, null), new Tex("spider/cave_spider.png", 40, 12, 8, 8, 64, 32, false, null));
		put("enderman", new Tex("enderman/enderman.png", 8, 8, 8, 8, 64, 32, false, "enderman/enderman_eyes.png"), new Tex("enderman/enderman.png", 8, 8, 8, 8, 64, 32, false, "enderman/enderman_eyes.png"));
		put("cow", new Tex("cow/cow_temperate.png", 6, 6, 8, 8, 64, 64, false, null), new Tex("cow/cow.png", 6, 6, 8, 8, 64, 32, false, null));
		put("mooshroom", new Tex("cow/mooshroom_red.png", 6, 6, 8, 8, 64, 64, false, null), new Tex("cow/mooshroom.png", 6, 6, 8, 8, 64, 32, false, null));
		put("pig", new Tex("pig/pig_temperate.png", 8, 8, 8, 8, 64, 64, false, null), new Tex("pig/pig.png", 8, 8, 8, 8, 64, 32, false, null));
		put("sheep", new Tex("sheep/sheep.png", 8, 8, 6, 6, 64, 32, false, null), new Tex("sheep/sheep.png", 8, 8, 6, 6, 64, 32, false, null));
		put("chicken", new Tex("chicken/chicken_temperate.png", 3, 3, 4, 6, 64, 32, false, null), new Tex("chicken.png", 3, 3, 4, 6, 64, 32, false, null));
		put("wolf", new Tex("wolf/wolf.png", 4, 4, 6, 6, 64, 32, false, null), new Tex("wolf/wolf.png", 4, 4, 6, 6, 64, 32, false, null));
		put("villager", new Tex("villager/villager.png", 8, 8, 8, 10, 64, 64, false, null), new Tex("villager/villager.png", 8, 8, 8, 10, 64, 64, false, null));
		put("wandering_trader", new Tex("wandering_trader/wandering_trader.png", 8, 8, 8, 10, 64, 64, false, null), null);
		put("zombie_villager", new Tex("zombie_villager/zombie_villager.png", 8, 8, 8, 10, 64, 64, false, null), new Tex("zombie/zombie_villager.png", 8, 8, 8, 10, 64, 64, false, null));
		put("witch", new Tex("witch/witch.png", 8, 8, 8, 10, 64, 128, false, null), new Tex("witch.png", 8, 8, 8, 10, 64, 128, false, null));
		put("pillager", new Tex("illager/pillager.png", 8, 8, 8, 10, 64, 64, false, null), null);
		put("vindicator", new Tex("illager/vindicator.png", 8, 8, 8, 10, 64, 64, false, null), null);
		put("evoker", new Tex("illager/evoker.png", 8, 8, 8, 10, 64, 64, false, null), null);
		put("illusioner", new Tex("illager/illusioner.png", 8, 8, 8, 10, 64, 64, false, null), null);
		put("iron_golem", new Tex("iron_golem/iron_golem.png", 8, 8, 8, 10, 128, 128, false, null), new Tex("iron_golem.png", 8, 8, 8, 10, 128, 128, false, null));
		put("snow_golem", new Tex("snow_golem/snow_golem.png", 8, 8, 8, 8, 64, 64, false, null), new Tex("snowman.png", 8, 8, 8, 8, 64, 64, false, null));
		put("blaze", new Tex("blaze/blaze.png", 8, 8, 8, 8, 64, 32, false, null), new Tex("blaze.png", 8, 8, 8, 8, 64, 32, false, null));
		put("slime", new Tex("slime/slime.png", 8, 8, 8, 8, 64, 32, false, null), new Tex("slime/slime.png", 8, 8, 8, 8, 64, 32, false, null));
		put("magma_cube", new Tex("slime/magmacube.png", 8, 8, 8, 8, 64, 64, false, null), new Tex("slime/magmacube.png", 8, 8, 8, 8, 64, 32, false, null));
		put("ghast", new Tex("ghast/ghast.png", 32, 32, 32, 32, 128, 64, false, null), new Tex("ghast/ghast.png", 16, 16, 16, 16, 64, 32, false, null));
		put("happy_ghast", new Tex("ghast/happy_ghast.png", 32, 32, 32, 32, 128, 128, false, null), null);
		put("piglin", new Tex("piglin/piglin.png", 8, 8, 10, 8, 64, 64, false, null), null);
		put("piglin_brute", new Tex("piglin/piglin_brute.png", 8, 8, 10, 8, 64, 64, false, null), null);
		put("zombified_piglin", new Tex("piglin/zombified_piglin.png", 8, 8, 10, 8, 64, 64, false, null), new Tex("zombie_pigman.png", 8, 8, 10, 8, 64, 64, false, null));
		put("polar_bear", new Tex("bear/polarbear.png", 7, 7, 7, 7, 128, 64, false, null), null);
		put("cat", new Tex("cat/cat_tabby.png", 5, 5, 5, 4, 64, 32, false, null), new Tex("cat/ocelot.png", 5, 5, 5, 4, 64, 32, false, null));
		put("ocelot", new Tex("cat/ocelot.png", 5, 5, 5, 4, 64, 32, false, null), new Tex("cat/ocelot.png", 5, 5, 5, 4, 64, 32, false, null));
		put("fox", new Tex("fox/fox.png", 7, 11, 8, 6, 48, 32, false, null), null);
		put("bee", new Tex("bee/bee.png", 13, 13, 7, 7, 64, 64, false, null), null);
		put("panda", new Tex("panda/panda.png", 9, 15, 13, 10, 64, 64, false, null), null);
		put("squid", new Tex("squid/squid.png", 12, 12, 12, 16, 64, 32, false, null), new Tex("squid.png", 12, 12, 12, 16, 64, 32, false, null));
		put("glow_squid", new Tex("squid/glow_squid.png", 12, 12, 12, 16, 64, 32, false, null), null);
		put("allay", new Tex("allay/allay.png", 5, 5, 5, 5, 32, 32, false, null), null);
		put("vex", new Tex("illager/vex.png", 5, 5, 5, 5, 32, 32, false, null), null);
		put("warden", new Tex("warden/warden.png", 10, 42, 16, 16, 128, 128, false, null), null);
		put("wither", new Tex("wither/wither.png", 8, 8, 8, 8, 64, 64, false, null), new Tex("wither/wither.png", 8, 8, 8, 8, 64, 64, false, null));
		put("strider", new Tex("strider/strider.png", 16, 16, 16, 14, 64, 128, false, null), null);
		LEGACY.put("Zombie", "zombie");
		LEGACY.put("Skeleton", "skeleton");
		LEGACY.put("Creeper", "creeper");
		LEGACY.put("Spider", "spider");
		LEGACY.put("CaveSpider", "cave_spider");
		LEGACY.put("Enderman", "enderman");
		LEGACY.put("Cow", "cow");
		LEGACY.put("MushroomCow", "mooshroom");
		LEGACY.put("Pig", "pig");
		LEGACY.put("Sheep", "sheep");
		LEGACY.put("Chicken", "chicken");
		LEGACY.put("Wolf", "wolf");
		LEGACY.put("Villager", "villager");
		LEGACY.put("Witch", "witch");
		LEGACY.put("VillagerGolem", "iron_golem");
		LEGACY.put("SnowMan", "snow_golem");
		LEGACY.put("Blaze", "blaze");
		LEGACY.put("Slime", "slime");
		LEGACY.put("LavaSlime", "magma_cube");
		LEGACY.put("Ghast", "ghast");
		LEGACY.put("PigZombie", "zombified_piglin");
		LEGACY.put("Ozelot", "ocelot");
		LEGACY.put("Squid", "squid");
		LEGACY.put("Giant", "giant");
		LEGACY.put("WitherBoss", "wither");
	}

	/** Draws the face for this entity into an s x s square. False if there's no face for it. */
	public static boolean draw(Canvas c, MapEntity e, int x, int y, int s) {
		if (e.kind == MapEntity.PLAYER && e.skin != null) {
			c.texture(e.skin, x, y, s, s, 8, 8, 8, 8, 64, 64);
			c.texture(e.skin, x, y, s, s, 40, 8, 8, 8, 64, 64);
			return true;
		}
		String id = e.type;
		if (id == null) return false;
		if (legacy) id = LEGACY.get(id);
		else if (id.indexOf(':') >= 0) id = id.substring(id.indexOf(':') + 1);
		Tex[] t = id == null ? null : FACES.get(id);
		Tex f = t == null ? null : t[legacy ? 1 : 0];
		if (f == null) return false;
		// Keep the face's shape (some are taller than wide) inside the square.
		int dw = s, dh = s;
		if (f.w > f.h) dh = Math.max(1, Math.round(s * f.h / (float) f.w));
		else if (f.h > f.w) dw = Math.max(1, Math.round(s * f.w / (float) f.h));
		int dx = x + (s - dw) / 2, dy = y + (s - dh) / 2;
		String base = "minecraft:textures/entity/";
		c.texture(base + f.path, dx, dy, dw, dh, f.u, f.v, f.w, f.h, f.texW, f.texH);
		if (f.hat) c.texture(base + f.path, dx, dy, dw, dh, f.u + 32, f.v, f.w, f.h, f.texW, f.texH);
		if (f.overlay != null) c.texture(base + f.overlay, dx, dy, dw, dh, f.u, f.v, f.w, f.h, f.texW, f.texH);
		return true;
	}
}
