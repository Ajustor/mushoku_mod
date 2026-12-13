package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.registry.MkAttachments;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * La théorie de la magie, apprise dans les traités. Pour composer un sort de toutes pièces, il faut avoir
 * étudié l'introduction (la structure d'une incantation), le traité de l'école du sort, le traité des
 * formes pour les écoles d'attaque, et le traité de la grandeur pour un sort amplifié. Chaque traité se lit
 * comme un livre : il explique les règles, donne les mots-clés et des exemples d'incantations.
 */
public enum Theory {
	INTRODUCTION(null, 0xFF7A5A3A, 0xFFE8D088),
	FIRE(Element.FIRE, 0xFF9A2A1A, 0xFFFFA040),
	WATER(Element.WATER, 0xFF1A3A8A, 0xFF7FC8FF),
	WIND(Element.WIND, 0xFF2A6A4A, 0xFFD0F0E0),
	EARTH(Element.EARTH, 0xFF5A4A2A, 0xFFB0A070),
	HEALING(Element.HEALING, 0xFF2A7A3A, 0xFFF0F0B0),
	BARRIER(Element.BARRIER, 0xFF4A4A6A, 0xFFC0D0FF),
	DETOX(Element.DETOX, 0xFF4A2A6A, 0xFFB0F0A0),
	FORMS(null, 0xFF3A3A4A, 0xFFD0D0E0),
	AMPLIFICATION(null, 0xFF6A1A4A, 0xFFFFD35C);

	/** Le nombre de pages de chaque traité (theory.mushoku.&lt;id&gt;.page.&lt;n&gt;). */
	public static final int PAGES = 4;

	private final Element element;
	private final int cover;
	private final int emblem;

	Theory(Element element, int cover, int emblem) {
		this.element = element;
		this.cover = cover;
		this.emblem = emblem;
	}

	public String id() {
		return name().toLowerCase();
	}

	public int cover() {
		return cover;
	}

	public int emblem() {
		return emblem;
	}

	public Component title() {
		return Component.translatable("theory.mushoku." + id() + ".title");
	}

	public List<Component> pages() {
		List<Component> pages = new ArrayList<>();
		for (int i = 0; i < PAGES; i++) {
			pages.add(Component.translatable("theory.mushoku." + id() + ".page." + i));
		}
		return pages;
	}

	public static Theory of(Element element) {
		for (Theory t : values()) {
			if (t.element == element) {
				return t;
			}
		}
		return INTRODUCTION;
	}

	// ---- Ce que le joueur a étudié --------------------------------------------------------------

	public static List<String> known(Player player) {
		return player.getAttachedOrElse(MkAttachments.THEORY, List.of());
	}

	public static boolean knows(Player player, Theory theory) {
		return player.isCreative() || known(player).contains(theory.id());
	}

	/** Le joueur étudie ce traité ; renvoie false s'il le connaissait déjà. */
	public static boolean learn(Player player, Theory theory) {
		List<String> known = known(player);
		if (known.contains(theory.id())) {
			return false;
		}
		List<String> updated = new ArrayList<>(known);
		updated.add(theory.id());
		player.setAttached(MkAttachments.THEORY, List.copyOf(updated));
		return true;
	}

	/** Le premier traité qui manque au joueur pour composer ce sort, s'il en manque un. */
	public static Optional<Theory> missing(Player player, IncantationParser.Success spell) {
		return needed(spell.element(), spell.power(), spell.secondary()).stream().filter(t -> !knows(player, t)).findFirst();
	}

	/** Pour un sort combiné, il faut aussi le traité de la seconde école. */
	public static List<Theory> needed(Element element, int power, Element secondary) {
		List<Theory> needed = needed(element, power);
		if (secondary != null && !needed.contains(of(secondary))) {
			needed.add(needed.indexOf(of(element)) + 1, of(secondary));
		}
		return needed;
	}

	/** Les traités qu'il faut avoir lus pour composer un sort de cette école et de cette puissance. */
	public static List<Theory> needed(Element element, int power) {
		List<Theory> needed = new ArrayList<>();
		needed.add(INTRODUCTION);
		needed.add(of(element));
		if (element.attack()) {
			needed.add(FORMS);
		}
		if (power > 1) {
			needed.add(AMPLIFICATION);
		}
		return needed;
	}
}
