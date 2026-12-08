package com.ajustor.mushoku.command;

import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.race.Race;
import com.ajustor.mushoku.race.RaceEffects;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.Collection;

/**
 * {@code /mushoku} : pour les opérateurs, changer la race d'un joueur, son mana, ses sorts et leur
 * maîtrise. Utile pour tester, ou pour un serveur qui veut faire autrement.
 */
public final class MushokuCommand {
	private static final SuggestionProvider<CommandSourceStack> RACES = (context, builder) ->
			SharedSuggestionProvider.suggest(Arrays.stream(Race.values()).map(Race::getSerializedName), builder);
	private static final SuggestionProvider<CommandSourceStack> SPELLS = (context, builder) ->
			SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("all"),
					Spells.all().stream().map(Spell::id)), builder);

	private MushokuCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("mushoku")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("race")
						.then(Commands.argument("targets", EntityArgument.players())
								.then(Commands.argument("race", StringArgumentType.word()).suggests(RACES)
										.executes(MushokuCommand::race))))
				.then(Commands.literal("mana")
						.then(Commands.argument("targets", EntityArgument.players())
								.then(Commands.literal("fill").executes(c -> mana(c, Float.NaN, false)))
								.then(Commands.literal("max").then(Commands.argument("value", FloatArgumentType.floatArg(1))
										.executes(c -> mana(c, FloatArgumentType.getFloat(c, "value"), true))))))
				.then(Commands.literal("learn")
						.then(Commands.argument("targets", EntityArgument.players())
								.then(Commands.argument("spell", StringArgumentType.word()).suggests(SPELLS)
										.executes(MushokuCommand::learn))))
				.then(Commands.literal("mastery")
						.then(Commands.argument("targets", EntityArgument.players())
								.then(Commands.argument("spell", StringArgumentType.word()).suggests(SPELLS)
										.then(Commands.argument("value", FloatArgumentType.floatArg(0, 100))
												.executes(MushokuCommand::mastery)))))
				.then(Commands.literal("reset")
						.then(Commands.argument("targets", EntityArgument.players()).executes(MushokuCommand::reset))));
	}

	private static int race(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		String name = StringArgumentType.getString(c, "race");
		Race race = Arrays.stream(Race.values()).filter(r -> r.getSerializedName().equals(name)).findFirst().orElse(null);
		if (race == null) {
			c.getSource().sendFailure(Component.translatable("command.mushoku.unknown_race", name));
			return 0;
		}
		Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");
		for (ServerPlayer player : players) {
			MagicState.update(player, data -> data.withRace(race));
			RaceEffects.apply(player);
		}
		c.getSource().sendSuccess(() -> Component.translatable("command.mushoku.race", players.size(), race.displayName()), true);
		return players.size();
	}

	private static int mana(CommandContext<CommandSourceStack> c, float max, boolean setMax) throws CommandSyntaxException {
		Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");
		for (ServerPlayer player : players) {
			MagicState.update(player, data -> (setMax ? data.withMaxMana(max) : data).withMana(Float.MAX_VALUE));
		}
		c.getSource().sendSuccess(() -> Component.translatable("command.mushoku.mana", players.size()), true);
		return players.size();
	}

	private static int learn(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		String id = StringArgumentType.getString(c, "spell");
		Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");
		if (!id.equals("all") && Spells.get(id).isEmpty()) {
			c.getSource().sendFailure(Component.translatable("command.mushoku.unknown_spell", id));
			return 0;
		}
		for (ServerPlayer player : players) {
			MagicData data = MagicState.get(player);
			if (id.equals("all")) {
				for (Spell spell : Spells.all()) {
					data = data.learn(spell.id());
				}
			} else {
				data = data.learn(id);
			}
			MagicState.set(player, data);
		}
		c.getSource().sendSuccess(() -> Component.translatable("command.mushoku.learn", players.size(), id), true);
		return players.size();
	}

	private static int mastery(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		String id = StringArgumentType.getString(c, "spell");
		float value = FloatArgumentType.getFloat(c, "value");
		Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");
		for (ServerPlayer player : players) {
			MagicState.update(player, data -> {
				if (!id.equals("all")) {
					return data.withMastery(id, value);
				}
				for (Spell spell : data.knownSpells()) {
					data = data.withMastery(spell.id(), value);
				}
				return data;
			});
		}
		c.getSource().sendSuccess(() -> Component.translatable("command.mushoku.mastery", players.size(), id, value), true);
		return players.size();
	}

	private static int reset(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		Collection<ServerPlayer> players = EntityArgument.getPlayers(c, "targets");
		for (ServerPlayer player : players) {
			MagicState.set(player, MagicData.DEFAULT);
			com.ajustor.mushoku.story.StoryQuests.reset(player);
			RaceEffects.apply(player);
		}
		c.getSource().sendSuccess(() -> Component.translatable("command.mushoku.reset", players.size()), true);
		return players.size();
	}
}
