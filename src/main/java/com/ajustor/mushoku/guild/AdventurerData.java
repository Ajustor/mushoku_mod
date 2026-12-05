package com.ajustor.mushoku.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Le dossier d'un aventurier à la guilde : inscrit ou non, son rang, ses points, les quêtes en cours et
 * celles déjà rendues aujourd'hui (pour ne pas reprendre deux fois la même).
 */
public record AdventurerData(boolean registered, AdventurerRank rank, int points, List<Active> active, List<String> done,
		int completed) {
	/** Une quête en cours, et où on en est. */
	public record Active(Quest quest, int progress) {
		public static final Codec<Active> CODEC = RecordCodecBuilder.create(i -> i.group(
				Quest.CODEC.fieldOf("quest").forGetter(Active::quest),
				Codec.INT.fieldOf("progress").forGetter(Active::progress)
		).apply(i, Active::new));

		public boolean finished() {
			return progress >= quest.count();
		}
	}

	/** On ne garde pas plus de trois quêtes à la fois. */
	public static final int MAX_ACTIVE = 3;

	public static final AdventurerData DEFAULT = new AdventurerData(false, AdventurerRank.F, 0, List.of(), List.of(), 0);

	public static final Codec<AdventurerData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("registered").forGetter(AdventurerData::registered),
			AdventurerRank.CODEC.fieldOf("rank").forGetter(AdventurerData::rank),
			Codec.INT.fieldOf("points").forGetter(AdventurerData::points),
			Active.CODEC.listOf().fieldOf("active").forGetter(AdventurerData::active),
			Codec.STRING.listOf().fieldOf("done").forGetter(AdventurerData::done),
			Codec.INT.fieldOf("completed").forGetter(AdventurerData::completed)
	).apply(i, AdventurerData::new));

	public AdventurerData register() {
		return new AdventurerData(true, rank, points, active, done, completed);
	}

	public boolean has(String questId) {
		return active.stream().anyMatch(a -> a.quest().id().equals(questId));
	}

	public AdventurerData accept(Quest quest) {
		List<Active> list = new ArrayList<>(active);
		list.add(new Active(quest, 0));
		return new AdventurerData(registered, rank, points, list, done, completed);
	}

	public AdventurerData withProgress(String questId, int progress) {
		List<Active> list = new ArrayList<>();
		for (Active a : active) {
			list.add(a.quest().id().equals(questId) ? new Active(a.quest(), Math.min(progress, a.quest().count())) : a);
		}
		return new AdventurerData(registered, rank, points, list, done, completed);
	}

	public AdventurerData remove(String questId) {
		List<Active> list = new ArrayList<>(active);
		list.removeIf(a -> a.quest().id().equals(questId));
		return new AdventurerData(registered, rank, points, list, done, completed);
	}

	/** La quête est rendue : elle quitte la liste, ses points s'ajoutent, et on monte de rang si on peut. */
	public AdventurerData complete(Quest quest, long day) {
		List<String> doneToday = new ArrayList<>(done.stream().filter(id -> id.startsWith(day + ":")).toList());
		doneToday.add(quest.id());
		AdventurerRank r = rank;
		int p = points + quest.points();
		while (r != AdventurerRank.S && p >= r.pointsToNext()) {
			p -= r.pointsToNext();
			r = r.next();
		}
		return new AdventurerData(registered, r, p, remove(quest.id()).active(), doneToday, completed + 1);
	}
}
