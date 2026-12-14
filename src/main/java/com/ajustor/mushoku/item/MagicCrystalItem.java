package com.ajustor.mushoku.item;

import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.particle.MkParticles;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Un éclat de pierre magique : du mana cristallisé. Serré dans la main, il se vide dans le mage et s'effrite.
 * C'est la seule façon de retrouver du mana plus vite que le repos : la vitesse de récupération, elle, est innée.
 */
public class MagicCrystalItem extends Item {
	/** Le mana que contient un éclat. */
	public static final float MANA = 50;
	/** Le temps avant de pouvoir en absorber un autre : le corps doit d'abord accueillir ce mana. */
	private static final int COOLDOWN = 40;

	public MagicCrystalItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		MagicData data = MagicState.get(sp);
		if (data.mana() >= data.maxMana()) {
			sp.sendOverlayMessage(Component.translatable("item.mushoku.magic_crystal.full"));
			return InteractionResult.FAIL;
		}
		ItemStack stack = player.getItemInHand(hand);
		float gained = Math.min(MANA, data.maxMana() - data.mana());
		MagicState.set(sp, data.withMana(data.mana() + gained));
		stack.consume(1, player);
		player.getCooldowns().addCooldown(stack, COOLDOWN);
		ServerLevel server = sp.level();
		server.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.9f, 1.3f);
		server.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.4f, 1.8f);
		// Le mana du cristal remonte le long du bras et se fond dans le mage.
		server.sendParticles(MkParticles.glow(0x9AD4FF, 0.25f, 14), true, true, sp.getX(), sp.getY() + 1, sp.getZ(), 16, 0.35, 0.5,
				0.35, 0.02);
		sp.sendOverlayMessage(Component.translatable("item.mushoku.magic_crystal.absorbed", Math.round(gained)));
		return InteractionResult.SUCCESS_SERVER;
	}
}
