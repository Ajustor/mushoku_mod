package com.ajustor.mushoku.compat.hearthborn;

import com.ajustor.hearthborn.api.Appearance;
import com.ajustor.hearthborn.api.HearthbornApi;
import com.ajustor.hearthborn.api.HearthbornHuman;
import com.ajustor.hearthborn.api.Sex;
import com.ajustor.hearthborn.api.family.Consent;
import com.ajustor.hearthborn.api.family.Request;
import com.ajustor.hearthborn.genetics.BaseGenes;
import com.ajustor.hearthborn.genetics.GeneValue;
import com.ajustor.hearthborn.genetics.Genome;
import com.ajustor.mushoku.character.CharacterEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * Un compagnon recruté, vu par Hearthborn. Il ne répond qu'à celui qui l'a recruté, et seulement quand leur lien est
 * assez fort pour l'étape demandée ; jamais à un autre PNJ. Jamais « demander à un joueur » : il décide lui-même.
 */
public record CompanionHuman(CharacterEntity companion, Companions.Profile profile) implements HearthbornHuman {
	public static int needed(Request request) {
		return switch (request) {
			case COURT -> Companions.COURT;
			case ENGAGE -> Companions.ENGAGE;
			case MARRY, CHILD -> Companions.MARRY;
		};
	}

	@Override
	public LivingEntity asEntity() {
		return companion;
	}

	@Override
	public Consent consent(Request request, HearthbornHuman from) {
		if (!(from.asEntity() instanceof Player player) || companion.owner().filter(player::equals).isEmpty()) {
			return Consent.REFUSE;
		}
		int bond = companion.bond();
		if (bond < needed(request)) {
			player.sendSystemMessage(Component.translatable("character.mushoku.says", companion.getDisplayName(),
					Component.translatable("companion.mushoku.not_yet", bond, needed(request))));
			return Consent.REFUSE;
		}
		return Consent.ACCEPT;
	}

	@Override
	public Genome startGenome() {
		// La taille reste celle du roman (son rendu la donne) : le gène vaut l'échelle 1.
		return new Genome(Map.of(
				HearthbornApi.RACE_GENE, new GeneValue.Category(MushokuHearthborn.raceId(profile.race())),
				BaseGenes.HEIGHT, new GeneValue.Continuous(BaseGenes.heightGene(1.0)),
				BaseGenes.MELANIN, new GeneValue.Continuous(profile.melanin()),
				BaseGenes.HAIR_DARK, new GeneValue.Continuous(profile.hairDark()),
				BaseGenes.HAIR_RED, new GeneValue.Continuous(profile.hairRed()),
				BaseGenes.EYE_HUE, new GeneValue.Continuous(profile.eyeHue()),
				BaseGenes.EYE_SHADE, new GeneValue.Continuous(profile.eyeShade()),
				// Fertile : le compagnon peut avoir des enfants.
				BaseGenes.FERTILITY, GeneValue.Alleles.DOMINANT));
	}

	@Override
	public Appearance startAppearance() {
		boolean female = profile.female();
		return new Appearance(female ? Sex.FEMALE : Sex.MALE, 0.5, 0.5, profile.chest(),
				female ? "hearthborn:long" : "hearthborn:short", "", "hearthborn:tunic", false, true);
	}
}
