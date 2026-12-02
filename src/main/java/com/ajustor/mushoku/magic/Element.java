package com.ajustor.mushoku.magic;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** Les écoles de magie du roman : les quatre attaques, puis guérison, barrière et purification. */
public enum Element implements StringRepresentable {
	FIRE(0xFFFF7A2E, true),
	WATER(0xFF3FA9FF, true),
	WIND(0xFFB8F5D0, true),
	EARTH(0xFFB0874F, true),
	HEALING(0xFF8CFF8C, false),
	BARRIER(0xFFE8E0FF, false),
	DETOX(0xFFD9A6FF, false);

	public static final Codec<Element> CODEC = StringRepresentable.fromEnum(Element::values);

	private final int color;
	private final boolean attack;

	Element(int color, boolean attack) {
		this.color = color;
		this.attack = attack;
	}

	/** Couleur ARGB de l'école, pour l'interface. */
	public int color() {
		return color;
	}

	/** Une magie d'attaque (feu, eau, vent, terre) ? */
	public boolean attack() {
		return attack;
	}

	public Component displayName() {
		return Component.translatable("element.mushoku." + getSerializedName());
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
