package com.ajustor.mushoku.compat.hearthborn;

import com.ajustor.hearthborn.api.HearthbornApi;
import com.ajustor.hearthborn.api.HearthbornPlugin;
import com.ajustor.hearthborn.api.HearthbornRegistrar;
import com.ajustor.mushoku.race.Race;

/**
 * Le plugin Mushoku pour Hearthborn (entrypoint {@code hearthborn}, appelé seulement si Hearthborn est là) : les races
 * du Monde aux Six Faces deviennent des races Hearthborn, héritées par les enfants. On ne les choisit pas dans l'éditeur
 * de Hearthborn mais dans l'écran de race de Mushoku ; Mushoku garde leur corps (taille, vie, dons) et leurs traits
 * (oreilles, barbe, queue...).
 */
public class MushokuHearthborn implements HearthbornPlugin {
	/** L'identifiant Hearthborn d'une race Mushoku : l'humain est l'humain de Hearthborn. */
	public static String raceId(Race race) {
		return race == Race.HUMAN ? HearthbornApi.HUMAN : "mushoku:" + race.getSerializedName();
	}

	@Override
	public void register(HearthbornRegistrar registrar) {
		for (Race race : Race.values()) {
			if (race != Race.HUMAN) {
				registrar.race(com.ajustor.hearthborn.api.race.Race.of(raceId(race)).withSelectable(false));
			}
		}
	}
}
