package com.ajustor.mushoku.guild;

import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * La guilde des aventuriers. On s'inscrit au tableau de la guilde (on reçoit sa carte d'aventurier), puis
 * on y prend des quêtes : abattre des créatures, ou rapporter des objets. Chaque jour, le tableau propose
 * cinq quêtes du rang de l'aventurier et du rang au-dessus (comme dans le roman, on ne peut pas viser plus
 * haut). Une quête rendue paie en émeraudes et fait monter de rang, de F à S.
 */
public final class Guild {
	/** Les quêtes affichées chaque jour au tableau. */
	private static final int OFFERS = 5;

	/** Les créatures à chasser et les objets à rapporter, rang par rang : [identifiant, nombre]. */
	private static final String[][][] HUNTS = {
			{{"minecraft:zombie", "6"}, {"minecraft:skeleton", "5"}, {"minecraft:spider", "5"}, {"minecraft:slime", "6"}, {"mushoku:goblin", "8"}},
			{{"minecraft:creeper", "5"}, {"minecraft:husk", "6"}, {"minecraft:drowned", "6"}, {"minecraft:zombie", "14"}, {"mushoku:goblin_archer", "5"}},
			{{"minecraft:enderman", "4"}, {"minecraft:witch", "3"}, {"mushoku:demon_brute", "3"}, {"minecraft:pillager", "6"}, {"mushoku:hobgoblin", "2"}},
			{{"mushoku:demon_brute", "6"}, {"minecraft:blaze", "6"}, {"minecraft:vindicator", "4"}, {"minecraft:enderman", "10"}, {"mushoku:ogre", "2"}, {"mushoku:treant", "2"}},
			{{"minecraft:wither_skeleton", "6"}, {"minecraft:ghast", "3"}, {"mushoku:demon_brute", "12"}, {"minecraft:evoker", "2"}},
			{{"minecraft:ravager", "2"}, {"minecraft:elder_guardian", "1"}, {"minecraft:wither_skeleton", "15"}},
			{{"mushoku:badigadi", "1"}, {"mushoku:perugius", "1"}, {"minecraft:wither", "1"}, {"minecraft:warden", "1"}},
	};
	private static final String[][][] GATHERS = {
			{{"minecraft:wheat", "20"}, {"minecraft:leather", "8"}, {"minecraft:bone", "10"}, {"minecraft:string", "10"}},
			{{"minecraft:iron_ingot", "8"}, {"mushoku:magic_crystal", "3"}, {"minecraft:gunpowder", "8"}, {"minecraft:sugar_cane", "24"}},
			{{"minecraft:gold_ingot", "8"}, {"minecraft:ender_pearl", "3"}, {"mushoku:magic_crystal", "8"}, {"minecraft:redstone", "24"}},
			{{"minecraft:diamond", "2"}, {"minecraft:blaze_rod", "6"}, {"minecraft:emerald", "16"}, {"minecraft:obsidian", "12"}},
			{{"minecraft:diamond", "6"}, {"mushoku:magic_crystal", "24"}, {"minecraft:ghast_tear", "2"}},
			{{"minecraft:netherite_scrap", "2"}, {"minecraft:diamond_block", "2"}, {"minecraft:totem_of_undying", "1"}},
			{{"minecraft:nether_star", "1"}, {"minecraft:netherite_ingot", "2"}, {"minecraft:dragon_breath", "4"}},
	};
	/** La récompense de base, en émeraudes, d'une quête de chaque rang. */
	private static final int[] REWARD = {2, 4, 7, 11, 16, 24, 40};

	private Guild() {
	}

	public static AdventurerData data(Player player) {
		return player.getAttachedOrElse(MkAttachments.ADVENTURER, AdventurerData.DEFAULT);
	}

	private static void set(Player player, AdventurerData data) {
		player.setAttached(MkAttachments.ADVENTURER, data);
	}

	private static long day(ServerPlayer player) {
		return player.level().getOverworldClockTime() / 24000;
	}

	/** Les quêtes du jour au tableau, pour ce joueur (toujours les mêmes pour un même jour). */
	public static List<Quest> offers(ServerPlayer player) {
		long day = day(player);
		AdventurerRank rank = data(player).rank();
		RandomSource random = RandomSource.create(day * 31 + player.getUUID().getLeastSignificantBits());
		List<Quest> quests = new ArrayList<>();
		for (int i = 0; i < OFFERS; i++) {
			// Trois quêtes de son rang, deux du rang au-dessus.
			AdventurerRank r = i < 3 ? rank : rank.next();
			boolean hunt = random.nextBoolean();
			String[][] pool = (hunt ? HUNTS : GATHERS)[r.ordinal()];
			String[] pick = pool[random.nextInt(pool.length)];
			// Pas deux fois la même cible le même jour.
			for (int tries = 0; tries < 6 && taken(quests, pick[0]); tries++) {
				hunt = random.nextBoolean();
				pool = (hunt ? HUNTS : GATHERS)[r.ordinal()];
				pick = pool[random.nextInt(pool.length)];
			}
			int count = Integer.parseInt(pick[1]);
			quests.add(new Quest(day + ":" + i + ":" + r.name(), hunt ? Quest.Kind.HUNT : Quest.Kind.GATHER, pick[0], count, r,
					REWARD[r.ordinal()] + random.nextInt(REWARD[r.ordinal()] / 2 + 1)));
		}
		return quests;
	}

	private static boolean taken(List<Quest> quests, String target) {
		return quests.stream().anyMatch(q -> q.target().equals(target));
	}

