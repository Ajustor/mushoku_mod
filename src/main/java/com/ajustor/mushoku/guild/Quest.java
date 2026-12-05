package com.ajustor.mushoku.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * Une quête affichée au tableau de la guilde.
 *
 * @param id     unique pour le jour et le joueur
 * @param kind   chasser des créatures, ou rapporter des objets
 * @param target la créature ou l'objet (identifiant du registre)
 * @param count  combien
 * @param rank   le rang de la quête : on peut prendre celles de son rang et du rang au-dessus
 * @param reward la récompense, en émeraudes
 */
public record Quest(String id, Kind kind, String target, int count, AdventurerRank rank, int reward) {
	public enum Kind {
		/** Abattre des créatures. */
		HUNT,
		/** Rapporter des objets au tableau. */
		GATHER
	}

	private static final Codec<Kind> KIND_CODEC = Codec.STRING.xmap(Kind::valueOf, Kind::name);

	public static final Codec<Quest> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(Quest::id),
			KIND_CODEC.fieldOf("kind").forGetter(Quest::kind),
			Codec.STRING.fieldOf("target").forGetter(Quest::target),
			Codec.INT.fieldOf("count").forGetter(Quest::count),
			AdventurerRank.CODEC.fieldOf("rank").forGetter(Quest::rank),
			Codec.INT.fieldOf("reward").forGetter(Quest::reward)
	).apply(i, Quest::new));

	public static final StreamCodec<ByteBuf, Quest> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

	/** Les points de rang qu'elle rapporte. */
	public int points() {
		return rank.ordinal() + 1;
	}

	/** « Abattre 8 Zombies », « Rapporter 16 Blé ». */
	public Component title() {
		Identifier id = Identifier.parse(target);
		Component what = kind == Kind.HUNT
				? BuiltInRegistries.ENTITY_TYPE.getValue(id).getDescription()
				: BuiltInRegistries.ITEM.getValue(id).getDefaultInstance().getHoverName();
		return Component.translatable("guild.mushoku.quest." + kind.name().toLowerCase(), count, what);
	}
}
