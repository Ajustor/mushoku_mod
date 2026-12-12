package com.ajustor.mushoku.compat.hearthborn;

import com.ajustor.hearthborn.api.HearthbornApi;
import com.ajustor.mushoku.race.Race;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les appels de Mushoku vers Hearthborn. Les classes de Hearthborn ne sont touchées que s'il est installé : sans lui,
 * {@link #syncRace} ne fait rien.
 */
public final class HearthbornCompat {
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("hearthborn");

	private HearthbornCompat() {
	}

	/** Hearthborn est là : la taille de race passe par ses bornes, plus par un modificateur de Mushoku. */
	public static boolean loaded() {
		return LOADED;
	}

	/** La race choisie dans Mushoku devient celle du génome Hearthborn du joueur (transmise à ses enfants). */
	public static void syncRace(ServerPlayer player, Race race) {
		if (LOADED) {
			Api.setRace(player, race);
		}
	}

	/** Isolé : chargé seulement quand Hearthborn est là. */
	private static final class Api {
		static void setRace(ServerPlayer player, Race race) {
			HearthbornApi.get().setRace(player, MushokuHearthborn.raceId(race));
		}
	}
}
