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

	private MkComponents() {
	}

	public static void register() {
	}
}
