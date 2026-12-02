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

	private static final Pattern NON_LETTERS = Pattern.compile("[^\\p{L}\\p{N}' -]");
	private static final Pattern MARKS = Pattern.compile("\\p{M}+");
	private static final Pattern SPLIT = Pattern.compile("[\\s'\\-]+");

	public static final Set<String> INVOCATIONS = Set.of(
			"esprit", "esprits", "dieu", "dieux", "deesse", "divin", "divine", "mana", "source", "seigneur", "ancien",
			"spirit", "spirits", "god", "gods", "goddess", "divinity", "lord", "flow", "essence", "ancient");

	public static final Map<Element, Set<String>> ELEMENTS = elements();
	public static final Map<SpellForm, Set<String>> FORMS = forms();

	public static final Set<String> AMPLIFIERS = Set.of("grand", "grande", "grands", "grandes", "puissant", "puissante",
			"immense", "colossal", "colossale", "terrible", "furieux", "furieuse", "supreme",
			"great", "greater", "mighty", "vast", "huge", "furious");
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

	/** Ce que le joueur a écrit, réduit à des mots sans accents ni majuscules. */
	public static List<String> words(String text) {
		String plain = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
		plain = NON_LETTERS.matcher(plain.toLowerCase(Locale.ROOT)).replaceAll(" ");
		List<String> words = new ArrayList<>();
		for (String word : SPLIT.split(plain.trim())) {
			if (!word.isEmpty()) {
				words.add(word);
			}
		}
		return words;
	}

	public static Result parse(String incantation, String requestedName) {
		List<String> words = words(incantation);
		if (words.size() < MIN_WORDS) {
			return new Failure("create.mushoku.error.too_short", MIN_WORDS);
		}
		if (words.size() > MAX_WORDS) {
			return new Failure("create.mushoku.error.too_long", MAX_WORDS);
		}
		boolean invoked = false;
		Map<Element, Integer> votes = new EnumMap<>(Element.class);
		Element first = null;
		SpellForm form = null;
		int power = 1;
		for (String word : words) {
			invoked |= INVOCATIONS.contains(word);
			for (Map.Entry<Element, Set<String>> entry : ELEMENTS.entrySet()) {
				if (entry.getValue().contains(word)) {
					votes.merge(entry.getKey(), 1, Integer::sum);
					if (first == null) {
						first = entry.getKey();
					}
				}
			}
			// La première forme nommée l'emporte : « une boule de feu qui explose » reste une boule.
			if (form == null) {
				for (Map.Entry<SpellForm, Set<String>> entry : FORMS.entrySet()) {
					if (entry.getValue().contains(word)) {
						form = entry.getKey();
						break;
					}
				}
			}
			if (AMPLIFIERS.contains(word)) {
				power++;
			} else if (DIMINISHERS.contains(word)) {
				power--;
			}
		}
		if (!invoked) {
			return new Failure("create.mushoku.error.no_invocation");
		}
		if (first == null) {
			return new Failure("create.mushoku.error.no_element");
		}
		// L'école la plus nommée ; à égalité, la première.
		Element element = first;
		int best = votes.get(first);
		for (Map.Entry<Element, Integer> vote : votes.entrySet()) {
			if (vote.getValue() > best) {
				element = vote.getKey();
				best = vote.getValue();
			}
		}
		form = formFor(element, form);
		if (form == null) {
			return new Failure("create.mushoku.error.no_form");
		}
		power = Math.clamp(power, 1, MAX_POWER);
		String name = name(requestedName, incantation);
		if (name.isEmpty()) {
			return new Failure("create.mushoku.error.no_name");
		}
		return new Success(element, form, power, words.size(), name, cost(form, power, words.size()));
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
	static String name(String requested, String incantation) {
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

	public record Success(Element element, SpellForm form, int power, int words, String name, float manaCost)
			implements Result {
	}

	public record Failure(String key, Object... args) implements Result {
	}
}
