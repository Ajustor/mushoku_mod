package com.ajustor.mushoku.magic;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La lecture détaillée de l'écran de création, et la fiche du sort. */
class SpellReadingTest {
	/** L'ancienne découpe en mots, d'avant les positions : la nouvelle doit donner exactement les mêmes. */
	private static List<String> oldWords(String text) {
		String plain = Pattern.compile("\\p{M}+").matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
		plain = Pattern.compile("[^\\p{L}\\p{N}' -]").matcher(plain.toLowerCase(Locale.ROOT)).replaceAll(" ");
		List<String> words = new ArrayList<>();
		for (String word : Pattern.compile("[\\s'\\-]+").split(plain.trim())) {
			if (!word.isEmpty()) {
				words.add(word);
			}
		}
		return words;
	}

	@Test
	void tokensMatchOldWordsOnEveryText() throws Exception {
		var gson = new com.google.gson.Gson();
		int checked = 0;
		for (String lang : List.of("en_us", "fr_fr")) {
			var file = java.nio.file.Path.of(System.getProperty("mushoku.resources"), "assets", "mushoku", "lang", lang + ".json");
			var json = gson.fromJson(java.nio.file.Files.readString(file), com.google.gson.JsonObject.class);
			for (var entry : json.entrySet()) {
				String text = entry.getValue().getAsString();
				assertEquals(oldWords(text), IncantationParser.words(text), lang + " " + entry.getKey());
				checked++;
			}
		}
		assertTrue(checked > 500);
		for (String text : List.of("Ô esprit de l'eau, Déluge !", "rassemble-toi", "  ", "œuvre ÉLAN naïve", "a--b''c 12 x²")) {
			assertEquals(oldWords(text), IncantationParser.words(text), text);
		}
	}

	@Test
	void tokensKeepTheirPlace() {
		String text = "Ô esprit de l'eau";
		var tokens = IncantationParser.tokens(text);
		assertEquals("eau", tokens.get(4).word());
		assertEquals("eau", text.substring(tokens.get(4).start(), tokens.get(4).end()));
		assertEquals("Ô", text.substring(tokens.get(0).start(), tokens.get(0).end()));
	}

	@Test
	void venomLosesToFireAndIsExplained() {
		String text = "Ô esprit du feu, que ta flamme et ton venin se rassemblent en une grande boule, Boule ardente !";
		var reading = IncantationParser.read(text);
		assertEquals(Element.FIRE, reading.element());
		assertEquals(SpellForm.BALL, reading.form());
		assertEquals(2, reading.power());
		var venin = reading.words().stream().filter(w -> w.token().word().equals("venin")).findFirst().orElseThrow();
		assertFalse(venin.kept());
		assertEquals(Element.DETOX, venin.element());
		var note = reading.notes().getFirst();
		assertEquals(IncantationParser.NoteKind.LOSING_SCHOOL, note.kind());
		assertEquals(List.of("venin"), note.words());
		assertEquals(1, note.count());
		// Le verdict ne change pas.
		var success = assertInstanceOf(IncantationParser.Success.class, IncantationParser.parse(text, ""));
		assertEquals(Element.FIRE, success.element());
	}

	@Test
	void notesForFormsAndPower() {
		var later = IncantationParser.read("O spirit of fire, a ball that turns into a blast, Boom");
		assertEquals(SpellForm.BALL, later.form());
		assertTrue(later.notes().stream().anyMatch(n -> n.kind() == IncantationParser.NoteKind.LATER_FORM
				&& n.words().equals(List.of("blast"))));

		var support = IncantationParser.read("O spirit of healing, a ball of life for my friend, Mend");
		assertEquals(SpellForm.HEAL, support.form());
		assertTrue(support.notes().stream().anyMatch(n -> n.kind() == IncantationParser.NoteKind.SUPPORT_FORM));

		var shield = IncantationParser.read("O spirit of fire, become a shield around me now, Ember");
		assertEquals(SpellForm.WALL, shield.form());
		assertTrue(shield.notes().stream().anyMatch(n -> n.kind() == IncantationParser.NoteKind.SHIELD_TO_WALL));

		var clamped = IncantationParser.read("O spirit of fire, great mighty huge vast ball, Sun");
		assertEquals(3, clamped.power());
		assertTrue(clamped.notes().stream().anyMatch(n -> n.kind() == IncantationParser.NoteKind.POWER_CLAMPED));
	}

	@Test
	void partialReadingShowsEverythingMissingAtOnce() {
		var reading = IncantationParser.read("a ball");
		assertFalse(reading.invoked());
		assertEquals(null, reading.element());
		assertEquals(SpellForm.BALL, reading.form());
	}

	/** Le badge de la fiche, pour chaque école et chaque forme qu'on peut créer. */
	@Test
	void sheetEffectForEveryCraftableSpell() {
		for (Element element : Element.values()) {
			for (SpellForm named : List.of(SpellForm.BALL, SpellForm.LANCE, SpellForm.WALL, SpellForm.RAIN, SpellForm.BURST)) {
				SpellForm form = switch (element) {
					case HEALING -> SpellForm.HEAL;
					case BARRIER -> SpellForm.SHIELD;
					case DETOX -> SpellForm.CLEANSE;
					default -> named;
				};
				for (int power = 1; power <= 3; power++) {
					var sheet = SpellStats.sheet(element, form, power);
					SpellStats.Effect expected = switch (form) {
						case HEAL -> SpellStats.Effect.HEAL;
						case SHIELD -> SpellStats.Effect.PROTECTION;
						case CLEANSE -> SpellStats.Effect.PURIFICATION;
						case WALL -> element == Element.FIRE ? SpellStats.Effect.DAMAGE
								: element == Element.WIND ? SpellStats.Effect.CONTROL : SpellStats.Effect.PROTECTION;
						default -> SpellStats.Effect.DAMAGE;
					};
					assertEquals(expected, sheet.effect(), element + " " + form + " " + power);
					assertEquals(expected == SpellStats.Effect.DAMAGE || expected == SpellStats.Effect.HEAL
							|| form == SpellForm.SHIELD, !Float.isNaN(sheet.value()), element + " " + form);
				}
			}
		}
	}

	@Test
	void sheetNumbers() {
		assertEquals(9f, SpellStats.sheet(Element.FIRE, SpellForm.BALL, 2).value());
		assertEquals(9f * 1.6f, SpellStats.sheet(Element.WATER, SpellForm.LANCE, 2).value(), 1e-4);
		assertEquals(9f * 1.8f, SpellStats.sheet(Element.EARTH, SpellForm.LANCE, 2).value(), 1e-4);
		assertEquals(8f, SpellStats.sheet(Element.HEALING, SpellForm.HEAL, 2).value());
		assertEquals(16f, SpellStats.sheet(Element.BARRIER, SpellForm.SHIELD, 2).value());
		assertEquals("4.5", SpellStats.format(4.5f));
		assertEquals("9", SpellStats.format(9f));
	}
}
