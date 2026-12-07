package com.ajustor.mushoku.item;

import com.ajustor.mushoku.magic.Theory;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Un traité de théorie magique. On l'ouvre pour le lire (les règles, les mots-clés, des exemples) ; la
 * première lecture l'apprend pour toujours, et permet de composer des sorts de ce sujet dans le grimoire.
 * Le livre n'est pas consommé : on peut le relire, ou le prêter.
 */
public class TheoryBookItem extends Item {
	/** Le client ouvre le livre (posé par le client au démarrage : le serveur n'a pas d'écran). */
	public static Consumer<Theory> opener = theory -> {
	};

	private final Theory theory;

	public TheoryBookItem(Theory theory, Properties properties) {
		super(properties);
		this.theory = theory;
	}

	public Theory theory() {
		return theory;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) {
			opener.accept(theory);
		} else if (player instanceof ServerPlayer sp && Theory.learn(sp, theory)) {
			sp.sendSystemMessage(Component.translatable("theory.mushoku.learned", theory.title()));
			com.ajustor.mushoku.registry.MkAdvancements.award(sp, "theory");
			level.playSound(null, sp.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8f, 1.3f);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip,
			TooltipFlag flag) {
		tooltip.accept(Component.translatable("theory.mushoku.tooltip").withStyle(ChatFormatting.GRAY));
	}
}
