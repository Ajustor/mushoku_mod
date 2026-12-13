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

	/** Un objet de Hearthborn (bouquet, bague, papiers...) : le compagnon le laisse agir. */
	public static boolean isHearthbornItem(net.minecraft.world.item.ItemStack stack) {
		return LOADED && !stack.isEmpty()
				&& net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("hearthborn");
	}

	/** Les compagnons adultes deviennent des humains de Hearthborn (après l'enregistrement de leurs entités). */
	public static void registerCompanions() {
		if (LOADED) {
			Api.registerCompanions();
		}
	}

	/** Un compagnon vient d'être recruté : Hearthborn lui donne son génome et son corps (sexe), s'il ne les a pas. */
	public static void recruited(com.ajustor.mushoku.character.CharacterEntity companion) {
		if (LOADED) {
			Api.recruited(companion);
		}
	}

	/** Isolé : chargé seulement quand Hearthborn est là. */
	private static final class Api {
		static void recruited(com.ajustor.mushoku.character.CharacterEntity companion) {
			com.ajustor.hearthborn.api.Humans.of(companion).ifPresent(human -> {
				if (human.genome() == null && human.startGenome() != null) {
					human.setGenome(human.startGenome());
				}
				if (!human.appearance().customized() && human.startAppearance() != null) {
					human.setAppearance(human.startAppearance());
				}
			});
		}

		static void registerCompanions() {
			for (var profile : Companions.PROFILES.entrySet()) {
				com.ajustor.hearthborn.api.Humans.adapt(com.ajustor.mushoku.registry.MkCharacters.type(profile.getKey()),
						entity -> entity instanceof com.ajustor.mushoku.character.CharacterEntity c && c.hasOwner()
								? new CompanionHuman(c, profile.getValue()) : null);
			}
		}

		static void setRace(ServerPlayer player, Race race) {
			HearthbornApi.get().setRace(player, MushokuHearthborn.raceId(race));
		}
	}
}