	/** Ouvre le tableau de la guilde chez le joueur. */
	public static void open(ServerPlayer player) {
		ServerPlayNetworking.send(player, new MkNetwork.OpenGuild(offers(player)));
	}

	/** Ce que le joueur fait au tableau : s'inscrire, prendre, rendre ou abandonner une quête. */
	public static void act(ServerPlayer player, MkNetwork.GuildAction.Action action, String questId) {
		AdventurerData data = data(player);
		switch (action) {
			case REGISTER -> {
				if (!data.registered()) {
					set(player, data.register());
					giveCard(player, AdventurerRank.F);
					com.ajustor.mushoku.registry.MkAdvancements.award(player, "adventurer");
					player.sendSystemMessage(Component.translatable("guild.mushoku.registered"));
					player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 1f, 1f);
				}
			}
			case ACCEPT -> {
				Quest quest = offers(player).stream().filter(q -> q.id().equals(questId)).findFirst().orElse(null);
				if (quest != null && data.registered() && !data.has(questId) && !data.done().contains(questId)
						&& data.active().size() < AdventurerData.MAX_ACTIVE
						&& quest.rank().ordinal() <= data.rank().ordinal() + 1) {
					set(player, data.accept(quest));
				}
			}
			case ABANDON -> set(player, data.remove(questId));
			case TURN_IN -> turnIn(player, data, questId);
		}
		open(player);
	}

	private static void turnIn(ServerPlayer player, AdventurerData data, String questId) {
		AdventurerData.Active active = data.active().stream().filter(a -> a.quest().id().equals(questId)).findFirst().orElse(null);
		if (active == null) {
			return;
		}
		Quest quest = active.quest();
		if (quest.kind() == Quest.Kind.GATHER) {
			// On rapporte les objets : il faut les avoir tous sur soi.
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(quest.target()));
			if (player.getInventory().countItem(item) < quest.count()) {
				player.sendSystemMessage(Component.translatable("guild.mushoku.missing", quest.title()));
				return;
			}
			int left = quest.count();
			for (int slot = 0; slot < player.getInventory().getContainerSize() && left > 0; slot++) {
				ItemStack stack = player.getInventory().getItem(slot);
				if (stack.is(item)) {
					int take = Math.min(left, stack.getCount());
					stack.shrink(take);
					left -= take;
				}
			}
		} else if (!active.finished()) {
			return;
		}
		AdventurerRank before = data.rank();
		AdventurerData after = data.complete(quest, day(player));
		set(player, after);
		ItemStack pay = new ItemStack(Items.EMERALD, quest.reward());
		if (!player.getInventory().add(pay)) {
			player.spawnAtLocation(player.level(), pay);
		}
		player.sendSystemMessage(Component.translatable("guild.mushoku.reward", quest.title(), quest.reward()));
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
		if (after.rank() != before) {
			player.sendSystemMessage(Component.translatable("guild.mushoku.rank_up", after.rank().displayName()));
			player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
			updateCards(player, after.rank());
			// Au rang A, la guilde confie à l'aventurier une relique : le bâton Aqua Heartia.
			if (after.rank() == AdventurerRank.A) {
				com.ajustor.mushoku.registry.MkAdvancements.award(player, "rank_a");
				ItemStack relic = new ItemStack(com.ajustor.mushoku.registry.MkItems.AQUA_HEARTIA);
				if (!player.getInventory().add(relic)) {
					player.spawnAtLocation(player.level(), relic);
				}
				player.sendSystemMessage(Component.translatable("guild.mushoku.relic", relic.getHoverName()));
			}
		}
	}

	/** La carte d'aventurier : au nom du joueur, avec son rang. */
	private static ItemStack card(Player player, AdventurerRank rank) {
		ItemStack card = new ItemStack(MkItems.ADVENTURER_CARD);
		card.set(DataComponents.LORE, new ItemLore(List.of(
				Component.translatable("guild.mushoku.card.name", player.getName()),
				Component.translatable("guild.mushoku.card.rank", rank.displayName()))));
		return card;
	}

	private static void giveCard(ServerPlayer player, AdventurerRank rank) {
		ItemStack card = card(player, rank);
		if (!player.getInventory().add(card)) {
			player.spawnAtLocation(player.level(), card);
		}
	}

	/** Un rang de plus : la guilde met à jour les cartes que le joueur a sur lui. */
	private static void updateCards(ServerPlayer player, AdventurerRank rank) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (player.getInventory().getItem(slot).is(MkItems.ADVENTURER_CARD)) {
				player.getInventory().setItem(slot, card(player, rank));
			}
		}
	}

	public static void register() {
		// Chaque créature abattue fait avancer les quêtes de chasse qui la visent.
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (!(killer instanceof ServerPlayer player)) {
				return;
			}
			AdventurerData data = data(player);
			String id = BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).toString();
			for (AdventurerData.Active a : data.active()) {
				if (a.quest().kind() == Quest.Kind.HUNT && a.quest().target().equals(id) && !a.finished()) {
					data = data.withProgress(a.quest().id(), a.progress() + 1);
					AdventurerData.Active now = data.active().stream().filter(x -> x.quest().id().equals(a.quest().id())).findFirst().orElseThrow();
					player.sendSystemMessage(Component.translatable(now.finished() ? "guild.mushoku.hunt_done" : "guild.mushoku.hunt_progress",
							a.quest().title(), now.progress(), a.quest().count()), true);
				}
			}
			set(player, data);
		});
	}
}
