package com.ajustor.mushoku.character;

import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static com.ajustor.mushoku.character.NovelCharacter.Role.BOSS;
import static com.ajustor.mushoku.character.NovelCharacter.Role.COMPANION;
import static com.ajustor.mushoku.character.NovelCharacter.Role.MASTER;
import static com.ajustor.mushoku.character.NovelCharacter.Role.MONSTER;
import static com.ajustor.mushoku.character.NovelCharacter.Role.VILLAGER;
import static com.ajustor.mushoku.character.NovelCharacter.Style.MAGE;
import static com.ajustor.mushoku.character.NovelCharacter.Style.WARRIOR;

/**
 * Les personnages du roman. Chacun a son modèle Blockbench (tools/characters.py), ses rôles, son style de
 * combat, son arme et, pour les maîtres, le programme de sorts qu'il enseigne, dans l'ordre.
 */
public enum NovelCharacter {
	// ---- La famille Greyrat ----
	PAUL(b("paul", 1.0f, 44, 7, WARRIOR).roles(COMPANION, VILLAGER).weapon(() -> Items.IRON_SWORD)
			.swords(com.ajustor.mushoku.sword.Technique.FLOW, com.ajustor.mushoku.sword.Technique.FEINT, com.ajustor.mushoku.sword.Technique.QUICK_STRIKE, com.ajustor.mushoku.sword.Technique.WHIRLPOOL, com.ajustor.mushoku.sword.Technique.NORTH_LEAP)),
	ZENITH(b("zenith", 0.95f, 30, 2, MAGE).roles(MASTER, VILLAGER).weapon(() -> MkItems.HEALER_STAFF)
			.curriculum(Spells.HEALING, Spells.DETOXIFICATION, Spells.MAGIC_SHIELD, Spells.GREATER_HEALING, Spells.HOLY_WARD,
					Spells.SAINT_HEALING)
			.combat(Spells.STONE_BULLET)),
	LILIA(b("lilia", 0.95f, 32, 5, WARRIOR).roles(VILLAGER).weapon(() -> Items.IRON_SWORD)),
	NORN(b("norn", 0.8f, 20, 1, WARRIOR).roles(VILLAGER)),
	AISHA(b("aisha", 0.8f, 24, 2, MAGE).roles(COMPANION, VILLAGER).weapon(() -> MkItems.GRADUATION_WAND)
			.combat(Spells.STONE_BULLET, Spells.WATER_BALL)),
	// ---- Les maîtres et compagnons ----
	ROXY(b("roxy", 0.8f, 40, 3, MAGE).roles(MASTER, COMPANION).weapon(() -> MkItems.ROXY_STAFF)
			.curriculum(Spells.WATER_BALL, Spells.WATERFALL, Spells.ICE_LANCE, Spells.MIST, Spells.FROST_NOVA, Spells.CUMULONIMBUS)
			.combat(Spells.WATER_BALL, Spells.ICE_LANCE)),
	GHISLAINE(b("ghislaine", 1.08f, 70, 11, WARRIOR).roles(COMPANION).weapon(() -> Items.DIAMOND_SWORD)
			.swords(com.ajustor.mushoku.sword.Technique.QUICK_STRIKE, com.ajustor.mushoku.sword.Technique.SWORD_OF_LIGHT)),
	RUIJERD(b("ruijerd", 1.05f, 80, 10, WARRIOR).roles(COMPANION).weapon(() -> Items.TRIDENT)),
	ERIS(b("eris", 0.95f, 50, 9, WARRIOR).roles(COMPANION).weapon(() -> Items.IRON_SWORD)
			.swords(com.ajustor.mushoku.sword.Technique.QUICK_STRIKE, com.ajustor.mushoku.sword.Technique.SWORD_OF_LIGHT)),
	SYLPHIE(b("sylphie", 0.9f, 34, 3, MAGE).roles(MASTER, COMPANION).weapon(() -> MkItems.MAGE_STAFF)
			.curriculum(Spells.AIR_SLASH, Spells.HEALING, Spells.GALE, Spells.STONE_BULLET, Spells.TORNADO, Spells.GREATER_HEALING)
			.combat(Spells.AIR_SLASH, Spells.STONE_BULLET)),
	// Rudeus, le mage de la terre : le Canon de pierre et le Bourbier sont ses sorts.
	RUDEUS(b("rudeus", 0.95f, 44, 3, MAGE).roles(MASTER, COMPANION).weapon(() -> MkItems.AQUA_HEARTIA)
			.curriculum(Spells.STONE_BULLET, Spells.STONE_CANNON, Spells.EARTH_WALL, Spells.QUAGMIRE)
			.combat(Spells.STONE_CANNON, Spells.STONE_BULLET)),
	// ---- Les puissants ----
	ORSTED(b("orsted", 1.1f, 400, 16, WARRIOR).roles(BOSS).boss(BossEvent.BossBarColor.WHITE)
			.combat(Spells.STONE_CANNON, Spells.ELECTRIC)),
	BADIGADI(b("badigadi", 1.45f, 500, 14, WARRIOR).roles(BOSS).boss(BossEvent.BossBarColor.PURPLE)
			.combat(Spells.STONE_CANNON)),
	KISHIRIKA(b("kishirika", 0.72f, 30, 1, MAGE).roles(VILLAGER).combat(Spells.FIREBALL)),
	PERUGIUS(b("perugius", 1.05f, 360, 10, MAGE).roles(BOSS).boss(BossEvent.BossBarColor.YELLOW)
			.weapon(() -> MkItems.SAINT_STAFF)
			.combat(Spells.LIGHTNING, Spells.ICE_LANCE, Spells.EXODUS_FLAME, Spells.STONE_CANNON)),
	// ---- Les peuples du continent démon (pas uniques : ils y vivent en nombre) ----
	/** Les Migurd, le peuple de Roxy : petits, cheveux bleus, paisibles ; ils commercent. */
	MIGURD(b("migurd", 0.82f, 20, 2, MAGE).roles(VILLAGER).common().weapon(() -> MkItems.APPRENTICE_STAFF)
			.combat(Spells.WATER_BALL)),
	/** Un guerrier démon : neutre, il ne se bat que si on l'attaque. */
	DEMON_WARRIOR(b("demon_warrior", 1.05f, 40, 7, WARRIOR).roles(VILLAGER).common().weapon(() -> Items.IRON_AXE)),
	/** Une brute démoniaque : elle attaque tout ce qui passe, surtout la nuit. */
	DEMON_BRUTE(b("demon_brute", 1.3f, 50, 9, WARRIOR).roles(MONSTER).common()),
	// ---- La guilde des aventuriers (dans son hall : pas d'apparition ailleurs) ----
	/** La réceptionniste : elle inscrit les aventuriers et leur donne les quêtes du tableau. */
	GUILD_RECEPTIONIST(b("guild_receptionist", 0.95f, 24, 1, WARRIOR).roles(VILLAGER).common()),
	/** Un épéiste qui attend sa prochaine quête. */
	ADVENTURER_SWORDSMAN(b("adventurer_swordsman", 1.0f, 36, 6, WARRIOR).roles(VILLAGER).common().weapon(() -> Items.IRON_SWORD)),
	/** Une mage d'une équipe d'aventuriers. */
	ADVENTURER_MAGE(b("adventurer_mage", 0.95f, 28, 3, MAGE).roles(VILLAGER).common().weapon(() -> MkItems.WAND)
			.combat(Spells.FIREBALL, Spells.STONE_BULLET)),
	// ---- L'académie de magie (dans l'académie ou l'école d'un village : pas d'apparition ailleurs) ----
	/** Le professeur de feu : il enseigne toute l'école du feu, jusqu'au Flash Over. */
	PROFESSOR_FIRE(b("professor_fire", 1.0f, 36, 3, MAGE).roles(MASTER, VILLAGER).common().weapon(() -> MkItems.RANOA_WAND)
			.curriculum(Spells.FIREBALL, Spells.FLAME_BURST, Spells.FIRE_WALL, Spells.EXODUS_FLAME, Spells.FLASH_OVER)
			.combat(Spells.FIREBALL, Spells.FLAME_BURST)),
	/** La professeure d'eau. */
	PROFESSOR_WATER(b("professor_water", 0.95f, 34, 3, MAGE).roles(MASTER, VILLAGER).common().weapon(() -> MkItems.RANOA_WAND)
			.curriculum(Spells.WATER_BALL, Spells.WATERFALL, Spells.MIST, Spells.ICE_LANCE, Spells.FROST_NOVA, Spells.ELECTRIC,
					Spells.CUMULONIMBUS, Spells.LIGHTNING)
			.combat(Spells.WATER_BALL, Spells.ICE_LANCE)),
	/** La professeure de vent, une elfe. */
	PROFESSOR_WIND(b("professor_wind", 0.95f, 32, 3, MAGE).roles(MASTER, VILLAGER).common().weapon(() -> MkItems.RANOA_WAND)
			.curriculum(Spells.AIR_SLASH, Spells.GALE, Spells.TORNADO, Spells.VIOLENT_STORM)
			.combat(Spells.AIR_SLASH, Spells.GALE)),
	/** Le professeur de terre, un nain. */
	PROFESSOR_EARTH(b("professor_earth", 0.85f, 44, 4, MAGE).roles(MASTER, VILLAGER).common().weapon(() -> MkItems.RANOA_WAND)
			.curriculum(Spells.STONE_BULLET, Spells.STONE_CANNON, Spells.EARTH_WALL, Spells.QUAGMIRE)
			.combat(Spells.STONE_BULLET, Spells.STONE_CANNON)),
	/** La professeure de soin : soins, barrières et purification. */
	PROFESSOR_HEALING(b("professor_healing", 0.95f, 32, 2, MAGE).roles(MASTER, VILLAGER).common().weapon(() -> MkItems.HEALER_STAFF)
			.curriculum(Spells.HEALING, Spells.DETOXIFICATION, Spells.MAGIC_SHIELD, Spells.GREATER_HEALING, Spells.HOLY_WARD,
					Spells.DISTURB_MAGIC, Spells.SAINT_HEALING)
			.combat(Spells.STONE_BULLET));

