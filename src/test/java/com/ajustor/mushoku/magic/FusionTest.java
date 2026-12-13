package com.ajustor.mushoku.magic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les combinaisons de deux écoles : la lecture, le verdict, la fiche, et la sauvegarde. */
class FusionTest {
	private static boolean has(IncantationParser.Reading reading, IncantationParser.NoteKind kind) {
		return reading.notes().stream().anyMatch(n -> n.kind() == kind);
	}

	@Test
	void sixPairsInEitherOrder() {
		Set<Fusion> seen = EnumSet.noneOf(Fusion.class);
		List<Element> attack = List.of(Element.FIRE, Element.WATER, Element.WIND, Element.EARTH);
		for (Element a : attack) {
			for (Element b : attack) {
				if (a == b) {
					assertNull(Fusion.of(a, b));
					continue;
				}
				assertEquals(Fusion.of(a, b), Fusion.of(b, a));
				seen.add(Fusion.of(a, b));
			}
		}
		assertEquals(EnumSet.allOf(Fusion.class), seen);
		assertEquals(Fusion.MUD, Fusion.of(Element.EARTH, Element.WATER));
		assertEquals(Fusion.STEAM, Fusion.of(Element.FIRE, Element.WATER));
		assertNull(Fusion.of(Element.FIRE, Element.HEALING));
		assertNull(Fusion.of(Element.FIRE, null));
	}

	@Test
	void aFusionWordCombinesTheTwoSchools() {
		String text = "Ô esprit de l'eau, onde profonde, mêle-toi à la terre et deviens une boule qui englue, Boule de vase !";
		var reading = IncantationParser.read(text);
		assertEquals(Element.WATER, reading.element());
		assertEquals(Element.EARTH, reading.secondary());
		assertEquals(Fusion.MUD, reading.fusion());
		assertEquals(List.of("mele"), reading.fusionWords());
		assertEquals(List.of("terre"), reading.secondaryWords());
		assertTrue(reading.words().stream().filter(w -> w.role() == IncantationParser.Role.ELEMENT).allMatch(IncantationParser.Word::kept));
		assertTrue(reading.notes().isEmpty(), reading.notes().toString());

		var success = assertInstanceOf(IncantationParser.Success.class, IncantationParser.parse(text, ""));
		assertEquals(Element.EARTH, success.secondary());
		float alone = IncantationParser.cost(SpellForm.BALL, 1, success.words());
		assertEquals(Math.round(alone * IncantationParser.FUSION_COST), success.manaCost());
	}

	@Test
	void englishFusionAndTheMostNamedSecondSchool() {
		var reading = IncantationParser.read("O spirit of fire, flame and blaze, fuse with the wind and the stone, a great burst, Firestorm");
		assertEquals(Element.FIRE, reading.element());
		assertEquals(Element.WIND, reading.secondary());
		// La troisième école reste écartée.
		assertTrue(reading.notes().stream().anyMatch(n -> n.kind() == IncantationParser.NoteKind.LOSING_SCHOOL
				&& n.element() == Element.EARTH));
	}

	@Test
	void withoutAFusionWordTheSecondSchoolIsDroppedWithAHint() {
		String text = "Ô esprit du feu, rassemble-toi en une boule et frappe le sol, Braise !";
		var reading = IncantationParser.read(text);
		assertEquals(Element.FIRE, reading.element());
		assertNull(reading.secondary());
		assertTrue(has(reading, IncantationParser.NoteKind.FUSION_HINT));
		var success = assertInstanceOf(IncantationParser.Success.class, IncantationParser.parse(reading, text, ""));
		assertNull(success.secondary());
	}

	@Test
	void wallsAndLoneSchoolsDoNotCombine() {
		var wall = IncantationParser.read("Ô esprit du feu, unis-toi au vent en un mur brûlant, Rempart !");
		assertEquals(SpellForm.WALL, wall.form());
		assertNull(wall.secondary());
		assertTrue(has(wall, IncantationParser.NoteKind.FUSION_FORM));

		var alone = IncantationParser.read("Ô esprit du feu, mêle tes flammes en une boule, Braise !");
		assertNull(alone.secondary());
		assertTrue(has(alone, IncantationParser.NoteKind.FUSION_ALONE));

		var support = IncantationParser.read("Ô esprit de guérison, mêle la vie au feu, Soin !");
		assertEquals(Element.HEALING, support.element());
		assertNull(support.secondary());
		assertTrue(has(support, IncantationParser.NoteKind.FUSION_ALONE));
	}

	/** Les incantations du roman ne nomment aucun mot de fusion : elles restent d'une seule école. */
	@Test
	void novelIncantationsAreUnchanged() throws Exception {
		int checked = 0;
		for (String lang : List.of("en_us", "fr_fr")) {
			Path file = Path.of(System.getProperty("mushoku.resources"), "assets", "mushoku", "lang", lang + ".json");
			JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			for (var entry : json.entrySet()) {
				if (entry.getKey().endsWith(".incantation")) {
					var reading = IncantationParser.read(entry.getValue().getAsString());
					assertNull(reading.secondary(), entry.getKey());
					assertTrue(reading.fusionWords().isEmpty(), entry.getKey());
					checked++;
				}
			}
		}
		assertTrue(checked > 50);
	}

	@Test
	void sheetShowsTheFusion() {
		var plain = SpellStats.sheet(Element.WATER, SpellForm.BALL, 2);
		var thunder = SpellStats.sheet(Element.WATER, SpellForm.BALL, 2, Element.WIND);
		assertEquals(plain.value() * 1.5f, thunder.value(), 0.001f);
		assertEquals(plain.details().size() + 1, thunder.details().size());
		var mud = SpellStats.sheet(Element.WATER, SpellForm.RAIN, 2, Element.EARTH);
		assertEquals(SpellStats.sheet(Element.WATER, SpellForm.RAIN, 2).value(), mud.value(), 0.001f);
		// Un mur ne se combine pas.
		assertEquals(SpellStats.sheet(Element.FIRE, SpellForm.WALL, 2).details().size(),
				SpellStats.sheet(Element.FIRE, SpellForm.WALL, 2, Element.WIND).details().size());
	}

	@Test
	void savedSpellsKeepTheirSecondSchool() {
		var old = JsonParser.parseString("""
				{"id":"custom_0","name":"Braise","incantation":"Ô flamme, Braise !","element":"fire","form":"ball",
				 "power":1,"mana_cost":12.0,"words":6}""");
		CustomSpell decoded = CustomSpell.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(Optional.empty(), decoded.secondary());
		assertNull(decoded.toSpell().fusion());

		CustomSpell fused = new CustomSpell("custom_1", "Boue", "…", Element.WATER, SpellForm.BALL, 1, 18, 12,
				Optional.of(Element.EARTH));
		var json = CustomSpell.CODEC.encodeStart(JsonOps.INSTANCE, fused).getOrThrow();
		assertEquals(fused, CustomSpell.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(Fusion.MUD, fused.toSpell().fusion());
	}
}
