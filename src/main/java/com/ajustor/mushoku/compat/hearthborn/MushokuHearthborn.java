package com.ajustor.mushoku.compat.hearthborn;

import com.ajustor.hearthborn.api.HearthbornApi;
import com.ajustor.hearthborn.api.HearthbornPlugin;
import com.ajustor.hearthborn.api.HearthbornRegistrar;
import com.ajustor.mushoku.race.Race;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Le plugin Mushoku pour Hearthborn (entrypoint {@code hearthborn}, appelé seulement si Hearthborn est là) : les races
 * du Monde aux Six Faces deviennent des races Hearthborn, héritées par les enfants. On ne les choisit pas dans l'éditeur
 * de Hearthborn mais dans l'écran de race de Mushoku. Leur taille passe par Hearthborn : le gène de taille est borné
 * autour de celle de la race (Mushoku n'ajoute plus la sienne, voir {@link HearthbornCompat#loaded}). Mushoku garde le
 * reste de leur corps (vie, vitesse, dons). Leurs traits (oreilles, barbe, queue...) deviennent des parties du corps
 * Hearthborn, dessinées sur tout humain de la race ; Mushoku ne les dessine plus lui-même. Deux races différentes
 * donnent un enfant hybride : chaque paire a le sien.
 */
public class MushokuHearthborn implements HearthbornPlugin {
	/** L'identifiant Hearthborn d'une race Mushoku : l'humain est l'humain de Hearthborn. */
	public static String raceId(Race race) {
		return race == Race.HUMAN ? HearthbornApi.HUMAN : "mushoku:" + race.getSerializedName();
	}

	/** Autour de la taille de la race, chacun a la sienne. */
	private static final double HEIGHT_SPREAD = 0.07;

	/** Les traits d'une race pure (parties du corps de assets/mushoku/hearthborn/body_parts, tools/hearthborn_parts.py). */
	static List<String> parts(Race race) {
		return switch (race) {
			case HUMAN -> List.of();
			case ELF -> List.of("mushoku:elf_ears");
			case DWARF -> List.of("mushoku:dwarf_beard");
			case BEASTFOLK -> List.of("mushoku:beast_ears", "mushoku:beast_tail");
			case MIGURD -> List.of("mushoku:migurd_braids");
			case SUPERD -> List.of("mushoku:superd_jewel");
		};
	}

	/** Ce qu'une race transmet, atténué, à un hybride. */
	private static List<String> halfParts(Race race) {
		return switch (race) {
			case HUMAN -> List.of();
			case ELF -> List.of("mushoku:elf_ears_short");
			case DWARF -> List.of("mushoku:dwarf_beard_short");
			case BEASTFOLK -> List.of("mushoku:beast_ears_small");
			case MIGURD -> List.of("mushoku:migurd_braids_short");
			case SUPERD -> List.of("mushoku:superd_jewel_small");
		};
	}

	/** Les traits d'un hybride : la moitié de chaque parent. Elfe et homme-bête : les oreilles elfes et la queue. */
	static List<String> hybridParts(Race a, Race b) {
		Set<Race> pair = EnumSet.of(a, b);
		if (pair.equals(EnumSet.of(Race.ELF, Race.BEASTFOLK))) {
			return List.of("mushoku:elf_ears_short", "mushoku:beast_tail_short");
		}
		List<String> parts = new ArrayList<>(halfParts(a));
		parts.addAll(halfParts(b));
		return parts;
	}

	/** L'hybride de deux races différentes : « half_elf » avec un humain, sinon « elf_dwarf » (ordre des races). */
	public static String hybridId(Race a, Race b) {
		Race first = a.ordinal() < b.ordinal() ? a : b;
		Race second = first == a ? b : a;
		return first == Race.HUMAN ? "mushoku:half_" + second.getSerializedName()
				: "mushoku:" + first.getSerializedName() + "_" + second.getSerializedName();
	}

	@Override
	public void register(HearthbornRegistrar registrar) {
		Race[] races = Race.values();
		for (Race race : races) {
			if (race != Race.HUMAN) {
				registrar.race(com.ajustor.hearthborn.api.race.Race.of(raceId(race))
						.withHeight(race.scale() - HEIGHT_SPREAD, race.scale() + HEIGHT_SPREAD)
						.withBodyParts(parts(race).toArray(String[]::new))
						.withSelectable(false));
			}
		}
		// Chaque paire a son hybride : taille entre les deux, traits atténués des deux.
		for (int i = 0; i < races.length; i++) {
			for (int j = i + 1; j < races.length; j++) {
				Race a = races[i];
				Race b = races[j];
				String id = hybridId(a, b);
				double scale = (a.scale() + b.scale()) / 2;
				registrar.race(com.ajustor.hearthborn.api.race.Race.of(id)
						.withHeight(scale - HEIGHT_SPREAD, scale + HEIGHT_SPREAD)
						.withBodyParts(hybridParts(a, b).toArray(String[]::new))
						.withSelectable(false));
				registrar.hybrid(raceId(a), raceId(b), id);
			}
		}
	}
}