	/** Les professeurs de l'académie, un par école. */
	public static final List<NovelCharacter> PROFESSORS = List.of(PROFESSOR_FIRE, PROFESSOR_WATER, PROFESSOR_WIND, PROFESSOR_EARTH,
			PROFESSOR_HEALING);

	/** Le personnel du hall de la guilde, qui reste chez lui. */
	public boolean guildStaff() {
		return this == GUILD_RECEPTIONIST || this == ADVENTURER_SWORDSMAN || this == ADVENTURER_MAGE;
	}

	/** Un professeur de l'académie, qui reste dans sa salle de classe. */
	public boolean professor() {
		return PROFESSORS.contains(this);
	}

	/** Ce qu'un personnage peut être pour le joueur. */
	public enum Role {
		/** Il enseigne les sorts de son programme. */
		MASTER,
		/** Il se recrute (clic en s'accroupissant), suit le joueur et combat à ses côtés. */
		COMPANION,
		/** Un combat à part entière, avec sa barre de vie et une seconde phase. */
		BOSS,
		/** Il vit en ville et parle. */
		VILLAGER,
		/** Une créature hostile, qui attaque les joueurs. */
		MONSTER
	}

	/** Sa façon de se battre. */
	public enum Style {
		/** Il garde ses distances et lance des sorts. */
		MAGE,
		/** Il se bat au corps à corps, à l'épée, à la lance ou à mains nues. */
		WARRIOR
	}

