package com.ajustor.mushoku.sword;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Ce que le joueur sait de l'escrime : les techniques apprises, leur maîtrise, et la technique prête.
 * Une donnée immuable, gardée à la mort et envoyée à son seul client.
 */
public record SwordData(List<String> learned, Map<String, Float> mastery, String selected) {
	public static final float MAX_MASTERY = 100;
	/** La maîtrise de la technique de base qu'il faut pour apprendre la technique avancée. */
	public static final float TO_ADVANCE = 20;

	public static final SwordData DEFAULT = new SwordData(List.of(), Map.of(), "");

	public static final Codec<SwordData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.listOf().optionalFieldOf("learned", List.of()).forGetter(SwordData::learned),
			Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("mastery", Map.of()).forGetter(SwordData::mastery),
			Codec.STRING.optionalFieldOf("selected", "").forGetter(SwordData::selected)
	).apply(i, SwordData::new));

	public SwordData {
		learned = List.copyOf(learned);
		mastery = Map.copyOf(mastery);
	}

	public boolean knows(Technique t) {
		return learned.contains(t.id());
	}

	public List<Technique> techniques() {
		List<Technique> list = new ArrayList<>();
		for (Technique t : Technique.values()) {
			if (knows(t)) {
				list.add(t);
			}
		}
		return list;
	}

	public float mastery(Technique t) {
		return mastery.getOrDefault(t.id(), 0f);
	}

	/** La technique prête : celle choisie, ou à défaut la première apprise. */
	public Optional<Technique> ready() {
		return Technique.byId(selected).filter(this::knows).or(() -> techniques().stream().findFirst());
	}

	public SwordData learn(Technique t) {
		if (knows(t)) {
			return this;
		}
		List<String> list = new ArrayList<>(learned);
		list.add(t.id());
		return new SwordData(list, mastery, selected.isEmpty() ? t.id() : selected);
	}

	public SwordData select(Technique t) {
		return knows(t) ? new SwordData(learned, mastery, t.id()) : this;
	}

	public SwordData practice(Technique t, float amount) {
		Map<String, Float> map = new HashMap<>(mastery);
		map.put(t.id(), Math.min(MAX_MASTERY, mastery(t) + amount));
		return new SwordData(learned, map, selected);
	}
}
