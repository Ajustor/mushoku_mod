package com.ajustor.mushoku.magic;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chaque exemple d'incantation des traités (tools/theory_books.py) doit composer le sort qu'il enseigne. */
class TheoryBooksTest {
	@Test
	void examplesParseToTheirSchool() throws Exception {
		JsonObject all;
		try (var in = TheoryBooksTest.class.getResourceAsStream("/theory_examples.json")) {
			all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		for (String lang : all.keySet()) {
			for (Map.Entry<String, com.google.gson.JsonElement> e : all.getAsJsonObject(lang).entrySet()) {
				String text = e.getValue().getAsString().replaceAll("^[«\"]\\s*|\\s*[»\"]$", "");
				var result = IncantationParser.parse(text, "");
				var ok = assertInstanceOf(IncantationParser.Success.class, result, lang + "/" + e.getKey() + " : " + result);
				Theory theory = Theory.valueOf(e.getKey().toUpperCase());
				switch (theory) {
					case INTRODUCTION, FORMS -> {
					}
					case AMPLIFICATION -> assertTrue(ok.power() > 1, lang + " : pas amplifié");
					default -> assertEquals(theory, Theory.of(ok.element()), lang + "/" + e.getKey());
				}
			}
		}
	}
}