	/** Le nombre de répliques de chaque personnage (character.mushoku.&lt;id&gt;.line.&lt;n&gt;). */
	public static final int LINES = 5;

	private final String id;
	private final float scale;
	private final double health;
	private final double attack;
	private final Style style;
	private final Set<Role> roles;
	private final Supplier<Item> weapon;
	private final List<Spell> curriculum;
	private final List<com.ajustor.mushoku.sword.Technique> swords;
	private final List<Spell> combatSpells;
	private final BossEvent.BossBarColor bossColor;
	private final boolean unique;

	NovelCharacter(Builder b) {
		this.id = b.id;
		this.scale = b.scale;
		this.health = b.health;
		this.attack = b.attack;
		this.style = b.style;
		this.roles = b.roles;
		this.weapon = b.weapon;
		this.curriculum = b.curriculum;
		this.swords = b.swords;
		this.combatSpells = b.combat;
		this.bossColor = b.bossColor;
		this.unique = b.unique;
	}

	/** Un personnage du roman, unique dans le monde ; sinon, un habitant parmi d'autres. */
	public boolean unique() {
		return unique;
	}

	public String id() {
		return id;
	}

	/** Sa taille par rapport à un joueur (Roxy, une Migurd, est petite ; Badigadi est un géant). */
	public float scale() {
		return scale;
	}

