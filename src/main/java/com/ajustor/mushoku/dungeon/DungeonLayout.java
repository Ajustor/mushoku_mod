package com.ajustor.mushoku.dungeon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Le plan d'un donjon, tiré d'une graine : des salles closes, sans couloir, reliées par des cercles de
 * téléportation comme le labyrinthe de téléportation du roman. On ne voit pas où mène un cercle avant d'y
 * entrer ; certaines salles sont des culs-de-sac, quelques boucles égarent, et le gardien attend au plus
 * profond, derrière un seul cercle.
 * <p>
 * Pur calcul : même graine, même plan.
 */
public record DungeonLayout(DungeonRank rank, List<Room> rooms, List<Link> links, List<Trap> traps) {
	public enum Kind {
		ENTRANCE, COMBAT, TREASURE, GUARDIAN
	}

	/** Une salle, sa nature et sa profondeur (le nombre de cercles depuis l'entrée, par le plus court chemin). */
	public record Room(int index, Kind kind, int depth) {
	}

	/** Deux cercles jumeaux : celui de la place {@code slotA} de la salle {@code a}, et celui de {@code slotB} dans {@code b}. */
	public record Link(int a, int slotA, int b, int slotB) {
	}

	/**
	 * Un cercle piégé, à la place {@code slot} de la salle {@code room} : rien ne le distingue des autres,
	 * mais il ne mène qu'à l'entrée, et sans retour.
	 */
	public record Trap(int room, int slot) {
	}

	/** Quatre places de cercle par salle, une contre chaque mur. */
	public static final int SLOTS = 4;
	private static final int TREASURES = 2;

	public static DungeonLayout generate(long seed, DungeonRank rank) {
		Random random = new Random(seed);
		final int count = rank.rooms();
		final int loopCount = rank.loops();
		int[] degree = new int[count];
		List<Link> links = new ArrayList<>();
		// Un arbre au hasard : chaque salle s'accroche à une salle déjà posée qui a encore une place libre.
		for (int i = 1; i < count; i++) {
			List<Integer> open = new ArrayList<>();
			for (int j = 0; j < i; j++) {
				if (degree[j] < SLOTS - 1) {
					open.add(j);
				}
			}
			int parent = open.get(random.nextInt(open.size()));
			links.add(new Link(parent, degree[parent]++, i, degree[i]++));
		}
		int[] depth = depths(links, count);
		// Le gardien : la salle la plus profonde. Il n'y a qu'un cercle pour l'atteindre.
		int guardian = 0;
		for (int i = 0; i < count; i++) {
			if (degree[i] == 1 && depth[i] >= depth[guardian]) {
				guardian = i;
			}
		}
		// Quelques boucles pour égarer, jamais vers le gardien ni l'entrée, et jamais un raccourci vers lui.
		for (int tries = 0, added = 0; tries < 20 && added < loopCount; tries++) {
			int a = 1 + random.nextInt(count - 1);
			int b = 1 + random.nextInt(count - 1);
			if (a == b || a == guardian || b == guardian || degree[a] >= SLOTS || degree[b] >= SLOTS || linked(links, a, b)) {
				continue;
			}
			Link loop = new Link(a, degree[a], b, degree[b]);
			links.add(loop);
			// Une boucle ne doit pas raccourcir le chemin du gardien.
			if (depths(links, count)[guardian] < depth[guardian]) {
				links.remove(links.size() - 1);
				continue;
			}
			degree[a]++;
			degree[b]++;
			added++;
		}
		depth = depths(links, count);
		Kind[] kinds = new Kind[count];
		java.util.Arrays.fill(kinds, Kind.COMBAT);
		kinds[0] = Kind.ENTRANCE;
		kinds[guardian] = Kind.GUARDIAN;
		// Les trésors dans les culs-de-sac : il faut s'y égarer pour les trouver.
		List<Integer> deadEnds = new ArrayList<>();
		for (int i = 1; i < count; i++) {
			if (i != guardian && degree[i] == 1) {
				deadEnds.add(i);
			}
		}
		java.util.Collections.shuffle(deadEnds, random);
		for (int k = 0; k < Math.min(TREASURES, deadEnds.size()); k++) {
			kinds[deadEnds.get(k)] = Kind.TREASURE;
		}
		// Les pièges : une place libre, dans une salle de combat déjà profonde.
		List<Trap> traps = new ArrayList<>();
		List<Integer> deep = new ArrayList<>();
		for (int i = 1; i < count; i++) {
			if (kinds[i] == Kind.COMBAT && depth[i] >= 2 && degree[i] < SLOTS) {
				deep.add(i);
			}
		}
		java.util.Collections.shuffle(deep, random);
		for (int k = 0; k < Math.min(rank.traps(), deep.size()); k++) {
			int room = deep.get(k);
			traps.add(new Trap(room, degree[room]++));
		}
		List<Room> rooms = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			rooms.add(new Room(i, kinds[i], depth[i]));
		}
		return new DungeonLayout(rank, List.copyOf(rooms), List.copyOf(links), List.copyOf(traps));
	}

	private static boolean linked(List<Link> links, int a, int b) {
		return links.stream().anyMatch(l -> l.a() == a && l.b() == b || l.a() == b && l.b() == a);
	}

	private static int[] depths(List<Link> links, int count) {
		int[] depth = new int[count];
		java.util.Arrays.fill(depth, -1);
		depth[0] = 0;
		ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(0));
		while (!queue.isEmpty()) {
			int room = queue.poll();
			for (Link l : links) {
				int next = l.a() == room ? l.b() : l.b() == room ? l.a() : -1;
				if (next >= 0 && depth[next] < 0) {
					depth[next] = depth[room] + 1;
					queue.add(next);
				}
			}
		}
		return depth;
	}

	public Room guardian() {
		return rooms.stream().filter(r -> r.kind() == Kind.GUARDIAN).findFirst().orElseThrow();
	}

	/** Les salles qu'on peut atteindre depuis l'entrée. */
	public Set<Integer> reachable() {
		Set<Integer> seen = new HashSet<>();
		for (Room r : rooms) {
			if (r.depth() >= 0) {
				seen.add(r.index());
			}
		}
		return seen;
	}
}
