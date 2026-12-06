package com.ajustor.mushoku.client;

import com.ajustor.mushoku.client.wheel.Wheel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WheelTest {
	@Test
	void slotsGoClockwiseFromTop() {
		assertEquals(0, Wheel.slotAt(0, -50, 8, 10));
		assertEquals(2, Wheel.slotAt(50, 0, 8, 10));
		assertEquals(4, Wheel.slotAt(0, 50, 8, 10));
		assertEquals(6, Wheel.slotAt(-50, 0, 8, 10));
		assertEquals(1, Wheel.slotAt(40, -40, 8, 10));
		assertEquals(7, Wheel.slotAt(-40, -40, 8, 10));
	}

	@Test
	void centerIsDeadZone() {
		assertEquals(-1, Wheel.slotAt(3, 4, 8, 10));
	}

	@Test
	void slotCenterMatchesSlotAt() {
		for (int i = 0; i < 8; i++) {
			double[] c = Wheel.slotCenter(i, 8, 70);
			assertEquals(i, Wheel.slotAt(c[0], c[1], 8, 10));
		}
	}
}
