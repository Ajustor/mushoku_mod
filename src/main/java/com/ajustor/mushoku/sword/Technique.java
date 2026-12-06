package com.ajustor.mushoku.sword;

import net.minecraft.network.chat.Component;

import java.util.Optional;

/**
 * Les techniques d'épée des trois grands styles du roman.
 * <ul>
 * <li>Le style du Dieu de l'Épée frappe le premier, plus vite que l'adversaire : sa technique ultime est
 * l'<b>Épée de lumière</b>, une taille droite d'une vitesse inouïe.</li>
 * <li>Le style du Dieu de l'Eau attend l'attaque pour la retourner : le <b>Flux</b> détourne le coup et
 * renvoie sa force.</li>
 * <li>Le style du Dieu du Nord fait feu de tout bois pour survivre : feintes, terrain, coups imprévus.</li>
 * </ul>
 * Chaque style a une technique de base et une technique avancée, qu'on n'apprend qu'après avoir assez
 * pratiqué la première.
 */
public enum Technique {
	QUICK_STRIKE(Style.SWORD_GOD, false, 60, 2f),
	SWORD_OF_LIGHT(Style.SWORD_GOD, true, 240, 6f),
	FLOW(Style.WATER_GOD, false, 50, 1f),
	WHIRLPOOL(Style.WATER_GOD, true, 160, 4f),
	FEINT(Style.NORTH_GOD, false, 80, 2f),
	NORTH_LEAP(Style.NORTH_GOD, true, 200, 5f);

	/** Les trois styles, et leur couleur dans l'interface et les effets. */
	public enum Style {
		SWORD_GOD(0xFFFFE9A0),
		WATER_GOD(0xFF7FC8FF),
		NORTH_GOD(0xFFB89CFF);

		private final int color;

		Style(int color) {
			this.color = color;
		}

		public int color() {
			return color;
		}

		public Component displayName() {
			return Component.translatable("sword.mushoku.style." + name().toLowerCase());
		}
	}

	/** Le préfixe d'une technique dans la roue de choix rapide, pour la distinguer d'un sort. */
	public static final String WHEEL_PREFIX = "sword:";

	private final Style style;
	private final boolean advanced;
	private final int cooldown;
	private final float exhaustion;

	Technique(Style style, boolean advanced, int cooldown, float exhaustion) {
		this.style = style;
		this.advanced = advanced;
		this.cooldown = cooldown;
		this.exhaustion = exhaustion;
	}

	public String id() {
		return name().toLowerCase();
	}

	public Style style() {
		return style;
	}

	public boolean advanced() {
		return advanced;
	}

	/** Le temps de repos après la technique, en ticks. */
	public int cooldown() {
		return cooldown;
	}

	/** La fatigue (faim) que coûte la technique. */
	public float exhaustion() {
		return exhaustion;
	}

	public Component displayName() {
		return Component.translatable("sword.mushoku." + id());
	}

	public Component description() {
		return Component.translatable("sword.mushoku." + id() + ".desc");
	}

	/** La technique de base du même style, à pratiquer avant celle-ci. */
	public Optional<Technique> prerequisite() {
		if (!advanced) {
			return Optional.empty();
		}
		for (Technique t : values()) {
			if (t.style == style && !t.advanced) {
				return Optional.of(t);
			}
		}
		return Optional.empty();
	}

	public static Optional<Technique> byId(String id) {
		for (Technique t : values()) {
			if (t.id().equals(id)) {
				return Optional.of(t);
			}
		}
		return Optional.empty();
	}
}
