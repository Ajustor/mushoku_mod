package com.ajustor.mushoku.magic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncantationParserTest {
	@Test
	void frenchFireLance() {
		var result = IncantationParser.parse("Ô esprit du feu, rassemble-toi en une grande lance et transperce mon ennemi, Lance de braise !", "");
		var success = assertInstanceOf(IncantationParser.Success.class, result);
		assertEquals(Element.FIRE, success.element());
		assertEquals(SpellForm.LANCE, success.form());
		assertEquals(2, success.power());
		assertEquals("Lance de braise", success.name());
	}

	@Test
	void englishWaterBall() {
		var result = IncantationParser.parse("O spirit of water, gather into a small ball and strike, Splash", "");
		var success = assertInstanceOf(IncantationParser.Success.class, result);
		assertEquals(Element.WATER, success.element());
		assertEquals(SpellForm.BALL, success.form());
		assertEquals(1, success.power());
		assertEquals("Splash", success.name());
	}

	@Test
	void requestedNameWins() {
		var result = IncantationParser.parse("Spirit of the earth, raise a mighty wall before me now", "Rempart");
		var success = assertInstanceOf(IncantationParser.Success.class, result);
		assertEquals(SpellForm.WALL, success.form());
		assertEquals("Rempart", success.name());
	}

	@Test
	void healingNeedsNoForm() {
		var result = IncantationParser.parse("Ô déesse de la vie, rends la santé à ce corps blessé, Souffle de vie", "");
		var success = assertInstanceOf(IncantationParser.Success.class, result);
		assertEquals(Element.HEALING, success.element());
		assertEquals(SpellForm.HEAL, success.form());
	}

	@Test
	void missingPieces() {
		assertFailure("create.mushoku.error.too_short", IncantationParser.parse("Fire ball", ""));
		assertFailure("create.mushoku.error.no_invocation",
				IncantationParser.parse("I want a big ball of fire right now please", ""));
		assertFailure("create.mushoku.error.no_element",
				IncantationParser.parse("O spirit, become a ball and strike my enemy, Thing", ""));
		assertFailure("create.mushoku.error.no_form",
				IncantationParser.parse("O spirit of fire, burn my enemy to the ground, Burn", ""));
	}

	@Test
	void longerIsCheaper() {
		assertTrue(IncantationParser.cost(SpellForm.BALL, 1, 30) < IncantationParser.cost(SpellForm.BALL, 1, 6));
		assertTrue(IncantationParser.cost(SpellForm.BALL, 3, 10) > IncantationParser.cost(SpellForm.BALL, 1, 10));
	}

	@Test
	void wordsAreNormalized() {
		assertEquals(List.of("o", "esprit", "de", "l", "eau", "deluge"), IncantationParser.words("Ô esprit de l'eau, Déluge !"));
	}

	/** Les incantations des sorts du roman, dans les deux langues, se lisent toutes comme des sorts. */
	@Test
	void builtinIncantationsParse() throws Exception {
		var gson = new com.google.gson.Gson();
		for (String lang : List.of("en_us", "fr_fr")) {
			var file = java.nio.file.Path.of(System.getProperty("mushoku.resources"), "assets", "mushoku", "lang", lang + ".json");
			var json = gson.fromJson(java.nio.file.Files.readString(file), com.google.gson.JsonObject.class);
			for (Spell spell : Spells.all()) {
				assertTrue(json.has(spell.translationKey()), lang + " " + spell.translationKey());
				String incantation = json.get(spell.incantationKey()).getAsString();
				var words = IncantationParser.words(incantation);
				assertTrue(words.stream().anyMatch(IncantationParser.INVOCATIONS::contains)
						|| words.contains("puissance") || words.contains("power") || words.contains("king") || words.contains("roi"),
						lang + " " + spell.id() + " invokes nothing");
			}
		}
	}

	private static void assertFailure(String key, IncantationParser.Result result) {
		assertEquals(key, assertInstanceOf(IncantationParser.Failure.class, result).key());
	}
}
