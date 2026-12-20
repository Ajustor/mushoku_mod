package com.ajustor.mushoku.item;

import com.ajustor.mushoku.magic.CustomSpell;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.SpellRank;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * Ce qui enseigne des sorts : le manuel de magie (les sorts débutants, comme celui que Rudeus lisait
 * enfant), les parchemins (un sort chacun) et les tomes des bibliothèques de l'académie (un sort chacun). On
 * lit, on apprend ; le manuel et le parchemin se consument, le tome reste : on le range, on le prête.
 * <p>
 * On n'apprend pas un sort au-dessus de son niveau : pour un sort intermédiaire, il faut avoir une
 * maîtrise de 50 dans un sort débutant de la même école, et ainsi de suite.
 */
public class SpellBookItem extends Item {
	public static final float PREREQUISITE_MASTERY = 50;

	private final boolean textbook;
	private final boolean consumed;

	public SpellBookItem(boolean textbook, Properties properties) {
		this(textbook, true, properties);
	}

	/** Un livre qui enseigne ; s'il n'est pas consommé, on peut le relire ou le prêter (les tomes). */
	public SpellBookItem(boolean textbook, boolean consumed, Properties properties) {
		super(properties);
		this.textbook = textbook;
		this.consumed = consumed;
	}

	/** Le tome porte le nom de son sort : sur une étagère, on doit savoir lequel prendre. */
	@Override
	public Component getName(ItemStack stack) {
		if (!textbook && !consumed) {
			Optional<Spell> spell = scrollSpell(stack);
			if (spell.isPresent()) {
				return Component.translatable("item.mushoku.spell_tome.named", spell.get().displayName());
			}
		}
		return super.getName(stack);
	}

	public static Optional<Spell> scrollSpell(ItemStack stack) {
		String id = stack.get(MkComponents.SCROLL_SPELL);
		return id == null ? Optional.empty() : Spells.get(id);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!(player instanceof ServerPlayer server)) {
			return InteractionResult.SUCCESS;
		}
		CustomSpell custom = textbook ? null : stack.get(MkComponents.SCROLL_CUSTOM);
		if (custom != null) {
			return readCustom(level, server, stack, custom);
		}
		List<Spell> spells = textbook ? Spells.TEXTBOOK : scrollSpell(stack).map(List::of).orElse(List.of());
		MagicData data = MagicState.get(server);
		boolean learnedAny = false;
		for (Spell spell : spells) {
			if (data.learned().contains(spell.id())) {
				continue;
			}
			Optional<Component> missing = missingPrerequisite(data, spell);
			if (missing.isPresent() && !player.isCreative()) {
				server.sendSystemMessage(missing.get().copy().withStyle(ChatFormatting.RED));
				continue;
			}
			data = data.learn(spell.id());
			learnedAny = true;
			server.sendSystemMessage(Component.translatable("learn.mushoku.learned", spell.displayName(),
					spell.rank().displayName(), spell.element().displayName()).withStyle(ChatFormatting.AQUA));
		}
		if (!learnedAny) {
			MagicData current = data;
			if (spells.stream().allMatch(s -> current.learned().contains(s.id()))) {
				server.sendOverlayMessage(Component.translatable("learn.mushoku.nothing_new"));
			}
			return InteractionResult.FAIL;
		}
		MagicState.set(server, data);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
				1f, 1f);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE,
				SoundSource.PLAYERS, 1f, 1.2f);
		// Le manuel, comme un parchemin, se consume une fois lu ; le tome d'une bibliothèque reste.
		if (consumed) {
			stack.consume(1, player);
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Un sort inventé par un autre joueur : on l'apprend comme les siens, s'il est à sa portée. */
	private static InteractionResult readCustom(Level level, ServerPlayer player, ItemStack stack, CustomSpell custom) {
		MagicData data = MagicState.get(player);
		Spell spell = custom.toSpell();
		if (data.knowsCustom(custom)) {
			player.sendOverlayMessage(Component.translatable("learn.mushoku.nothing_new"));
			return InteractionResult.FAIL;
		}
		if (data.customSpells().size() >= MagicData.MAX_CUSTOM_SPELLS) {
			player.sendSystemMessage(Component.translatable("create.mushoku.error.too_many", MagicData.MAX_CUSTOM_SPELLS)
					.withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		Optional<Component> missing = missingPrerequisite(data, spell);
		if (missing.isPresent() && !player.isCreative()) {
			player.sendSystemMessage(missing.get().copy().withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		MagicState.set(player, data.addCopy(custom));
		player.sendSystemMessage(Component.translatable("learn.mushoku.learned", spell.displayName(),
				spell.rank().displayName(), spell.element().displayName()).withStyle(ChatFormatting.AQUA));
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
				1f, 1f);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE,
				SoundSource.PLAYERS, 1f, 1.2f);
		stack.consume(1, player);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Ce qui manque pour apprendre ce sort, s'il manque quelque chose. */
	public static Optional<Component> missingPrerequisite(MagicData data, Spell spell) {
		if (spell.rank() == SpellRank.BEGINNER) {
			return Optional.empty();
		}
		SpellRank previous = SpellRank.values()[spell.rank().ordinal() - 1];
		// Au-delà de l'intermédiaire, il suffit d'un sort du rang précédent... ou d'un rang plus bas encore
		// si l'école n'en a pas (la foudre, rang roi, demande un sort saint de l'eau).
		for (int r = previous.ordinal(); r >= 0; r--) {
			SpellRank rank = SpellRank.values()[r];
			boolean schoolHasRank = Spells.all().stream().anyMatch(s -> s.element() == spell.element() && s.rank() == rank);
			if (schoolHasRank) {
				if (data.bestMastery(spell.element(), rank) >= PREREQUISITE_MASTERY) {
					return Optional.empty();
				}
				return Optional.of(Component.translatable("learn.mushoku.prerequisite", spell.displayName(),
						rank.displayName(), spell.element().displayName(), (int) PREREQUISITE_MASTERY));
			}
		}
		return Optional.empty();
	}
}
