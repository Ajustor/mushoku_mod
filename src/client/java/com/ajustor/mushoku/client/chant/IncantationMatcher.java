package com.ajustor.mushoku.client.chant;

import com.ajustor.mushoku.magic.IncantationParser;

import java.util.List;

/**
 * Suit une incantation dite à voix haute : on lui donne ce que la reconnaissance vocale a entendu
 * jusqu'ici, elle dit jusqu'où le mage en est. La reconnaissance se trompe : un mot mal entendu
 * passe s'il ressemble assez au bon, et l'on peut sauter un ou deux mots qu'elle n'a pas saisis. Mais
 * le dernier mot (le nom du sort, qu'on crie en lançant) doit être dit, et la plupart des autres
 * aussi.
 */
public final class IncantationMatcher {
	/** Combien de mots attendus on peut sauter d'un coup. */
	private static final int MAX_SKIP = 3;
	/** À la fin, les derniers mots qu'on peut ne pas avoir entendus si le mage s'est tu. */
	private static final int TAIL = 2;
	/** La part des mots qu'il faut avoir dits. */
	private static final double REQUIRED = 0.7;

	private final List<String> expected;
	private final boolean[] matched;
	private int next;
	private int count;

	public IncantationMatcher(String incantation) {
		this.expected = IncantationParser.words(incantation);
		this.matched = new boolean[expected.size()];
	}

	public List<String> expected() {
		return expected;
	}

	/**
	 * Reprend depuis le début avec tout ce qui a été entendu. Rejouer l'alignement à chaque fois le rend
	 * insensible aux corrections de la reconnaissance, qui réécrit souvent les derniers mots.
	 */
	public void update(String heard) {
		java.util.Arrays.fill(matched, false);
		next = 0;
		count = 0;
		for (String word : IncantationParser.words(heard)) {
			for (int j = next; j < Math.min(expected.size(), next + MAX_SKIP + 1); j++) {
				if (similar(word, expected.get(j))) {
					matched[j] = true;
					count++;
					next = j + 1;
					break;
				}
			}
		}
	}

	/** L'indice du prochain mot à dire. */
	public int next() {
		return next;
	}

	public boolean matched(int index) {
		return matched[index];
	}

	public float progress() {
		return expected.isEmpty() ? 1 : (float) next / expected.size();
	}

	public boolean complete() {
		return complete(false);
	}

	/**
	 * L'incantation est-elle finie ? Normalement il faut avoir dit le dernier mot. Mais certains mots
	 * rares (« cumulonimbus ») manquent au modèle de reconnaissance, qui ne peut alors jamais les
	 * entendre : si le mage a tout dit jusqu'aux deux derniers mots et s'est tu ({@code silent}), on
	 * considère qu'il les a prononcés.
	 */
	public boolean complete(boolean silent) {
		int n = expected.size();
		if (n == 0 || count < Math.ceil(n * REQUIRED)) {
			return false;
		}
		return matched[n - 1] || silent && next >= n - TAIL;
	}

	/** Deux mots se ressemblent-ils assez ? Plus le mot est long, plus on tolère d'erreurs. */
	static boolean similar(String heard, String expected) {
		if (heard.equals(expected)) {
			return true;
		}
		int tolerance = expected.length() >= 8 ? 2 : expected.length() >= 4 ? 1 : 0;
		return tolerance > 0 && Math.abs(heard.length() - expected.length()) <= tolerance
				&& distance(heard, expected) <= tolerance;
	}

	/** La distance de Levenshtein. */
	static int distance(String a, String b) {
		int[] previous = new int[b.length() + 1];
		int[] current = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			previous[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			current[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
			}
			int[] swap = previous;
			previous = current;
			current = swap;
		}
		return previous[b.length()];
	}
}
