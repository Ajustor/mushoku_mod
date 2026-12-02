package com.ajustor.mushoku.magic;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * Les sept rangs de la magie : débutant, intermédiaire, avancé, saint, roi, empereur, divin. Plus le
 * rang est haut, plus l'incantation est longue, et plus il faut de temps pour la réciter.
 */
public enum SpellRank implements StringRepresentable {
	BEGINNER(60),
	INTERMEDIATE(90),
	ADVANCED(130),
	SAINT(200),
	KING(240),
	EMPEROR(300),
	GOD(400);

	public static final Codec<SpellRank> CODEC = StringRepresentable.fromEnum(SpellRank::values);

	private final int chantTicks;

	SpellRank(int chantTicks) {
		this.chantTicks = chantTicks;
	}

	/** Durée d'une récitation à voix normale, en ticks. */
	public int chantTicks() {
		return chantTicks;
	}

	/**
	 * Le serveur refuse une incantation finie plus vite que ça : même un mage pressé ne récite pas
	 * deux fois plus vite qu'à voix normale.
	 */
	public int minChantTicks() {
		return chantTicks / 2;
	}

	public boolean atLeast(SpellRank other) {
		return ordinal() >= other.ordinal();
	}

	public Component displayName() {
		return Component.translatable("rank.mushoku." + getSerializedName());
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
