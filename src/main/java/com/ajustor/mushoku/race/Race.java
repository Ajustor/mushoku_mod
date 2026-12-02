package com.ajustor.mushoku.race;

import com.ajustor.mushoku.magic.Element;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Les races jouables du Monde aux Six Faces. Chacune a son corps (vie, vitesse, taille, force), sa
 * réserve de mana, et des écoles de magie pour lesquelles elle est douée.
 */
public enum Race implements StringRepresentable {
	/** Humain : rien d'extraordinaire, mais apprend vite. */
	HUMAN(100, 1.0f, 0, 0, 1.0f, 0, 1.3f, bonus()),
	/** Elfe : grande réserve de mana, à l'aise avec le vent et l'eau. */
	ELF(150, 1.15f, -2, 0.05f, 1.0f, 0, 1.0f, bonus(Element.WIND, 0.25f, Element.WATER, 0.15f, Element.HEALING, 0.1f)),
	/** Nain : petit et robuste, la terre et le feu lui obéissent. */
	DWARF(90, 0.9f, 6, -0.05f, 0.8f, 1, 1.0f, bonus(Element.EARTH, 0.3f, Element.FIRE, 0.1f)),
	/** Homme-bête (Dedoldia) : rapide, voit la nuit, peu de mana. */
	BEASTFOLK(70, 0.9f, 4, 0.15f, 1.05f, 1, 1.0f, bonus(Element.WIND, 0.1f)),
	/** Migurd : petit peuple démon, longue vie et mana abondant, doué pour l'eau et les soins. */
	MIGURD(130, 1.3f, -2, 0, 0.85f, 0, 1.1f, bonus(Element.WATER, 0.2f, Element.HEALING, 0.2f)),
	/** Superd : guerrier démon au troisième œil, redoutable au corps à corps, piètre mage. */
	SUPERD(60, 0.8f, 6, 0.05f, 1.05f, 3, 0.9f, bonus(Element.EARTH, 0.05f));

	public static final Codec<Race> CODEC = StringRepresentable.fromEnum(Race::values);

	private final int baseMana;
	private final float regen;
	private final int extraHealth;
	private final float speed;
	private final float scale;
	private final int attack;
	private final float learning;
	private final Map<Element, Float> affinities;

	Race(int baseMana, float regen, int extraHealth, float speed, float scale, int attack, float learning,
			Map<Element, Float> affinities) {
		this.baseMana = baseMana;
		this.regen = regen;
		this.extraHealth = extraHealth;
		this.speed = speed;
		this.scale = scale;
		this.attack = attack;
		this.learning = learning;
		this.affinities = affinities;
	}

	private static Map<Element, Float> bonus(Object... pairs) {
		Map<Element, Float> map = new EnumMap<>(Element.class);
		for (int i = 0; i < pairs.length; i += 2) {
			map.put((Element) pairs[i], (Float) pairs[i + 1]);
		}
		return map;
	}

	/** La réserve de mana d'un enfant de cette race, avant tout entraînement. */
	public int baseMana() {
		return baseMana;
	}

	public float regen() {
		return regen;
	}

	public int extraHealth() {
		return extraHealth;
	}

	/** Bonus de vitesse, en fraction de la vitesse normale. */
	public float speed() {
		return speed;
	}

	public float scale() {
		return scale;
	}

	public int attack() {
		return attack;
	}

	/** Vitesse à laquelle la maîtrise des sorts progresse. */
	public float learning() {
		return learning;
	}

	/** Bonus de puissance pour une école (0,25 : +25 %). */
	public float affinity(Element element) {
		return affinities.getOrDefault(element, 0f);
	}

	public Map<Element, Float> affinities() {
		return affinities;
	}

	public Component displayName() {
		return Component.translatable("race.mushoku." + getSerializedName());
	}

	public Component description() {
		return Component.translatable("race.mushoku." + getSerializedName() + ".desc");
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
