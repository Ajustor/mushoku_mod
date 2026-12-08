package com.ajustor.mushoku.story;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.registry.MkAdvancements;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.registry.MkCharacters;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;

/**
 * Les quêtes racontées : un personnage propose sa quête quand on lui parle, rappelle ce qu'il reste à
 * faire, et la reprend quand tout est fait.
 *
 * <p>Un clic sur un personnage passe d'abord par ici. Seul un rendu (une étape « parler » ou « rapporter »,
 * ou le retour au personnage) prend le clic ; une proposition ou un rappel n'est qu'une réplique de plus,
 * et le personnage enseigne ou commerce ensuite comme d'habitude.
 */
public final class StoryQuests {
	private StoryQuests() {
	}

	public static StoryData data(ServerPlayer player) {
		return player.getAttachedOrElse(MkAttachments.STORY, StoryData.DEFAULT);
	}

	private static void set(ServerPlayer player, StoryData data) {
		player.setAttached(MkAttachments.STORY, data);
	}

	public static boolean done(ServerPlayer player, String id) {
		return data(player).done().contains(id);
	}

	/** Oublie toutes les quêtes racontées (commande /mushoku reset). */
	public static void reset(ServerPlayer player) {
		set(player, StoryData.DEFAULT);
	}

	// ---- Parler aux personnages --------------------------------------------------------------

