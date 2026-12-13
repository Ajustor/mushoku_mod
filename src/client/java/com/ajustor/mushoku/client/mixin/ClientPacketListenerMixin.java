package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.portal.PortalTransition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Quand on change de monde en franchissant un passage, le jeu attend l'autre côté sans montrer son écran de
 * chargement : la lueur du passage en tient lieu (voir {@link PortalTransition}). Le reste de l'attente
 * (le joueur n'agit qu'une fois son morceau de monde reçu) ne change pas.
 */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Redirect(method = "startWaitingForNewLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Minecraft;setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void mushoku$seamlessPortal(Minecraft minecraft, Screen screen) {
		if (!PortalTransition.seamless()) {
			minecraft.setScreenAndShow(screen);
		}
	}
}
