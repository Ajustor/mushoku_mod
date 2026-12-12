package com.ajustor.mushoku.client.compat;

import com.ajustor.hearthborn.client.api.HearthbornClientApi;
import com.ajustor.mushoku.client.screen.RaceScreen;
import com.ajustor.mushoku.registry.MkAttachments;
import net.minecraft.client.Minecraft;

import java.util.function.BooleanSupplier;

/** Côté client avec Hearthborn (chargée seulement s'il est là) : la race d'abord, la personnalisation ensuite. */
public final class HearthbornClientCompat {
	private HearthbornClientCompat() {
	}

	/** @param raceScreenPending l'écran de race attend de s'ouvrir */
	public static void register(BooleanSupplier raceScreenPending) {
		// L'éditeur de Hearthborn attend que la race soit choisie (et connue du client) : ses bornes en dépendent.
		HearthbornClientApi.holdEditor(() -> {
			Minecraft mc = Minecraft.getInstance();
			return raceScreenPending.getAsBoolean() || mc.gui.screen() instanceof RaceScreen
					|| mc.player != null && mc.player.getAttached(MkAttachments.RACE) == null;
		});
	}
}
