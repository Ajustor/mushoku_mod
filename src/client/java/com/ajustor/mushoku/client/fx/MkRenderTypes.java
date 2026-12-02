package com.ajustor.mushoku.client.fx;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.client.mixin.RenderPipelinesAccessor;
import com.ajustor.mushoku.client.mixin.RenderTypeAccessor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Les rendus des sorts, chacun avec son shader (assets/mushoku/shaders/core/fx) : la géométrie ne
 * donne que la forme, le shader dessine la matière, pixel par pixel. Les coordonnées de texture ne
 * pointent sur aucune texture : u va d'un bord à l'autre de la forme, v le long de celle-ci.
 * Tout s'additionne à la lumière de la scène, sans écrire la profondeur (le jeu range la profondeur à
 * l'envers : plus près, c'est plus grand ; d'où le test « supérieur ou égal »).
 */
public final class MkRenderTypes {
	/** Un filament de lumière : un cœur blanc, un halo coloré qui frémit. */
	public static final RenderType GLOW = create("glow", 0);
	/** Du feu : des langues de flamme qui montent du blanc au rouge puis s'effilochent. */
	public static final RenderType FLAME = create("flame", 1);
	/** Un voile d'énergie : un treillis lumineux parcouru de courants. */
	public static final RenderType ENERGY = create("energy", 2);
	/** De l'air tranchant : des stries qui filent le long de la forme. */
	public static final RenderType WIND = create("wind", 3);

	private MkRenderTypes() {
	}

	/** À appeler à l'initialisation du client, avant le premier chargement des ressources. */
	public static void register() {
		// Le chargement de la classe crée et inscrit les pipelines.
	}

	private static RenderType create(String name, int mode) {
		Identifier shader = Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "core/fx");
		RenderPipeline pipeline = RenderPipeline.builder()
				.withLocation(Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "pipeline/fx_" + name))
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withShaderDefine("MODE", mode)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
				.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
				.withCull(false)
				.build();
		RenderPipelinesAccessor.mushoku$pipelines().put(pipeline.getLocation(), pipeline);
		return RenderTypeAccessor.mushoku$create(Mushoku.MOD_ID + "_fx_" + name, RenderSetup.builder(pipeline).createRenderSetup());
	}
}
