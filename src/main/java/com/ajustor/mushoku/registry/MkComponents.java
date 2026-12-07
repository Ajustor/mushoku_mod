package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;

public final class MkComponents {
	/** Le sort qu'enseigne un parchemin. */
	public static final DataComponentType<String> SCROLL_SPELL = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mushoku.id("scroll_spell"), DataComponentType.<String>builder().persistent(Codec.STRING)
					.networkSynchronized(ByteBufCodecs.STRING_UTF8).build());

	/** Le sort inventé qu'un joueur a transcrit sur un parchemin. */
	public static final DataComponentType<com.ajustor.mushoku.magic.CustomSpell> SCROLL_CUSTOM = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, Mushoku.id("scroll_custom"),
			DataComponentType.<com.ajustor.mushoku.magic.CustomSpell>builder().persistent(com.ajustor.mushoku.magic.CustomSpell.CODEC)
					.networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(com.ajustor.mushoku.magic.CustomSpell.CODEC)).build());

	/** Qui a transcrit ce parchemin. */
	public static final DataComponentType<String> SCROLL_AUTHOR = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mushoku.id("scroll_author"), DataComponentType.<String>builder().persistent(Codec.STRING)
					.networkSynchronized(ByteBufCodecs.STRING_UTF8).build());

	/** Le premier cercle de téléportation touché par une craie, en attendant son jumeau. */
	public static final DataComponentType<net.minecraft.core.GlobalPos> CIRCLE_LINK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			Mushoku.id("circle_link"), DataComponentType.<net.minecraft.core.GlobalPos>builder().persistent(net.minecraft.core.GlobalPos.CODEC)
					.networkSynchronized(net.minecraft.core.GlobalPos.STREAM_CODEC).build());

	private MkComponents() {
	}

	public static void register() {
	}
}
