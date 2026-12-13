package com.ajustor.mushoku.magic;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ce qu'il faut pour inventer un sort : une place dans le grimoire, la théorie, et un sort déjà connu
 * de l'école au rang voulu. Le serveur s'en sert pour accepter ou refuser, l'écran pour cocher : ils ne
 * peuvent pas se contredire.
 */
public final class SpellCreation {
	private SpellCreation() {
	}

	/** Une condition, remplie ou non. */
	public record Check(Component label, boolean ok) {
	}

	/** Le rang de l'école qu'il faut connaître : la puissance du sort. */
	public static SpellRank neededRank(int power) {
		return SpellRank.values()[Math.clamp(power, 1, SpellRank.values().length) - 1];
	}

	public static boolean roomLeft(MagicData data) {
		return data.customSpells().size() < MagicData.MAX_CUSTOM_SPELLS;
	}

	public static boolean skilled(Player player, MagicData data, Element element, int power) {
		SpellRank known = data.highestRank(element).orElse(null);
		return player.isCreative() || known != null && known.atLeast(neededRank(power));
	}

	/** Toutes les conditions, dans l'ordre où le serveur les vérifie. */
	public static List<Check> checks(Player player, Element element, int power) {
		return checks(player, element, power, null);
	}

	/** Pour un sort combiné, il faut connaître les deux écoles au rang du sort. */
	public static List<Check> checks(Player player, Element element, int power, Element secondary) {
		MagicData data = MagicState.get(player);
		List<Check> checks = new ArrayList<>();
		checks.add(new Check(Component.translatable("create.mushoku.check.room", data.customSpells().size(),
				MagicData.MAX_CUSTOM_SPELLS), roomLeft(data)));
		for (Theory theory : Theory.needed(element, power, secondary)) {
			checks.add(new Check(Component.translatable("create.mushoku.check.theory", theory.title()),
					Theory.knows(player, theory)));
		}
		checks.add(new Check(Component.translatable("create.mushoku.check.rank", neededRank(power).displayName(),
				element.displayName()), skilled(player, data, element, power)));
		if (secondary != null) {
			checks.add(new Check(Component.translatable("create.mushoku.check.rank", neededRank(power).displayName(),
					secondary.displayName()), skilled(player, data, secondary, power)));
		}
		return checks;
	}

	/** Pourquoi le serveur refuse ce sort, s'il le refuse. */
	public static Optional<Component> refusal(Player player, IncantationParser.Success spell) {
		MagicData data = MagicState.get(player);
		if (!roomLeft(data)) {
			return Optional.of(Component.translatable("create.mushoku.error.too_many", MagicData.MAX_CUSTOM_SPELLS));
		}
		Optional<Theory> missing = Theory.missing(player, spell);
		if (missing.isPresent()) {
			return Optional.of(Component.translatable("create.mushoku.error.theory", missing.get().title()));
		}
		if (!skilled(player, data, spell.element(), spell.power())) {
			return Optional.of(Component.translatable("create.mushoku.error.not_skilled", spell.element().displayName(),
					neededRank(spell.power()).displayName()));
		}
		if (spell.secondary() != null && !skilled(player, data, spell.secondary(), spell.power())) {
			return Optional.of(Component.translatable("create.mushoku.error.not_skilled", spell.secondary().displayName(),
					neededRank(spell.power()).displayName()));
		}
		return Optional.empty();
	}
}
