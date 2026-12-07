package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.registry.MkAdvancements;
import com.ajustor.mushoku.registry.MkComponents;
import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Partager son savoir : depuis son grimoire, un mage transcrit sur un parchemin vierge un sort qu'il
 * maîtrise assez pour l'enseigner, comme Rudeus qui écrivait des leçons pour ses élèves. Le parchemin
 * se donne ; son lecteur apprend le sort (s'il est à sa portée), même un sort inventé par l'auteur.
 * <p>
 * Écrire un sort demande de le dominer (maîtrise de {@link #MIN_MASTERY}) et coûte du mana : l'encre
 * du parchemin en garde la trace.
 */
public final class Transcription {
	public static final float MIN_MASTERY = 50;
	/** Le mana dépensé, en multiple du coût du sort. */
	public static final float MANA_FACTOR = 2;

	private Transcription() {
	}

	public static void transcribe(ServerPlayer player, String id) {
		MagicData data = MagicState.get(player);
		Optional<Spell> known = data.spell(id);
		if (known.isEmpty()) {
			return;
		}
		Spell spell = known.get();
		boolean creative = player.isCreative();
		if (!creative && data.mastery(id) < MIN_MASTERY) {
			fail(player, Component.translatable("scroll.mushoku.not_mastered", spell.displayName(), (int) MIN_MASTERY));
			return;
		}
		int slot = blankSlot(player);
		if (slot < 0 && !creative) {
			fail(player, Component.translatable("scroll.mushoku.no_blank"));
			return;
		}
		float cost = spell.manaCost() * MANA_FACTOR;
		if (!creative && data.mana() < cost) {
			fail(player, Component.translatable("scroll.mushoku.no_mana", (int) Math.ceil(cost)));
			return;
		}
		if (slot >= 0) {
			player.getInventory().getItem(slot).shrink(1);
		}
		if (!creative) {
			MagicState.set(player, data.withMana(data.mana() - cost));
		}
		ItemStack scroll = scroll(data, spell, player.getName().getString());
		if (!player.getInventory().add(scroll)) {
			player.spawnAtLocation(player.level(), scroll);
		}
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER,
				SoundSource.PLAYERS, 1f, 1f);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE,
				SoundSource.PLAYERS, 0.8f, 1.4f);
		player.sendSystemMessage(Component.translatable("scroll.mushoku.written", spell.displayName())
				.withStyle(ChatFormatting.AQUA));
		MkAdvancements.award(player, "scribe");
	}

	/** Le parchemin qui enseigne ce sort, signé de son auteur. */
	public static ItemStack scroll(MagicData data, Spell spell, String author) {
		ItemStack stack = new ItemStack(MkItems.SPELL_SCROLL);
		Optional<CustomSpell> custom = data.custom(spell.id());
		if (custom.isPresent()) {
			stack.set(MkComponents.SCROLL_CUSTOM, custom.get());
		} else {
			stack.set(MkComponents.SCROLL_SPELL, spell.id());
		}
		stack.set(MkComponents.SCROLL_AUTHOR, author);
		return stack;
	}

	private static int blankSlot(ServerPlayer player) {
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (inventory.getItem(i).is(MkItems.BLANK_SCROLL)) {
				return i;
			}
		}
		return -1;
	}

	private static void fail(ServerPlayer player, Component message) {
		player.sendSystemMessage(message.copy().withStyle(ChatFormatting.RED));
	}
}
