package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.dungeon.DungeonLayout;
import com.ajustor.mushoku.dungeon.DungeonLayout.Kind;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le plan d'un donjon : tout se rejoint, le gardien est au fond derrière un seul cercle, la graine décide de tout. */
class DungeonLayoutTest {
	@Test
	void everyLayoutIsSound() {
		for (long seed = 0; seed < 2000; seed++) {
			DungeonLayout layout = DungeonLayout.generate(seed);
			assertEquals(DungeonLayout.ROOMS, layout.rooms().size());
			assertEquals(DungeonLayout.ROOMS, layout.reachable().size(), "salle isolée, graine " + seed);
			assertEquals(Kind.ENTRANCE, layout.rooms().getFirst().kind());
			assertEquals(1, layout.rooms().stream().filter(r -> r.kind() == Kind.GUARDIAN).count(), "graine " + seed);
			DungeonLayout.Room guardian = layout.guardian();
			int deepest = layout.rooms().stream().mapToInt(DungeonLayout.Room::depth).max().orElseThrow();
			assertTrue(guardian.depth() >= Math.max(1, deepest - 1), "gardien trop près, graine " + seed);
			int[] degree = new int[DungeonLayout.ROOMS];
			Set<String> slots = new HashSet<>();
			for (DungeonLayout.Link l : layout.links()) {
				assertNotEquals(l.a(), l.b());
				degree[l.a()]++;
				degree[l.b()]++;
				// Une place de cercle ne sert qu'une fois.
				assertTrue(slots.add(l.a() + ":" + l.slotA()), "graine " + seed);
				assertTrue(slots.add(l.b() + ":" + l.slotB()), "graine " + seed);
				assertTrue(l.slotA() < DungeonLayout.SLOTS && l.slotB() < DungeonLayout.SLOTS);
			}
			assertEquals(1, degree[guardian.index()], "le gardien a plus d'un cercle, graine " + seed);
		}
	}

	@Test
	void seedDecides() {
		assertEquals(DungeonLayout.generate(42), DungeonLayout.generate(42));
		Set<DungeonLayout> distinct = new HashSet<>();
		for (long seed = 0; seed < 50; seed++) {
			distinct.add(DungeonLayout.generate(seed));
		}
		assertTrue(distinct.size() > 40, "trop peu de plans différents : " + distinct.size());
	}
}
