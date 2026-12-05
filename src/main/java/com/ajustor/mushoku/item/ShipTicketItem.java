package com.ajustor.mushoku.item;

import com.ajustor.mushoku.world.DemonContinent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Un billet de traversée : on embarque, et on débarque de l'autre côté de la mer (au continent démon, ou
 * retour). Le billet est poinçonné : il ne sert qu'une fois.
 */
public class ShipTicketItem extends Item {
	public ShipTicketItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = player.getItemInHand(hand);
		boolean going = level.dimension() != DemonContinent.LEVEL;
		sp.sendSystemMessage(Component.translatable(going ? "item.mushoku.ship_ticket.going" : "item.mushoku.ship_ticket.back"));
		if (!DemonContinent.sail(sp)) {
			sp.sendSystemMessage(Component.translatable("item.mushoku.ship_ticket.failed"));
			return InteractionResult.FAIL;
		}
		stack.consume(1, player);
		return InteractionResult.SUCCESS_SERVER;
	}
}
