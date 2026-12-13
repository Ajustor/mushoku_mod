package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.race.Race;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Tout ce que le joueur sait de la magie : sa race, son mana, les sorts appris et leur maîtrise, ses
 * sorts créés, et son aptitude au lancer sans incantation. Sauvegardé avec le joueur, gardé à la mort,
 * et envoyé à son seul client.
 * <p>
 * Une donnée immuable : chaque changement en fait une nouvelle, que {@link MagicState} attache au
 * joueur (c'est ce qui déclenche la synchronisation).
 */
public record MagicData(Race race, boolean raceChosen, float mana, float maxMana, Map<String, Float> mastery,
		Set<String> learned, List<CustomSpell> customSpells, String selected, float silentAptitude, int nextCustomId) {
	/** La maîtrise complète d'un sort. */
	public static final float MAX_MASTERY = 100;
	/** En deçà de cette maîtrise, on ne peut même pas tenter de lancer le sort sans incantation. */
	public static final float SILENT_THRESHOLD = 25;
	public static final int MAX_CUSTOM_SPELLS = 12;

	public static final Codec<MagicData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Race.CODEC.optionalFieldOf("race", Race.HUMAN).forGetter(MagicData::race),
			Codec.BOOL.optionalFieldOf("race_chosen", false).forGetter(MagicData::raceChosen),
			Codec.FLOAT.optionalFieldOf("mana", 0f).forGetter(MagicData::mana),
			Codec.FLOAT.optionalFieldOf("max_mana", (float) Race.HUMAN.baseMana()).forGetter(MagicData::maxMana),
			Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("mastery", Map.of()).forGetter(MagicData::mastery),
			Codec.STRING.listOf().<Set<String>>xmap(LinkedHashSet::new, ArrayList::new)
					.optionalFieldOf("learned", Set.of()).forGetter(MagicData::learned),
			CustomSpell.CODEC.listOf().optionalFieldOf("custom_spells", List.of()).forGetter(MagicData::customSpells),
			Codec.STRING.optionalFieldOf("selected", "").forGetter(MagicData::selected),
			Codec.FLOAT.optionalFieldOf("silent_aptitude", 0f).forGetter(MagicData::silentAptitude),
			Codec.INT.optionalFieldOf("next_custom_id", 0).forGetter(MagicData::nextCustomId)
	).apply(i, MagicData::new));

	public static final MagicData DEFAULT = new MagicData(Race.HUMAN, false, Race.HUMAN.baseMana(), Race.HUMAN.baseMana(),
			Map.of(), Set.of(), List.of(), "", 0, 0);

	public MagicData {
		mastery = Map.copyOf(mastery);
		learned = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(learned));
		customSpells = List.copyOf(customSpells);
	}

	// ---- Lecture ------------------------------------------------------------------------------

	/** Un sort que ce joueur connaît : un sort du roman appris, ou un de ses sorts créés. */
	public Optional<Spell> spell(String id) {
		if (learned.contains(id)) {
			return Spells.get(id);
		}
		return customSpells.stream().filter(c -> c.id().equals(id)).findFirst().map(CustomSpell::toSpell);
	}

	public Optional<CustomSpell> custom(String id) {
		return customSpells.stream().filter(c -> c.id().equals(id)).findFirst();
	}

	/** Tous les sorts que le joueur peut lancer, dans l'ordre du grimoire. */
	public List<Spell> knownSpells() {
		List<Spell> spells = new ArrayList<>();
		for (Spell spell : Spells.all()) {
			if (learned.contains(spell.id())) {
				spells.add(spell);
			}
		}
		customSpells.forEach(c -> spells.add(c.toSpell()));
		return spells;
	}

	public float mastery(String id) {
		return mastery.getOrDefault(id, 0f);
	}

	/** Le plus haut rang connu dans une école, ou vide si l'école est inconnue. */
	public Optional<SpellRank> highestRank(Element element) {
		SpellRank best = null;
		for (String id : learned) {
			Spell spell = Spells.get(id).orElse(null);
			if (spell != null && spell.element() == element && (best == null || spell.rank().atLeast(best))) {
				best = spell.rank();
			}
		}
		return Optional.ofNullable(best);
	}

	/** Le meilleur niveau de maîtrise atteint par un sort de cette école et de ce rang. */
	public float bestMastery(Element element, SpellRank rank) {
		float best = 0;
		for (String id : learned) {
			Spell spell = Spells.get(id).orElse(null);
			if (spell != null && spell.element() == element && spell.rank() == rank) {
				best = Math.max(best, mastery(id));
			}
		}
		return best;
	}

	/**
	 * Chance de réussir le sort sans incantation. Il faut connaître le sort assez bien (25 de maîtrise),
	 * puis la maîtrise du sort et l'aptitude générale au muei s'additionnent : qui a compris le
	 * principe une fois, comme Rudeus, le retrouve vite pour d'autres sorts.
	 */
	public float silentChance(Spell spell) {
		float mastery = mastery(spell.id());
		if (mastery < SILENT_THRESHOLD) {
			return 0;
		}
		float fromMastery = (mastery - SILENT_THRESHOLD) / (MAX_MASTERY - SILENT_THRESHOLD) * 0.6f;
		float fromAptitude = silentAptitude / 100f * 0.6f;
		// Les rangs élevés résistent : un sort saint sans incantation est un exploit.
		float rankPenalty = 1f - spell.rank().ordinal() * 0.08f;
		return Math.clamp((fromMastery + fromAptitude) * rankPenalty, 0.05f, 1f);
	}

	// ---- Changements --------------------------------------------------------------------------

	public MagicData withRace(Race newRace) {
		// La réserve gagnée par l'entraînement reste : on change de corps, pas d'expérience.
		float trained = Math.max(0, maxMana - race.baseMana());
		float newMax = newRace.baseMana() + trained;
		return new MagicData(newRace, true, Math.min(mana, newMax), newMax, mastery, learned, customSpells, selected,
				silentAptitude, nextCustomId);
	}

	public MagicData withMana(float newMana) {
		return new MagicData(race, raceChosen, Math.clamp(newMana, 0, maxMana), maxMana, mastery, learned, customSpells,
				selected, silentAptitude, nextCustomId);
	}

	public MagicData withMaxMana(float newMax) {
		float max = Math.max(1, newMax);
		return new MagicData(race, raceChosen, Math.min(mana, max), max, mastery, learned, customSpells, selected,
				silentAptitude, nextCustomId);
	}

	public MagicData withMastery(String id, float value) {
		Map<String, Float> map = new HashMap<>(mastery);
		map.put(id, Math.clamp(value, 0, MAX_MASTERY));
		return new MagicData(race, raceChosen, mana, maxMana, map, learned, customSpells, selected, silentAptitude,
				nextCustomId);
	}

	public MagicData withSilentAptitude(float value) {
		return new MagicData(race, raceChosen, mana, maxMana, mastery, learned, customSpells, selected,
				Math.clamp(value, 0, 100), nextCustomId);
	}

	public MagicData learn(String id) {
		Set<String> set = new LinkedHashSet<>(learned);
		set.add(id);
		String sel = selected.isEmpty() ? id : selected;
		return new MagicData(race, raceChosen, mana, maxMana, mastery, set, customSpells, sel, silentAptitude, nextCustomId);
	}

	public MagicData forget(String id) {
		Set<String> set = new LinkedHashSet<>(learned);
		set.remove(id);
		List<CustomSpell> customs = new ArrayList<>(customSpells);
		customs.removeIf(c -> c.id().equals(id));
		String sel = selected.equals(id) ? "" : selected;
		return new MagicData(race, raceChosen, mana, maxMana, mastery, set, customs, sel, silentAptitude, nextCustomId);
	}

	public MagicData select(String id) {
		return new MagicData(race, raceChosen, mana, maxMana, mastery, learned, customSpells, id, silentAptitude,
				nextCustomId);
	}

	/** Un sort inventé par un autre, appris sur un parchemin : il prend un identifiant de ce joueur. */
	public MagicData addCopy(CustomSpell spell) {
		List<CustomSpell> customs = new ArrayList<>(customSpells);
		String id = "custom_" + nextCustomId;
		customs.add(new CustomSpell(id, spell.name(), spell.incantation(), spell.element(), spell.form(), spell.power(),
				spell.manaCost(), spell.words(), spell.secondary()));
		return new MagicData(race, raceChosen, mana, maxMana, mastery, learned, customs, selected, silentAptitude,
				nextCustomId + 1);
	}

	/** Ce joueur a-t-il déjà ce sort inventé (même incantation) ? */
	public boolean knowsCustom(CustomSpell spell) {
		return customSpells.stream().anyMatch(c -> c.incantation().equals(spell.incantation()));
	}

	public MagicData addCustom(String name, String incantation, IncantationParser.Success parsed) {
		List<CustomSpell> customs = new ArrayList<>(customSpells);
		String id = "custom_" + nextCustomId;
		customs.add(new CustomSpell(id, parsed.name().isEmpty() ? name : parsed.name(), incantation, parsed.element(),
				parsed.form(), parsed.power(), parsed.manaCost(), parsed.words(), java.util.Optional.ofNullable(parsed.secondary())));
		return new MagicData(race, raceChosen, mana, maxMana, mastery, learned, customs, id, silentAptitude,
				nextCustomId + 1);
	}
}
