package com.ajustor.mushoku.client.mixin;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Crée un type de rendu à partir de nos propres pipelines (la fabrique du jeu n'est pas publique). */
@Mixin(RenderType.class)
public interface RenderTypeAccessor {
	@Invoker("create")
	static RenderType mushoku$create(String name, RenderSetup setup) {
		throw new AssertionError();
	}
}
