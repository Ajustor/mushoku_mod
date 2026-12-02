package com.ajustor.mushoku.particle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Les réglages d'une particule magique : sa couleur, sa taille, sa durée de vie et ce qui la tire vers
 * le bas (négatif : elle monte). La forme et le comportement viennent du type (lueur, étincelle,
 * braise, fumée, rune, anneau, éclat, éclair).
 */
public record MagicParticleOptions(ParticleType<MagicParticleOptions> type, int color, float size, int life,
		float gravity) implements ParticleOptions {

	@Override
	public ParticleType<?> getType() {
		return type;
	}

	public static MapCodec<MagicParticleOptions> codec(ParticleType<MagicParticleOptions> type) {
		return RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.INT.fieldOf("color").forGetter(MagicParticleOptions::color),
				Codec.FLOAT.fieldOf("size").forGetter(MagicParticleOptions::size),
				Codec.INT.fieldOf("life").forGetter(MagicParticleOptions::life),
				Codec.FLOAT.optionalFieldOf("gravity", 0f).forGetter(MagicParticleOptions::gravity)
		).apply(i, (color, size, life, gravity) -> new MagicParticleOptions(type, color, size, life, gravity)));
	}

	public static StreamCodec<RegistryFriendlyByteBuf, MagicParticleOptions> streamCodec(
			ParticleType<MagicParticleOptions> type) {
		return StreamCodec.composite(
				ByteBufCodecs.INT, MagicParticleOptions::color,
				ByteBufCodecs.FLOAT, MagicParticleOptions::size,
				ByteBufCodecs.VAR_INT, MagicParticleOptions::life,
				ByteBufCodecs.FLOAT, MagicParticleOptions::gravity,
				(color, size, life, gravity) -> new MagicParticleOptions(type, color, size, life, gravity));
	}
}