	/**
	 * Rend une étape au personnage, s'il y en a une : parler à lui, lui rapporter des objets, ou revenir
	 * le voir à la fin. Prend alors le clic.
	 */
	public static boolean turnIn(ServerPlayer player, CharacterEntity entity, NovelCharacter who) {
		StoryData data = data(player);
		for (Map.Entry<String, StoryData.Progress> e : data.active().entrySet()) {
			StoryQuest quest = StoryQuest.byId(e.getKey());
			if (quest == null) {
				continue;
			}
			StoryData.Progress p = e.getValue();
			if (p.step() >= quest.steps().size()) {
				if (who == quest.giver()) {
					complete(player, entity, quest);
					return true;
				}
				continue;
			}
			StoryQuest.Step step = quest.steps().get(p.step());
			if (step.kind() == StoryQuest.Kind.TALK && step.target().equals(who.id())) {
				say(player, entity, Component.translatable(quest.key("step." + p.step())));
				advance(player, quest, p.step());
				return true;
			}
			if (step.kind() == StoryQuest.Kind.BRING && who == quest.giver()) {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(step.target()));
				if (player.getInventory().countItem(item) < step.count()) {
					continue;
				}
				take(player, item, step.count());
				advance(player, quest, p.step());
				if (data(player).active().get(quest.id()).step() >= quest.steps().size()) {
					complete(player, entity, quest);
				}
				return true;
			}
		}
		return false;
	}

	/**
	 * Le personnage propose sa quête, ou rappelle celle en cours. Rend vrai s'il a parlé, pour qu'il ne
	 * dise pas en plus une réplique au hasard.
	 */
	public static boolean talk(ServerPlayer player, CharacterEntity entity, NovelCharacter who) {
		StoryData data = data(player);
		for (StoryQuest quest : StoryQuest.values()) {
			if (quest.giver() == who && data.active().containsKey(quest.id())) {
				say(player, entity, Component.translatable("story.mushoku.remind"));
				player.sendSystemMessage(objective(quest, data.active().get(quest.id())));
				return true;
			}
		}
		for (StoryQuest quest : StoryQuest.values()) {
			if (quest.giver() == who && !data.done().contains(quest.id()) && quest.ready(player)) {
				start(player, entity, quest);
				return true;
			}
		}
		return false;
	}

	public static void start(ServerPlayer player, Entity giver, StoryQuest quest) {
		StoryData.Progress p = new StoryData.Progress(0, 0);
		set(player, data(player).with(quest.id(), p));
		if (giver != null) {
			say(player, giver, Component.translatable(quest.key("start")));
		}
		player.sendSystemMessage(Component.translatable("story.mushoku.started", title(quest)).withStyle(net.minecraft.ChatFormatting.GOLD));
		player.sendSystemMessage(objective(quest, p));
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
	}

	private static void complete(ServerPlayer player, Entity giver, StoryQuest quest) {
		set(player, data(player).finish(quest.id()));
		say(player, giver, Component.translatable(quest.key("done")));
		StoryQuest.Reward r = quest.reward();
		give(player, new ItemStack(Items.EMERALD, r.emeralds()));
		give(player, r.item().get());
		player.giveExperiencePoints(r.xp());
		player.sendSystemMessage(Component.translatable("story.mushoku.completed", title(quest)).withStyle(net.minecraft.ChatFormatting.GOLD));
		player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
		MkAdvancements.award(player, "story");
		if (quest == StoryQuest.PAUL_ZENITH) {
			MkAdvancements.award(player, "labyrinth");
		}
	}

	// ---- Avancer -----------------------------------------------------------------------------

	/** L'étape est faite : on passe à la suivante, ou il ne reste qu'à revenir voir le personnage. */
	private static void advance(ServerPlayer player, StoryQuest quest, int step) {
		StoryData.Progress next = new StoryData.Progress(step + 1, 0);
		set(player, data(player).with(quest.id(), next));
		player.sendSystemMessage(objective(quest, next));
	}

	/** Une étape qui se compte (chasser, lancer un sort) avance d'un cran. */
	private static void count(ServerPlayer player, StoryQuest.Kind kind, String target) {
		for (Map.Entry<String, StoryData.Progress> e : Map.copyOf(data(player).active()).entrySet()) {
			StoryQuest quest = StoryQuest.byId(e.getKey());
			StoryData.Progress p = e.getValue();
			if (quest == null || p.step() >= quest.steps().size()) {
				continue;
			}
			StoryQuest.Step step = quest.steps().get(p.step());
			if (step.kind() != kind || !step.target().equals(target)) {
				continue;
			}
			int n = p.count() + 1;
			player.sendSystemMessage(Component.translatable("story.mushoku.progress", title(quest), n, step.count()), true);
			if (n >= step.count()) {
				advance(player, quest, p.step());
			} else {
				set(player, data(player).with(quest.id(), new StoryData.Progress(p.step(), n)));
			}
		}
	}

	/** Un sort lancé sans incantation (appelé par Casting). */
	public static void silentCast(ServerPlayer player, String spell) {
		count(player, StoryQuest.Kind.SILENT_CAST, spell);
	}

	// ---- Textes ------------------------------------------------------------------------------

	public static Component title(StoryQuest quest) {
		return Component.translatable(quest.key("title"));
	}

	private static Component name(NovelCharacter who) {
		return MkCharacters.type(who).getDescription();
	}

	/** « » Abattre des Zombies (3/8) », « » Retourner voir Paul »... */
	public static Component objective(StoryQuest quest, StoryData.Progress p) {
		MutableComponent what;
		if (p.step() >= quest.steps().size()) {
			what = Component.translatable("story.mushoku.objective.return", name(quest.giver()));
		} else {
			StoryQuest.Step step = quest.steps().get(p.step());
			what = switch (step.kind()) {
				case HUNT -> Component.translatable("story.mushoku.objective.hunt",
						BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(step.target())).getDescription(), p.count(), step.count());
				case BRING -> Component.translatable("story.mushoku.objective.bring", step.count(),
						BuiltInRegistries.ITEM.getValue(Identifier.parse(step.target())).getDefaultInstance().getHoverName(),
						name(quest.giver()));
				case TALK -> Component.translatable("story.mushoku.objective.talk",
						name(NovelCharacter.valueOf(step.target().toUpperCase())));
				case SILENT_CAST -> Component.translatable("story.mushoku.objective.silent",
						Component.translatable("spell.mushoku." + step.target()), p.count(), step.count());
			};
		}
		return Component.translatable("story.mushoku.objective", what).withStyle(net.minecraft.ChatFormatting.YELLOW);
	}

	private static void say(ServerPlayer player, Entity who, Component line) {
		player.sendSystemMessage(Component.translatable("character.mushoku.says", who.getDisplayName(), line));
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			player.spawnAtLocation(player.level(), stack);
		}
	}

	private static void take(ServerPlayer player, Item item, int count) {
		int left = count;
		for (int slot = 0; slot < player.getInventory().getContainerSize() && left > 0; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) {
				int n = Math.min(left, stack.getCount());
				stack.shrink(n);
				left -= n;
			}
		}
	}

	public static void register() {
		// Les créatures abattues par le joueur, ou par un compagnon qu'il a recruté.
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			ServerPlayer player = killer instanceof ServerPlayer sp ? sp
					: killer instanceof CharacterEntity c && c.owner().orElse(null) instanceof ServerPlayer sp ? sp : null;
			if (player != null) {
				count(player, StoryQuest.Kind.HUNT, BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).toString());
			}
		});
	}
}
