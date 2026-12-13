package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.machine.ManaMotorRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le moteur de mana : plus vite, plus cher ; de loin, double ; chaque école sa force et son appétit. */
class ManaMotorRulesTest {
	@Test
	void fasterCostsMore() {
		for (Element school : ManaMotorRules.SCHOOLS) {
			float previous = 0;
			for (int speed = 16; speed <= ManaMotorRules.MAX_SPEED; speed *= 2) {
				float cost = ManaMotorRules.manaPerSecond(school, speed, false);
				assertTrue(cost > previous, school + " " + speed);
				previous = cost;
			}
			// Le sens de rotation ne change rien.
			assertEquals(ManaMotorRules.manaPerSecond(school, 64, false), ManaMotorRules.manaPerSecond(school, -64, false));
			assertEquals(0, ManaMotorRules.manaPerSecond(school, 0, false));
		}
	}

	@Test
	void farCostsDouble() {
		assertEquals(2 * ManaMotorRules.manaPerSecond(Element.FIRE, 128, false), ManaMotorRules.manaPerSecond(Element.FIRE, 128, true));
	}

	@Test
	void schoolsTradeStrengthForMana() {
		// Du vent à la terre : de plus en plus fort, de plus en plus cher.
		float capacity = 0, cost = 0;
		for (Element school : ManaMotorRules.SCHOOLS) {
			assertTrue(ManaMotorRules.capacityPerRpm(school) > capacity, school.toString());
			assertTrue(ManaMotorRules.costFactor(school) > cost, school.toString());
			capacity = ManaMotorRules.capacityPerRpm(school);
			cost = ManaMotorRules.costFactor(school);
		}
		assertEquals(0, ManaMotorRules.manaPerSecond(Element.HEALING, 64, false));
		assertEquals(0, ManaMotorRules.capacityPerRpm(null));
		// À 32 tr/min, le feu coûte un mana par seconde.
		assertEquals(1f, ManaMotorRules.manaPerSecond(Element.FIRE, 32, false), 1e-6);
	}
}
