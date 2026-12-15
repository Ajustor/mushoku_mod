package com.ajustor.mushoku.compat.hearthborn;

import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.race.Race;

import java.util.EnumMap;
import java.util.Map;

/**
 * Les compagnons qu'on peut fréquenter, épouser, et avec qui avoir des enfants : les adultes seulement (ni Aisha ni
 * Norn). Chacun a son sexe, sa race et ses couleurs, fixés dans son génome pour que ses enfants lui ressemblent ; son
 * apparence reste celle du roman. Hors de cette table, un personnage n'est pas un humain de Hearthborn. Sans classe de
 * Hearthborn : lue aussi sans lui.
 */
public final class Companions {
	/**
	 * Un compagnon adulte. Couleurs entre 0 et 1, sur les gènes de Hearthborn : peau (mélanine), cheveux (foncé, roux),
	 * yeux (teinte : bleu, vert, noisette, brun ; nuance). Les cheveux bleus ou verts du roman n'existent pas dans ses
	 * gènes : on prend la couleur naturelle la plus proche.
	 */
	public record Profile(boolean female, Race race, double melanin, double hairDark, double hairRed, double eyeHue,
			double eyeShade, double chest) {
	}

	public static final Map<NovelCharacter, Profile> PROFILES = new EnumMap<>(NovelCharacter.class);

	static {
		PROFILES.put(NovelCharacter.PAUL, new Profile(false, Race.HUMAN, 0.15, 0.55, 0.1, 0.8, 0.5, 0.1));
		PROFILES.put(NovelCharacter.ROXY, new Profile(true, Race.MIGURD, 0.1, 0.45, 0, 0.0, 0.45, 0.25));
		PROFILES.put(NovelCharacter.GHISLAINE, new Profile(true, Race.BEASTFOLK, 0.85, 0.85, 0, 0.65, 0.5, 0.7));
		PROFILES.put(NovelCharacter.RUIJERD, new Profile(false, Race.SUPERD, 0.2, 0.7, 0, 0.9, 0.35, 0.1));
		PROFILES.put(NovelCharacter.ERIS, new Profile(true, Race.HUMAN, 0.1, 0.15, 1.0, 0.8, 0.45, 0.5));
		PROFILES.put(NovelCharacter.SYLPHIE, new Profile(true, Race.HUMAN, 0.05, 0.0, 0, 0.4, 0.55, 0.3));
		PROFILES.put(NovelCharacter.RUDEUS, new Profile(false, Race.HUMAN, 0.12, 0.6, 0.1, 0.8, 0.5, 0.1));
	}

	/** Le lien qu'il faut avec son maître pour chaque étape (se fréquenter, se fiancer, se marier, un enfant). */
	public static final int COURT = 30;
	public static final int ENGAGE = 60;
	public static final int MARRY = 80;

	private Companions() {
	}
}
