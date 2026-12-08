package com.ajustor.mushoku.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Les quêtes racontées d'un joueur : celles en cours (l'étape et où il en est) et celles déjà finies.
 */
public record StoryData(Map<String, Progress> active, List<String> done) {
	/** L'étape en cours (steps().size() quand il ne reste qu'à revenir voir le personnage) et son compte. */
	public record Progress(int step, int count) {
		public static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("step").forGetter(Progress::step),
				Codec.INT.fieldOf("count").forGetter(Progress::count)
		).apply(i, Progress::new));
	}

	public static final StoryData DEFAULT = new StoryData(Map.of(), List.of());

	public static final Codec<StoryData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Progress.CODEC).fieldOf("active").forGetter(StoryData::active),
			Codec.STRING.listOf().fieldOf("done").forGetter(StoryData::done)
	).apply(i, StoryData::new));

	public StoryData with(String id, Progress progress) {
		Map<String, Progress> map = new HashMap<>(active);
		map.put(id, progress);
		return new StoryData(map, done);
	}

	public StoryData finish(String id) {
		Map<String, Progress> map = new HashMap<>(active);
		map.remove(id);
		List<String> list = new ArrayList<>(done);
		list.add(id);
		return new StoryData(map, list);
	}
}
