package com.ajustor.mushoku.client.compat;

import com.ajustor.hearthborn.client.api.HearthbornClientApi;
import com.ajustor.mushoku.client.screen.RaceScreen;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.client.character.CharacterModel;
import com.ajustor.mushoku.client.character.CharacterRenderState;
import com.ajustor.mushoku.client.character.CharacterRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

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

	/** Le ventre de Hearthborn sur le modèle d'un personnage du roman, peint avec sa propre texture. */
	public static RenderLayer<CharacterRenderState, CharacterModel> bellyLayer(CharacterRenderer renderer, int width, int height) {
		return HearthbornClientApi.bellyLayer(renderer, renderer::getTextureLocation, width, height);
	}

	public static void extractBelly(CharacterEntity entity, CharacterRenderState state) {
		HearthbornClientApi.extractBelly(entity, state);
	}
}
