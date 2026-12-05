package com.ajustor.mushoku.guild;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;

/**
 * Les rangs de la guilde des aventuriers, de F (débutant) à S (légende). On monte en accumulant des
 * points de quête ; une quête rapporte plus de points si elle est d'un rang élevé.
 */
public enum AdventurerRank {
	F(4, 0xFFB0B0B0),
	E(8, 0xFFA0D080),
	D(14, 0xFF60C0A0),
	C(22, 0xFF60A0E0),
	B(32, 0xFFA080E0),
	A(45, 0xFFE0A040),
	S(0, 0xFFFF6060);

	public static final Codec<AdventurerRank> CODEC = Codec.STRING.xmap(AdventurerRank::valueOf, AdventurerRank::name);

	private final int pointsToNext;
	private final int color;

	AdventurerRank(int pointsToNext, int color) {
		this.pointsToNext = pointsToNext;
		this.color = color;
	}

	/** Les points qu'il faut pour passer au rang suivant (0 au rang S). */
	public int pointsToNext() {
		return pointsToNext;
	}

	public int color() {
		return color;
	}

	public AdventurerRank next() {
		return this == S ? S : values()[ordinal() + 1];
	}

	public Component displayName() {
		return Component.translatable("guild.mushoku.rank", name());
	}
}
