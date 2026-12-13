package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.dungeon.DungeonLayout;
import com.ajustor.mushoku.dungeon.DungeonLayout.Kind;
import com.ajustor.mushoku.dungeon.DungeonRank;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le plan d'un donjon : tout se rejoint, le gardien est au fond derrière un seul cercle, les pièges ne
 * prennent la place d'aucun passage, le rang fait la taille, et la graine décide de tout.
 */
class DungeonLayoutTest {
	@Test
	void everyLayoutIsSound() {
		for (DungeonRank rank : DungeonRank.values()) {
			for (long seed = 0; seed < 1000; seed++) {
				String where = rank + ", graine " + seed;
				DungeonLayout layout = DungeonLayout.generate(seed, rank);
				int count = rank.rooms();
				assertEquals(count, layout.rooms().size());
				assertEquals(count, layout.reachable().size(), "salle isolée, " + where);
				assertEquals(Kind.ENTRANCE, layout.rooms().getFirst().kind());
				assertEquals(1, layout.rooms().stream().filter(r -> r.kind() == Kind.GUARDIAN).count(), where);
				DungeonLayout.Room guardian = layout.guardian();
				int deepest = layout.rooms().stream().mapToInt(DungeonLayout.Room::depth).max().orElseThrow();
				assertTrue(guardian.depth() >= Math.max(1, deepest - 1), "gardien trop près, " + where);
				int[] degree = new int[count];
				Set<String> slots = new HashSet<>();
				for (DungeonLayout.Link l : layout.links()) {
					assertNotEquals(l.a(), l.b());
					degree[l.a()]++;
					degree[l.b()]++;
					// Une place de cercle ne sert qu'une fois.
					assertTrue(slots.add(l.a() + ":" + l.slotA()), where);
					assertTrue(slots.add(l.b() + ":" + l.slotB()), where);
					assertTrue(l.slotA() < DungeonLayout.SLOTS && l.slotB() < DungeonLayout.SLOTS);
				}
				assertEquals(1, degree[guardian.index()], "le gardien a plus d'un cercle, " + where);
				assertTrue(layout.traps().size() <= rank.traps(), where);
				for (DungeonLayout.Trap trap : layout.traps()) {
					assertTrue(slots.add(trap.room() + ":" + trap.slot()), "piège sur un passage, " + where);
					assertTrue(trap.slot() < DungeonLayout.SLOTS, where);
					assertEquals(Kind.COMBAT, layout.rooms().get(trap.room()).kind(), where);
				}
			}
		}
	}

	@Test
	void rankMakesItHarder() {
		assertEquals(0, DungeonLayout.generate(1, DungeonRank.BEGINNER).traps().size());
		long withTraps = 0;
		for (long seed = 0; seed < 100; seed++) {
			withTraps += DungeonLayout.generate(seed, DungeonRank.SAINT).traps().isEmpty() ? 0 : 1;
		}
		assertTrue(withTraps > 90, "trop peu de pièges au rang Saint : " + withTraps);
		float previous = 0;
		for (DungeonRank rank : DungeonRank.values()) {
			assertTrue(rank.strength() >= previous);
			previous = rank.strength();
		}
		assertEquals(DungeonRank.BEGINNER, DungeonRank.byDistance(100));
		assertEquals(DungeonRank.SAINT, DungeonRank.byDistance(10_000));
	}

	@Test
	void seedDecides() {
		assertEquals(DungeonLayout.generate(42, DungeonRank.ADVANCED), DungeonLayout.generate(42, DungeonRank.ADVANCED));
		Set<DungeonLayout> distinct = new HashSet<>();
		for (long seed = 0; seed < 50; seed++) {
			distinct.add(DungeonLayout.generate(seed, DungeonRank.INTERMEDIATE));
		}
		assertTrue(distinct.size() > 40, "trop peu de plans différents : " + distinct.size());
	}
}