	public double health() {
		return health;
	}

	public double attack() {
		return attack;
	}

	public Style style() {
		return style;
	}

	public boolean is(Role role) {
		return roles.contains(role);
	}

	/** Son arme, ou null s'il se bat à mains nues. */
	public Item weapon() {
		return weapon == null ? null : weapon.get();
	}

	public List<Spell> curriculum() {
		return curriculum;
	}

	/** Les techniques d'épée qu'il enseigne à qui vient le voir l'épée à la main, dans l'ordre. */
	public List<com.ajustor.mushoku.sword.Technique> swords() {
		return swords;
	}

	/** Les sorts qu'il lance en combat : un mage n'a que ça, un guerrier s'en sert à distance s'il en a. */
	public List<Spell> combatSpells() {
		return combatSpells;
	}

	public BossEvent.BossBarColor bossColor() {
		return bossColor;
	}

	public String key(String suffix) {
		return "character.mushoku." + id + "." + suffix;
	}

	private static Builder b(String id, float scale, double health, double attack, Style style) {
		return new Builder(id, scale, health, attack, style);
	}

	private static final class Builder {
		private final String id;
		private final float scale;
		private final double health;
		private final double attack;
		private final Style style;
		private Set<Role> roles = EnumSet.noneOf(Role.class);
		private Supplier<Item> weapon;
		private List<Spell> curriculum = List.of();
		private List<com.ajustor.mushoku.sword.Technique> swords = List.of();
		private List<Spell> combat = List.of();
		private BossEvent.BossBarColor bossColor = BossEvent.BossBarColor.RED;
		private boolean unique = true;

		private Builder(String id, float scale, double health, double attack, Style style) {
			this.id = id;
			this.scale = scale;
			this.health = health;
			this.attack = attack;
			this.style = style;
		}

		private Builder roles(Role first, Role... rest) {
			this.roles = EnumSet.of(first, rest);
			return this;
		}

		private Builder weapon(Supplier<Item> weapon) {
			this.weapon = weapon;
			return this;
		}

		private Builder curriculum(Spell... spells) {
			this.curriculum = List.of(spells);
			return this;
		}

		private Builder swords(com.ajustor.mushoku.sword.Technique... techniques) {
			this.swords = List.of(techniques);
			return this;
		}

		private Builder combat(Spell... spells) {
			this.combat = List.of(spells);
			return this;
		}

		private Builder common() {
			this.unique = false;
			return this;
		}

		private Builder boss(BossEvent.BossBarColor color) {
			this.bossColor = color;
			return this;
		}
	}
}
