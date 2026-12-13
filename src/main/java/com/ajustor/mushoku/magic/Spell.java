package com.ajustor.mushoku.magic;

import net.minecraft.network.chat.Component;

/**
 * Un sort qu'on peut lancer : un des sorts du roman, ou un sort créé de toutes pièces par le joueur.
 *
 * @param id         identifiant stable ({@code water_ball}, ou {@code custom_3} pour un sort créé)
 * @param power      puissance de 1 à 5 : les dégâts, la taille de la zone, la durée
 * @param manaCost   coût en mana avant les bonus de race et de bâton
 * @param cooldown   ticks avant de pouvoir relancer ce sort
 * @param chantTicks durée d'une récitation à voix normale
 * @param customName nom donné par le joueur, ou {@code null} pour un sort du roman
 * @param secondary  l'école mêlée à {@code element}, ou {@code null}
 */
public record Spell(String id, Element element, SpellRank rank, SpellForm form, int power, float manaCost, int cooldown,
		int chantTicks, String customName, Element secondary) {
	public Spell(String id, Element element, SpellRank rank, SpellForm form, int power, float manaCost, int cooldown,
			int chantTicks, String customName) {
		this(id, element, rank, form, power, manaCost, cooldown, chantTicks, customName, null);
	}

	/** La combinaison de deux écoles (un sort créé avec un mot de fusion), ou {@code null}. */
	public Fusion fusion() {
		return Fusion.of(element, secondary);
	}

	public boolean custom() {
		return customName != null;
	}

	/** Le serveur refuse une incantation finie plus vite que ça. */
	public int minChantTicks() {
		return chantTicks / 2;
	}

	public Component displayName() {
		return custom() ? Component.literal(customName) : Component.translatable(translationKey());
	}

	public String translationKey() {
		return "spell.mushoku." + id;
	}

	/** La clé de l'incantation dans les fichiers de langue (sorts du roman seulement). */
	public String incantationKey() {
		return translationKey() + ".incantation";
	}
}
