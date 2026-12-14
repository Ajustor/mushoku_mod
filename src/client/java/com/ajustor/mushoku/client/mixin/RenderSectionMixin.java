package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.portal.PortalTransition;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Juste après avoir franchi un passage, les morceaux du nouveau monde s'affichent d'un coup : ils étaient
 * déjà là de l'autre côté, les faire apparaître en fondu trahirait la bascule.
 */
@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class RenderSectionMixin {
	@Inject(method = "getVisibility", at = @At("HEAD"), cancellable = true)
	private void mushoku$instant(long now, long fadeDuration, CallbackInfoReturnable<Float> cir) {
		if (PortalTransition.instantSections()) {
			cir.setReturnValue(1.0F);
		}
	}
}
