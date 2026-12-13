package com.ajustor.mushoku.magic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Un sort créé de toutes pièces : le joueur en a écrit l'incantation, le serveur y a reconnu une
 * école, une forme et une puissance (voir {@link IncantationParser}).
 *
 * @param words     nombre de mots de l'incantation, qui fixe la durée de la récitation
 * @param secondary l'école mêlée à {@code element} par un mot de fusion
 */
public record CustomSpell(String id, String name, String incantation, Element element, SpellForm form, int power,
		float manaCost, int words, java.util.Optional<Element> secondary) {
	public CustomSpell(String id, String name, String incantation, Element element, SpellForm form, int power,
			float manaCost, int words) {
		this(id, name, incantation, element, form, power, manaCost, words, java.util.Optional.empty());
	}

	public static final Codec<CustomSpell> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("id").forGetter(CustomSpell::id),
			Codec.STRING.fieldOf("name").forGetter(CustomSpell::name),
			Codec.STRING.fieldOf("incantation").forGetter(CustomSpell::incantation),
			Element.CODEC.fieldOf("element").forGetter(CustomSpell::element),
			SpellForm.CODEC.fieldOf("form").forGetter(CustomSpell::form),
			Codec.INT.fieldOf("power").forGetter(CustomSpell::power),
			Codec.FLOAT.fieldOf("mana_cost").forGetter(CustomSpell::manaCost),
			Codec.INT.fieldOf("words").forGetter(CustomSpell::words),
			// Absent des sorts créés avant les combinaisons : ils restent d'une seule école.
			Element.CODEC.optionalFieldOf("secondary").forGetter(CustomSpell::secondary)
	).apply(i, CustomSpell::new));

	/** Un mot dit à voix normale prend environ trois dixièmes de seconde. */
	public static final int TICKS_PER_WORD = 6;

	public Spell toSpell() {
		SpellRank rank = SpellRank.values()[Math.min(power - 1, SpellRank.values().length - 1)];
		int cooldown = 10 + 20 * (power - 1) * (form == SpellForm.BALL ? 1 : 2);
		return new Spell(id, element, rank, form, power, manaCost, cooldown, Math.max(20, words * TICKS_PER_WORD), name,
				secondary.orElse(null));
	}
}
