package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.hud.CameraShake;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les grands sorts font trembler la caméra, au même endroit que le jeu la secoue quand on est blessé. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"))
	private void mushoku$shake(CameraRenderState camera, PoseStack pose, CallbackInfo ci) {
		CameraShake.apply(pose);
	}
}
