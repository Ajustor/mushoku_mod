package com.ajustor.mushoku.magic;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lit l'incantation d'un sort créé de toutes pièces. Une incantation n'a pas de forme imposée, mais
 * elle doit contenir des mots-clés, en français ou en anglais :
 * <ul>
 * <li>un appel à une puissance (esprit, dieu, mana… / spirit, god…), sans quoi rien ne répond ;</li>
 * <li>une école : le feu, l'eau, le vent, la terre, la guérison, la barrière ou la purification ;</li>
 * <li>une forme (boule, lance, mur, pluie, explosion, bouclier…), sauf pour les écoles qui n'en ont
 * qu'une (la guérison soigne, la barrière protège, la purification purifie).</li>
 * </ul>
 * Des mots de grandeur (grand, puissant, immense… / great, mighty…) augmentent la puissance, et le coût.
 * Une incantation longue coûte moins de mana qu'une courte : on y met plus de soin.
 * <p>
 * Le serveur relit chaque incantation : le client ne fait que montrer le résultat à l'avance.
 */
public final class IncantationParser {
	public static final int MIN_WORDS = 6;
	public static final int MAX_WORDS = 60;
	public static final int MAX_NAME_LENGTH = 32;
	public static final int MAX_POWER = 3;

	private static final Pattern MARKS = Pattern.compile("\\p{M}+");

	public static final Set<String> INVOCATIONS = Set.of(
			"esprit", "esprits", "dieu", "dieux", "deesse", "divin", "divine", "mana", "source", "seigneur", "ancien",
			"spirit", "spirits", "god", "gods", "goddess", "divinity", "lord", "flow", "essence", "ancient");

	public static final Map<Element, Set<String>> ELEMENTS = elements();
	public static final Map<SpellForm, Set<String>> FORMS = forms();

	public static final Set<String> AMPLIFIERS = Set.of("grand", "grande", "grands", "grandes", "puissant", "puissante",
			"immense", "colossal", "colossale", "terrible", "furieux", "furieuse", "supreme",
			"great", "greater", "mighty", "vast", "huge", "furious");
	/**
	 * Les mots qui lient deux écoles d'attaque en un seul sort, comme le fait Rudeus (l'eau et la terre
	 * deviennent boue). Sans l'un d'eux, la seconde école est écartée, comme avant.
	 */
	public static final Set<String> FUSIONS = Set.of("mele", "meles", "melee", "melees", "meler", "melange",
			"melanger", "unis", "unir", "unie", "unies", "union", "fusion", "fusionne", "fusionner", "combine",
			"combiner", "entrelace", "mix", "mixed", "mingle", "fuse", "fused", "merge", "merged", "blend", "blended",
			"unite", "united", "combined");
	/** Les formes qui portent une combinaison : celles qui frappent. Murs et boucliers n'en ont pas. */
	public static final Set<SpellForm> FUSION_FORMS = Set.of(SpellForm.BALL, SpellForm.LANCE, SpellForm.RAIN, SpellForm.BURST);
	/** Une combinaison coûte plus de mana : deux écoles tenues à la fois. */
	public static final float FUSION_COST = 1.5f;
	public static final Set<String> DIMINISHERS = Set.of("petit", "petite", "faible", "doux", "douce",
			"small", "little", "gentle", "weak");

	private IncantationParser() {
	}

