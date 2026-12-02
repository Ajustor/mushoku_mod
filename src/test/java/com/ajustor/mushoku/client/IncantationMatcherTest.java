package com.ajustor.mushoku.client;

import com.ajustor.mushoku.client.chant.IncantationMatcher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncantationMatcherTest {
	private static final String FIREBALL = "Ô esprit du feu, braise de mon cœur, rassemble-toi en une sphère ardente et vole droit, Boule de feu !";

	@Test
	void followsWordByWord() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		m.update("o esprit du feu");
		assertEquals(4, m.next());
		assertFalse(m.complete());
	}

	@Test
	void toleratesRecognitionErrors() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		// « braise » mal entendu, « cœur » sans ligature, « ardente » manqué.
		m.update("o esprit du feu braises de mon coeur rassemble toi en une sphere et vole droit boule de feu");
		assertTrue(m.complete());
	}

	@Test
	void theSpellNameMustBeSaid() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		m.update("o esprit du feu braise de mon coeur rassemble toi en une sphere ardente et vole droit");
		assertFalse(m.complete());
	}

	@Test
	void anUnknownLastWordPassesOnceSilent() {
		// « cumulonimbus » manque au petit modèle français : il ne peut jamais l'entendre.
		IncantationMatcher m = new IncantationMatcher("Ô eau, monte au ciel et gronde, que la tempête s'éveille, Cumulonimbus !");
		m.update("o eau monte au ciel et gronde que la tempete s'eveille");
		assertFalse(m.complete(false));
		assertTrue(m.complete(true));
	}

	@Test
	void silenceDoesNotSkipMoreThanTheTail() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		m.update("o esprit du feu braise de mon coeur rassemble toi en une sphere ardente et vole droit");
		assertFalse(m.complete(true));
	}

	@Test
	void justTheNameIsNotEnough() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		m.update("boule de feu");
		assertFalse(m.complete());
	}

	@Test
	void unrelatedSpeechDoesNotAdvance() {
		IncantationMatcher m = new IncantationMatcher(FIREBALL);
		m.update("bonjour tout le monde comment ça va");
		assertEquals(0, m.next());
	}
}
