package com.ajustor.mushoku.character;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;

/**
 * La maison d'un compagnon : accroupi, la main vide, on clique sur un lit ; le compagnon le plus proche (à dix blocs)
 * le prend pour le sien. Laissé en attente, il y rentre dormir chaque nuit. Cliquer de nouveau sur son lit le lui
 * reprend.
 */
public final class CompanionHomes {
	/** Le compagnon doit être là quand on lui montre son lit. */
	private static final double PICK_RANGE = 10;
	/** Où chercher un compagnon qui aurait déjà ce lit. */
	private static final double OWNER_SEARCH = 64;

	private CompanionHomes() {
	}

	/** La tête du lit : c'est là qu'on dort. */
	public static BlockPos head(BlockPos pos, BlockState state) {
		return state.getValue(BedBlock.PART) == BedPart.HEAD ? pos : pos.relative(state.getValue(BedBlock.FACING));
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
					|| !(player instanceof ServerPlayer sp)) {
				return InteractionResult.PASS;
			}
			BlockState state = level.getBlockState(hit.getBlockPos());
			if (!(state.getBlock() instanceof BedBlock)) {
				return InteractionResult.PASS;
			}
			BlockPos head = head(hit.getBlockPos(), state);
			GlobalPos here = GlobalPos.of(level.dimension(), head);
			var holder = level.getEntitiesOfClass(CharacterEntity.class, new AABB(head).inflate(OWNER_SEARCH),
					c -> c.home().filter(here::equals).isPresent()).stream().findFirst();
			if (holder.isPresent()) {
				CharacterEntity c = holder.get();
				if (c.isOwnedBy(sp)) {
					c.setHome(null);
					sp.sendOverlayMessage(Component.translatable("companion.mushoku.home.cleared", c.getDisplayName()));
				} else {
					sp.sendOverlayMessage(Component.translatable("companion.mushoku.home.taken", c.getDisplayName()));
				}
				return InteractionResult.SUCCESS;
			}
			var nearest = level.getEntitiesOfClass(CharacterEntity.class, new AABB(head).inflate(PICK_RANGE), c -> c.isOwnedBy(sp))
					.stream().min(Comparator.comparingDouble(c -> c.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(head))));
			if (nearest.isEmpty()) {
				// Pas de compagnon à côté : le lit reste un lit.
				return InteractionResult.PASS;
			}
			nearest.get().setHome(here);
			sp.sendOverlayMessage(Component.translatable("companion.mushoku.home.set", nearest.get().getDisplayName()));
			return InteractionResult.SUCCESS;
		});
	}
}