	private static Map<Element, Set<String>> elements() {
		Map<Element, Set<String>> map = new EnumMap<>(Element.class);
		map.put(Element.FIRE, Set.of("feu", "feux", "flamme", "flammes", "brasier", "braise", "braises", "incendie",
				"fire", "flame", "flames", "blaze", "ember", "embers", "inferno"));
		map.put(Element.WATER, Set.of("eau", "eaux", "glace", "givre", "onde", "ondes", "vague", "vagues", "ocean", "mer",
				"water", "waters", "ice", "frost", "wave", "waves", "sea", "tide"));
		map.put(Element.WIND, Set.of("vent", "vents", "air", "bourrasque", "rafale", "tempete", "zephyr", "ciel",
				"wind", "winds", "breath", "gust", "gale", "tempest", "sky"));
		map.put(Element.EARTH, Set.of("terre", "pierre", "pierres", "roche", "roches", "rocher", "sol", "boue", "montagne",
				"earth", "stone", "stones", "rock", "rocks", "ground", "mud", "mountain"));
		map.put(Element.HEALING, Set.of("soin", "soins", "guerison", "guerir", "vie", "sante", "benediction",
				"heal", "healing", "life", "health", "blessing", "mend"));
		map.put(Element.BARRIER, Set.of("barriere", "protection", "proteger", "rempart", "egide", "forteresse",
				"barrier", "protect", "ward", "aegis", "fortress"));
		map.put(Element.DETOX, Set.of("purification", "purifier", "pur", "pure", "poison", "venin", "antidote",
				"purify", "purity", "cleanse", "venom"));
		return map;
	}

	private static Map<SpellForm, Set<String>> forms() {
		// Dans l'ordre où l'on cherche : le premier mot de forme rencontré l'emporte.
		Map<SpellForm, Set<String>> map = new LinkedHashMap<>();
		map.put(SpellForm.BALL, Set.of("boule", "balle", "sphere", "orbe", "projectile", "ball", "orb", "bullet"));
		map.put(SpellForm.LANCE, Set.of("lance", "lances", "javelot", "fleche", "fleches", "pique", "dard", "canon",
				"spear", "javelin", "arrow", "arrows", "spike", "cannon"));
		map.put(SpellForm.WALL, Set.of("mur", "muraille", "paroi", "wall", "walls", "rampart"));
		map.put(SpellForm.RAIN, Set.of("pluie", "averse", "deluge", "cascade", "tourbillon", "rain", "shower",
				"downpour", "waterfall", "whirlwind", "torrent"));
		map.put(SpellForm.BURST, Set.of("explosion", "eclat", "eclatement", "nova", "deflagration",
				"burst", "blast", "explode"));
		map.put(SpellForm.SHIELD, Set.of("bouclier", "voile", "armure", "shield", "veil", "armor", "armour"));
		return map;
	}

