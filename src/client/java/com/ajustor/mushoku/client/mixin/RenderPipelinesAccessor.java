package com.ajustor.mushoku.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Les pipelines du jeu sont compilés au chargement des ressources : on y inscrit ceux du mod. */
@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccessor {
	@Accessor("PIPELINES_BY_LOCATION")
	static Map<Identifier, RenderPipeline> mushoku$pipelines() {
		throw new AssertionError();
	}
}
