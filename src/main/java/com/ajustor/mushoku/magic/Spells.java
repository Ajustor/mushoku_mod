package com.ajustor.mushoku.magic;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Les sorts du roman, rangés par école puis par rang. */
public final class Spells {
	private static final Map<String, Spell> ALL = new LinkedHashMap<>();

	// Eau
	public static final Spell WATER_BALL = add("water_ball", Element.WATER, SpellRank.BEGINNER, SpellForm.BALL, 1, 8, 10);
	public static final Spell WATERFALL = add("waterfall", Element.WATER, SpellRank.INTERMEDIATE, SpellForm.RAIN, 2, 30, 40);
	public static final Spell ICE_LANCE = add("ice_lance", Element.WATER, SpellRank.ADVANCED, SpellForm.LANCE, 3, 45, 30);
	public static final Spell CUMULONIMBUS = add("cumulonimbus", Element.WATER, SpellRank.SAINT, SpellForm.STORM, 4, 160, 600);
	public static final Spell LIGHTNING = add("lightning", Element.WATER, SpellRank.KING, SpellForm.BOLT, 5, 140, 200);
	public static final Spell MIST = add("mist", Element.WATER, SpellRank.INTERMEDIATE, SpellForm.RAIN, 2, 30, 120);
	public static final Spell FROST_NOVA = add("frost_nova", Element.WATER, SpellRank.ADVANCED, SpellForm.BURST, 3, 60, 80);
	public static final Spell ELECTRIC = add("electric", Element.WATER, SpellRank.ADVANCED, SpellForm.BOLT, 3, 24, 60);
	// Feu
	public static final Spell FIREBALL = add("fireball", Element.FIRE, SpellRank.BEGINNER, SpellForm.BALL, 1, 10, 10);
	public static final Spell FLAME_BURST = add("flame_burst", Element.FIRE, SpellRank.INTERMEDIATE, SpellForm.BURST, 2, 30, 40);
	public static final Spell FIRE_WALL = add("fire_wall", Element.FIRE, SpellRank.INTERMEDIATE, SpellForm.WALL, 2, 35, 80);
	public static final Spell EXODUS_FLAME = add("exodus_flame", Element.FIRE, SpellRank.ADVANCED, SpellForm.BURST, 3, 70, 80);
	/** Flash Over, sort de feu de rang Saint : une flamme aveuglante qui embrase tout un quartier. */
	public static final Spell FLASH_OVER = add("flash_over", Element.FIRE, SpellRank.SAINT, SpellForm.BURST, 4, 110, 160);
	// Terre
	public static final Spell STONE_BULLET = add("stone_bullet", Element.EARTH, SpellRank.BEGINNER, SpellForm.BALL, 1, 8, 10);
	public static final Spell STONE_CANNON = add("stone_cannon", Element.EARTH, SpellRank.INTERMEDIATE, SpellForm.LANCE, 2, 25, 20);
	public static final Spell EARTH_WALL = add("earth_wall", Element.EARTH, SpellRank.INTERMEDIATE, SpellForm.WALL, 2, 25, 60);
	public static final Spell QUAGMIRE = add("quagmire", Element.EARTH, SpellRank.ADVANCED, SpellForm.MIRE, 3, 50, 100);
	// Vent
	public static final Spell AIR_SLASH = add("air_slash", Element.WIND, SpellRank.BEGINNER, SpellForm.BALL, 1, 8, 10);
	public static final Spell GALE = add("gale", Element.WIND, SpellRank.INTERMEDIATE, SpellForm.BURST, 2, 25, 40);
	public static final Spell TORNADO = add("tornado", Element.WIND, SpellRank.ADVANCED, SpellForm.RAIN, 3, 55, 100);
	/** Violent Storm, sort de vent de rang Saint : une tempête bien plus large et plus longue que la Tornade. */
	public static final Spell VIOLENT_STORM = add("violent_storm", Element.WIND, SpellRank.SAINT, SpellForm.RAIN, 4, 100, 180);
	// Guérison, barrière, purification
	public static final Spell HEALING = add("healing", Element.HEALING, SpellRank.BEGINNER, SpellForm.HEAL, 1, 12, 20);
	public static final Spell GREATER_HEALING = add("greater_healing", Element.HEALING, SpellRank.INTERMEDIATE, SpellForm.HEAL, 2, 30, 40);
	public static final Spell SAINT_HEALING = add("saint_healing", Element.HEALING, SpellRank.SAINT, SpellForm.HEAL, 4, 90, 200);
	public static final Spell MAGIC_SHIELD = add("magic_shield", Element.BARRIER, SpellRank.BEGINNER, SpellForm.SHIELD, 1, 15, 100);
	public static final Spell HOLY_WARD = add("holy_ward", Element.BARRIER, SpellRank.INTERMEDIATE, SpellForm.SHIELD, 2, 35, 200);
	/** La magie de perturbation de Rudeus : elle défait les sorts adverses autour du mage. */
	public static final Spell DISTURB_MAGIC = add("disturb_magic", Element.BARRIER, SpellRank.ADVANCED, SpellForm.SHIELD, 3, 30, 60);
	public static final Spell DETOXIFICATION = add("detoxification", Element.DETOX, SpellRank.BEGINNER, SpellForm.CLEANSE, 1, 10, 40);

	/** Ce qu'enseigne le manuel de magie : un sort débutant de chaque école d'attaque, et les soins. */
	public static final List<Spell> TEXTBOOK = List.of(WATER_BALL, FIREBALL, STONE_BULLET, AIR_SLASH, HEALING);

	private Spells() {
	}

	private static Spell add(String id, Element element, SpellRank rank, SpellForm form, int power, float cost, int cooldown) {
		Spell spell = new Spell(id, element, rank, form, power, cost, cooldown, rank.chantTicks(), null);
		ALL.put(id, spell);
		return spell;
	}

	public static Optional<Spell> get(String id) {
		return Optional.ofNullable(ALL.get(id));
	}

	public static Collection<Spell> all() {
		return Collections.unmodifiableCollection(ALL.values());
	}
}