	/** Un mot du texte : sa place dans ce que le joueur a écrit, et sa forme réduite (sans accents ni majuscules). */
	public record Token(int start, int end, String word) {
	}

	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}\\p{M}]+");

	/** Les mots du texte, avec leur place : c'est ce qui permet de les colorer là où le joueur les a écrits. */
	public static List<Token> tokens(String text) {
		List<Token> tokens = new ArrayList<>();
		java.util.regex.Matcher m = WORD.matcher(text);
		while (m.find()) {
			String plain = MARKS.matcher(Normalizer.normalize(m.group(), Normalizer.Form.NFD)).replaceAll("")
					.toLowerCase(Locale.ROOT);
			if (!plain.isEmpty()) {
				tokens.add(new Token(m.start(), m.end(), plain));
			}
		}
		return tokens;
	}

	/** Ce que le joueur a écrit, réduit à des mots sans accents ni majuscules. */
	public static List<String> words(String text) {
		return tokens(text).stream().map(Token::word).toList();
	}

	// ---- Lecture détaillée --------------------------------------------------------------------

	/** Ce qu'un mot est pour les esprits. */
	public enum Role {
		NONE, INVOCATION, ELEMENT, FORM, AMPLIFIER, DIMINISHER, FUSION
	}

	/**
	 * Un mot lu : son rôle, l'école ou la forme qu'il nomme, et s'il compte ({@code kept}) ou s'il est
	 * écarté (une école qui perd, une forme nommée après une autre…).
	 */
	public record Word(Token token, Role role, Element element, SpellForm form, boolean kept) {
	}

	/** Pourquoi un mot est écarté, ou la forme changée. */
	public enum NoteKind {
		/** L'école d'un mot a perdu : {@code element} est celle qui perd, {@code count} ses mots. */
		LOSING_SCHOOL,
		/** Une forme nommée après la première. */
		LATER_FORM,
		/** Une forme nommée pour une école qui n'en a qu'une. */
		SUPPORT_FORM,
		/** Un bouclier demandé à une école d'attaque : le sort devient un mur. */
		SHIELD_TO_WALL,
		/** Trop de mots de grandeur (ou de petitesse) : la puissance est bornée. */
		POWER_CLAMPED,
		/** Deux écoles d'attaque sans mot de fusion : {@code element} est écartée, mais aurait pu se combiner. */
		FUSION_HINT,
		/** Un mot de fusion, mais rien à combiner : une seule école d'attaque, ou une école de soutien. */
		FUSION_ALONE,
		/** Un mot de fusion pour une forme qui ne combine pas ({@code form}) : {@code element} est écartée. */
		FUSION_FORM
	}

	public record Note(NoteKind kind, List<String> words, Element element, SpellForm form, int count) {
	}

	/**
	 * Tout ce que les esprits entendent dans une incantation, même incomplète : chaque mot et son rôle,
	 * l'école retenue et ses voix, la forme, la puissance, et les mots écartés avec leur raison.
	 * {@link #parse} s'en sert, et l'écran de création le montre tel quel.
	 */
	/** @param secondary l'école combinée à {@code element} par un mot de fusion, ou {@code null} */
	public record Reading(List<Word> words, boolean invoked, Element element, Map<Element, Integer> votes, SpellForm form,
			int power, int rawPower, List<Note> notes, Element secondary) {
		public Fusion fusion() {
			return Fusion.of(element, secondary);
		}

		/** Les mots qui ont appelé l'école combinée. */
		public List<String> secondaryWords() {
			return words.stream().filter(w -> w.role() == Role.ELEMENT && w.kept() && w.element() == secondary && secondary != null)
					.map(w -> w.token().word()).toList();
		}

		public List<String> fusionWords() {
			return words.stream().filter(w -> w.role() == Role.FUSION).map(w -> w.token().word()).toList();
		}

		public int wordCount() {
			return words.size();
		}

		/** Les mots qui ont appelé l'école retenue. */
		public List<String> elementWords() {
			return words.stream().filter(w -> w.role() == Role.ELEMENT && w.kept()).map(w -> w.token().word()).toList();
		}

		public List<String> invocationWords() {
			return words.stream().filter(w -> w.role() == Role.INVOCATION).map(w -> w.token().word()).distinct().toList();
		}

		public java.util.Optional<String> formWord() {
			return words.stream().filter(w -> w.role() == Role.FORM && w.kept()).map(w -> w.token().word()).findFirst();
		}

		public List<String> powerWords() {
			return words.stream().filter(w -> w.role() == Role.AMPLIFIER || w.role() == Role.DIMINISHER)
					.map(w -> w.token().word()).toList();
		}
	}

	public static Reading read(String incantation) {
		List<Token> tokens = tokens(incantation);
		boolean invoked = false;
		Map<Element, Integer> votes = new EnumMap<>(Element.class);
		Element first = null;
		List<Element> order = new ArrayList<>();
		SpellForm named = null;
		int power = 1;
		boolean fused = false;
		for (Token token : tokens) {
			String word = token.word();
			invoked |= INVOCATIONS.contains(word);
			fused |= FUSIONS.contains(word);
			Element element = elementOf(word);
			if (element != null) {
				votes.merge(element, 1, Integer::sum);
				if (!order.contains(element)) {
					order.add(element);
				}
				if (first == null) {
					first = element;
				}
			}
			// La première forme nommée l'emporte : « une boule de feu qui explose » reste une boule.
			if (named == null) {
				named = formOf(word);
			}
			if (AMPLIFIERS.contains(word)) {
				power++;
			} else if (DIMINISHERS.contains(word)) {
				power--;
			}
		}
		// L'école la plus nommée ; à égalité, la première.
		Element chosen = first;
		if (first != null) {
			int best = votes.get(first);
			for (Map.Entry<Element, Integer> vote : votes.entrySet()) {
				if (vote.getValue() > best) {
					chosen = vote.getKey();
					best = vote.getValue();
				}
			}
		}
		SpellForm form = chosen == null ? named : formFor(chosen, named);
		boolean support = chosen != null && !chosen.attack();
		// La seconde école d'attaque la plus nommée (à égalité, la première) : combinée s'il y a un mot de
		// fusion et une forme qui frappe.
		Element runnerUp = null;
		for (Element element : order) {
			if (element != chosen && element.attack() && (runnerUp == null || votes.get(element) > votes.get(runnerUp))) {
				runnerUp = element;
			}
		}
		boolean canFuse = chosen != null && chosen.attack() && runnerUp != null;
		Element secondary = fused && canFuse && form != null && FUSION_FORMS.contains(form) ? runnerUp : null;

		List<Word> words = new ArrayList<>();
		Map<Element, List<String>> losers = new EnumMap<>(Element.class);
		List<String> laterForms = new ArrayList<>();
		List<String> supportForms = new ArrayList<>();
		boolean firstFormSeen = false;
		for (Token token : tokens) {
			String word = token.word();
			Element element = elementOf(word);
			SpellForm wordForm = formOf(word);
			if (INVOCATIONS.contains(word)) {
				words.add(new Word(token, Role.INVOCATION, null, null, true));
			} else if (FUSIONS.contains(word)) {
				words.add(new Word(token, Role.FUSION, null, null, secondary != null));
			} else if (element != null) {
				boolean kept = element == chosen || element == secondary;
				if (!kept) {
					losers.computeIfAbsent(element, e -> new ArrayList<>()).add(word);
				}
				words.add(new Word(token, Role.ELEMENT, element, null, kept));
			} else if (wordForm != null) {
				boolean isFirst = !firstFormSeen;
				firstFormSeen = true;
				// La même forme nommée deux fois (« une boule…, Boule ardente ! ») n'est pas écartée.
				boolean kept = !support && (isFirst || wordForm == named);
				if (support) {
					supportForms.add(word);
				} else if (!kept) {
					laterForms.add(word);
				}
				words.add(new Word(token, Role.FORM, null, wordForm, kept));
			} else if (AMPLIFIERS.contains(word)) {
				words.add(new Word(token, Role.AMPLIFIER, null, null, true));
			} else if (DIMINISHERS.contains(word)) {
				words.add(new Word(token, Role.DIMINISHER, null, null, true));
			} else {
				words.add(new Word(token, Role.NONE, null, null, false));
			}
		}
		List<Note> notes = new ArrayList<>();
		Element hinted = !fused && canFuse ? runnerUp : null;
		Element wrongForm = fused && canFuse && secondary == null ? runnerUp : null;
		losers.forEach((element, list) -> {
			if (element == hinted) {
				notes.add(new Note(NoteKind.FUSION_HINT, List.copyOf(list), element, null, list.size()));
			} else if (element == wrongForm) {
				notes.add(new Note(NoteKind.FUSION_FORM, List.copyOf(list), element, form, list.size()));
			} else {
				notes.add(new Note(NoteKind.LOSING_SCHOOL, List.copyOf(list), element, null, list.size()));
			}
		});
		if (fused && !canFuse) {
			notes.add(new Note(NoteKind.FUSION_ALONE, words.stream().filter(w -> w.role() == Role.FUSION)
					.map(w -> w.token().word()).toList(), chosen, null, 0));
		}
		if (!supportForms.isEmpty()) {
			notes.add(new Note(NoteKind.SUPPORT_FORM, List.copyOf(supportForms), chosen, form, 0));
		}
		if (!laterForms.isEmpty()) {
			notes.add(new Note(NoteKind.LATER_FORM, List.copyOf(laterForms), null, named, 0));
		}
		if (!support && named == SpellForm.SHIELD && form == SpellForm.WALL) {
			notes.add(new Note(NoteKind.SHIELD_TO_WALL, List.of(), chosen, form, 0));
		}
		int clamped = Math.clamp(power, 1, MAX_POWER);
		if (clamped != power) {
			notes.add(new Note(NoteKind.POWER_CLAMPED, List.of(), null, null, clamped));
		}
		return new Reading(List.copyOf(words), invoked, chosen, Map.copyOf(votes), form, clamped, power, List.copyOf(notes),
				secondary);
	}

	private static Element elementOf(String word) {
		for (Map.Entry<Element, Set<String>> entry : ELEMENTS.entrySet()) {
			if (entry.getValue().contains(word)) {
				return entry.getKey();
			}
		}
		return null;
	}

	private static SpellForm formOf(String word) {
		for (Map.Entry<SpellForm, Set<String>> entry : FORMS.entrySet()) {
			if (entry.getValue().contains(word)) {
				return entry.getKey();
			}
		}
		return null;
	}

	public static Result parse(String incantation, String requestedName) {
		return parse(read(incantation), incantation, requestedName);
	}

	/** Le verdict sur une lecture : le premier manque, ou le sort. */
	public static Result parse(Reading reading, String incantation, String requestedName) {
		int count = reading.wordCount();
		if (count < MIN_WORDS) {
			return new Failure("create.mushoku.error.too_short", MIN_WORDS);
		}
		if (count > MAX_WORDS) {
			return new Failure("create.mushoku.error.too_long", MAX_WORDS);
		}
		if (!reading.invoked()) {
			return new Failure("create.mushoku.error.no_invocation");
		}
		if (reading.element() == null) {
			return new Failure("create.mushoku.error.no_element");
		}
		if (reading.form() == null) {
			return new Failure("create.mushoku.error.no_form");
		}
		String name = name(requestedName, incantation);
		if (name.isEmpty()) {
			return new Failure("create.mushoku.error.no_name");
		}
		float cost = cost(reading.form(), reading.power(), count);
		if (reading.secondary() != null) {
			cost = Math.round(cost * FUSION_COST);
		}
		return new Success(reading.element(), reading.form(), reading.power(), count, name, cost, reading.secondary());
	}

	/** Les écoles de soutien n'ont qu'une forme ; les écoles d'attaque ne peuvent pas soigner. */
	private static SpellForm formFor(Element element, SpellForm named) {
		return switch (element) {
			case HEALING -> SpellForm.HEAL;
			case BARRIER -> SpellForm.SHIELD;
			case DETOX -> SpellForm.CLEANSE;
			default -> named == SpellForm.SHIELD ? SpellForm.WALL : named;
		};
	}

	/** Le coût en mana : la forme, la puissance, et une remise pour les incantations longues. */
	public static float cost(SpellForm form, int power, int words) {
		float powerFactor = switch (power) {
			case 1 -> 1f;
			case 2 -> 2.2f;
			default -> 4f;
		};
		float lengthFactor = Math.clamp(1.4f - words / 40f, 0.8f, 1.3f);
		return Math.round(10f * form.costFactor() * powerFactor * lengthFactor);
	}

	/**
	 * Le nom du sort : celui que le joueur a choisi, sinon les derniers mots de l'incantation (ce qu'on
	 * crie en lançant, après la dernière virgule : « …, Lance de Braise ! »).
	 */
	public static String name(String requested, String incantation) {
		String name = requested == null ? "" : requested.strip();
		if (name.isEmpty()) {
			String text = incantation.strip().replaceAll("[!.?…\\s]+$", "");
			int cut = Math.max(Math.max(text.lastIndexOf(','), text.lastIndexOf('!')),
					Math.max(text.lastIndexOf('.'), text.lastIndexOf(';')));
			name = text.substring(cut + 1).strip();
			if (name.split("\\s+").length > 4) {
				name = "";
			}
		}
		name = name.replaceAll("[\\p{Cntrl}§]", "");
		return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH).strip() : name;
	}

	public sealed interface Result permits Success, Failure {
	}

	/** @param secondary l'école combinée, ou {@code null} */
	public record Success(Element element, SpellForm form, int power, int words, String name, float manaCost,
			Element secondary) implements Result {
		public Success(Element element, SpellForm form, int power, int words, String name, float manaCost) {
			this(element, form, power, words, name, manaCost, null);
		}
	}

	public record Failure(String key, Object... args) implements Result {
	}
}
