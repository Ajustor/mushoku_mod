package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.portal.PortalTransition;
import com.ajustor.mushoku.client.portal.RemoteLevels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Franchir un passage, c'est changer de monde sans coupure : le client a déjà reçu l'autre côté (voir
 * {@link RemoteLevels}) ; au lieu de bâtir un monde vide et d'attendre qu'il se remplisse derrière un écran
 * de chargement, il bascule dans celui qui est prêt, et le joueur est aussitôt chez lui.
 */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	/** Vrai pendant un changement de monde où l'on a repris un monde déjà prêt. */
	@Unique
	private boolean mushoku$swapped;

	@Shadow
	private void startWaitingForNewLevel(LocalPlayer player, ClientLevel level, LevelLoadingScreen.Reason reason) {
		throw new AssertionError();
	}

	@Redirect(method = "handleRespawn", at = @At(value = "NEW", target = "net/minecraft/client/multiplayer/ClientLevel"))
	private ClientLevel mushoku$preparedLevel(ClientPacketListener listener, ClientLevel.ClientLevelData data, ResourceKey<Level> dimension,
			Holder<DimensionType> type, int chunkRadius, int simulationDistance, LevelExtractor extractor, boolean debug, long seed,
			int seaLevel) {
		mushoku$swapped = false;
		if (PortalTransition.seamless()) {
			ClientLevel ready = RemoteLevels.take(dimension);
			if (ready != null) {
				((ClientPacketListenerAccessor) listener).mushoku$setLevelData(ready.getLevelData());
				mushoku$swapped = true;
				PortalTransition.swapped();
				return ready;
			}
		}
		return new ClientLevel(listener, data, dimension, type, chunkRadius, simulationDistance, extractor, debug, seed, seaLevel);
	}

	@Redirect(method = "handleRespawn", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;startWaitingForNewLevel(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;)V"))
	private void mushoku$noWait(ClientPacketListener self, LocalPlayer player, ClientLevel level, LevelLoadingScreen.Reason reason) {
		if (mushoku$swapped) {
			// Le monde est déjà là : le joueur est chargé tout de suite.
			mushoku$swapped = false;
			((ClientPacketListenerAccessor) self).mushoku$notifyPlayerLoaded();
			return;
		}
		startWaitingForNewLevel(player, level, reason);
	}

	@Redirect(method = "startWaitingForNewLevel", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Minecraft;setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private void mushoku$seamlessPortal(Minecraft minecraft, Screen screen) {
		if (!PortalTransition.seamless()) {
			minecraft.setScreenAndShow(screen);
		}
	}
}
