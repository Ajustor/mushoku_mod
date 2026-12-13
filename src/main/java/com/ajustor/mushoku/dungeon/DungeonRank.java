package com.ajustor.mushoku.dungeon;

import com.ajustor.mushoku.monster.Beast;

/**
 * Le rang d'un donjon, comme ceux de la magie : plus il est haut, plus le labyrinthe est vaste et égare
 * (boucles, cercles piégés), plus ses bêtes sont nombreuses et fortes, plus son gardien est redoutable et
 * ses trésors riches. Les portails proches du centre du monde sont de bas rang ; ceux du continent démon,
 * de haut rang.
 */
public enum DungeonRank {
	BEGINNER(7, 1, 0, Beast.OGRE, 1.0f, Beast.PAX_COYOTE, Beast.GOBLIN, Beast.GOBLIN_ARCHER),
	INTERMEDIATE(9, 2, 1, Beast.TREANT, 1.4f, Beast.PAX_COYOTE, Beast.ACID_WOLF, Beast.GOBLIN, Beast.GOBLIN_ARCHER,
			Beast.GOBLIN_SHAMAN, Beast.HOBGOBLIN),
	ADVANCED(11, 2, 2, Beast.MANATITE_HYDRA, 1.8f, Beast.ACID_WOLF, Beast.HOBGOBLIN, Beast.ROCK_TURTLE, Beast.GOBLIN_SHAMAN,
			Beast.OGRE),
	SAINT(13, 3, 3, Beast.MANATITE_HYDRA, 2.6f, Beast.ACID_WOLF, Beast.ROCK_TURTLE, Beast.OGRE, Beast.TREANT, Beast.HOBGOBLIN);

	private final int rooms;
	private final int loops;
	private final int traps;
	private final Beast guardian;
	private final float strength;
	private final Beast[] pack;

	DungeonRank(int rooms, int loops, int traps, Beast guardian, float strength, Beast... pack) {
		this.rooms = rooms;
		this.loops = loops;
		this.traps = traps;
		this.guardian = guardian;
		this.strength = strength;
		this.pack = pack;
	}

	public int rooms() {
		return rooms;
	}

	public int loops() {
		return loops;
	}

	/** Le nombre de cercles piégés, qui renvoient à l'entrée. */
	public int traps() {
		return traps;
	}

	public Beast guardian() {
		return guardian;
	}

	/** Le multiplicateur de vie (et, à moitié, de dégâts) des bêtes du donjon. */
	public float strength() {
		return strength;
	}

	public Beast[] pack() {
		return pack;
	}

	/** La couleur du rang : celle des runes du portail et de son passage. */
	public int color() {
		return switch (this) {
			case BEGINNER -> 0x7FFFAA;
			case INTERMEDIATE -> 0x7FE0FF;
			case ADVANCED -> 0xC896FF;
			case SAINT -> 0xFFD76E;
		};
	}

	public String id() {
		return name().toLowerCase();
	}

	public static DungeonRank of(int ordinal) {
		DungeonRank[] all = values();
		return all[Math.max(0, Math.min(all.length - 1, ordinal))];
	}

	/** Le rang d'un portail du monde, selon sa distance au centre : on s'aguerrit en s'éloignant. */
	public static DungeonRank byDistance(double distance) {
		return distance < 1500 ? BEGINNER : distance < 3500 ? INTERMEDIATE : distance < 6000 ? ADVANCED : SAINT;
	}
}
