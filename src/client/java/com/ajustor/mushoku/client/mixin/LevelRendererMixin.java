package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.fx.HeatHaze;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Le jeu dessine l'opaque puis le translucide dans une seule passe de rendu, et l'on ne peut rien copier
 * tant qu'une passe est ouverte. Quand un effet de chaleur en a besoin, on coupe donc la passe entre les
 * deux : on la ferme, on copie la scène opaque (voir {@link HeatHaze}), et l'on en rouvre une identique
 * pour le translucide. Sans effet de chaleur, rien ne change.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow
	private void executeClassicTransparency(ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame, RenderPass pass) {
		throw new AssertionError();
	}

	/** Avant le monde, on dessine ce qu'on voit à travers le passage le plus proche (voir {@link com.ajustor.mushoku.client.portal.PortalViews}). */
	@Inject(method = "render", at = @At("HEAD"))
	private void mushoku$portalView(com.mojang.blaze3d.resource.GraphicsResourceAllocator allocator, boolean outline,
			net.minecraft.client.renderer.state.level.CameraRenderState camera, com.mojang.renderpearl.api.buffers.GpuBufferSlice fog,
			org.joml.Vector4f fogColor, boolean sky, boolean depth, CallbackInfo ci) {
		com.ajustor.mushoku.client.portal.PortalViews.render(camera);
	}

	@Redirect(method = "lambda$addMainPass$0", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
	private void mushoku$copyForHeat(LevelRenderer self, ChunkSectionsToRender chunks, FeatureRenderDispatcher.PreparedFrame frame,
			RenderPass pass) {
		if (!HeatHaze.pending()) {
			executeClassicTransparency(chunks, frame, pass);
			return;
		}
		// Fermer une passe deux fois est sans effet : le jeu la refermera encore à la fin, sans dommage.
		pass.close();
		HeatHaze.capture();
		RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		try (RenderPass again = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Mushoku translucent",
				target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(again);
			executeClassicTransparency(chunks, frame, again);
		}
	}
}
