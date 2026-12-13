package com.ajustor.mushoku.circle;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.CustomSpell;
import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.registry.MkBlocks;
import com.ajustor.mushoku.registry.MkComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Ce que font les cercles magiques, côté serveur. */
public final class MagicCircles {
	public static final BlockEntityType<MagicCircleBlockEntity> BLOCK_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, Mushoku.id("magic_circle"),
			new BlockEntityType<>(MagicCircleBlockEntity::new, Set.of(MkBlocks.AMPLIFICATION_CIRCLE, MkBlocks.SEAL_CIRCLE,
					MkBlocks.TELEPORT_CIRCLE)));

	/** Dans un cercle d'amplification, un sort est plus fort... */
	public static final float AMPLIFY_POWER = 1.5f;
	/** ...et coûte moins de mana : le cercle porte une part du travail. */
	public static final float AMPLIFY_COST = 0.8f;
	/** Le temps à passer au centre d'un cercle de téléportation avant de partir. */
	public static final int TELEPORT_TICKS = 40;

	private MagicCircles() {
	}

	public static void register() {
		// Le chargement de la classe inscrit le type de bloc-entité.
	}

	/** Le cercle de ce type dont le joueur se tient au centre, s'il y en a un. */
	public static Optional<MagicCircleBlockEntity> around(Player player, CircleType type) {
		Level level = player.level();
		BlockPos feet = player.blockPosition();
		MagicCircleBlockEntity best = null;
		double bestDist = CircleType.RADIUS * CircleType.RADIUS;
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-2, -1, -2), feet.offset(2, 1, 2))) {
			if (level.getBlockState(pos).getBlock() instanceof MagicCircleBlock block && block.type() == type
					&& level.getBlockEntity(pos) instanceof MagicCircleBlockEntity circle) {
				double dx = player.getX() - (pos.getX() + 0.5), dz = player.getZ() - (pos.getZ() + 0.5);
				double d = dx * dx + dz * dz;
				if (d <= bestDist) {
					bestDist = d;
					best = circle;
				}
			}
		}
		return Optional.ofNullable(best);
	}

	// ---- Amplification ----------------------------------------------------------------------------

	public static float powerBonus(Player player) {
		return around(player, CircleType.AMPLIFICATION).isPresent() ? AMPLIFY_POWER : 1f;
	}

	public static float costFactor(Player player) {
		return around(player, CircleType.AMPLIFICATION).isPresent() ? AMPLIFY_COST : 1f;
	}

	// ---- Scellement -------------------------------------------------------------------------------

	/**
	 * Un sort lancé au centre d'un cercle de scellement vide y reste enfermé, au lieu de partir. Renvoie
	 * true si le sort a été scellé.
	 */
	public static boolean trySeal(ServerPlayer player, Spell spell, float power) {
		Optional<MagicCircleBlockEntity> found = around(player, CircleType.SEAL).filter(c -> !c.sealed());
		if (found.isEmpty()) {
			return false;
		}
		MagicCircleBlockEntity circle = found.get();
		CustomSpell custom = spell.custom() ? MagicState.get(player).custom(spell.id()).orElse(null) : null;
		circle.seal(spell, custom, power, player.getName().getString());
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "circle");
		ServerLevel level = (ServerLevel) player.level();
		Vec3 center = center(circle);
		Fx.shockwave(level, center.add(0, 0.1, 0), CircleType.RADIUS, CircleType.SEAL.color(), 16);
		level.playSound(null, circle.getBlockPos(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.8f, 1.2f);
		player.sendOverlayMessage(Component.translatable("circle.mushoku.sealed", spell.displayName())
				.withStyle(ChatFormatting.LIGHT_PURPLE));
		return true;
	}

	/** On touche un cercle : le sort scellé part, ou l'on apprend ce que fait le cercle. */
	public static void touch(ServerPlayer player, MagicCircleBlockEntity circle) {
		switch (circle.type()) {
			case SEAL -> {
				Optional<Spell> spell = circle.spell();
				if (spell.isEmpty()) {
					player.sendOverlayMessage(Component.translatable("circle.mushoku.seal_empty"));
					return;
				}
				float power = circle.power();
				circle.unseal();
				// Le sort part de celui qui touche le cercle, dans la direction où il regarde, sans lui coûter de mana.
				Casting.release(player, spell.get(), power);
				player.level().playSound(null, circle.getBlockPos(), SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 0.8f, 1.4f);
			}
			case TELEPORT -> player.sendOverlayMessage(circle.link().isPresent()
					? Component.translatable("circle.mushoku.teleport_ready")
					: Component.translatable("circle.mushoku.teleport_unlinked"));
			case AMPLIFICATION -> player.sendOverlayMessage(Component.translatable("circle.mushoku.amplification"));
		}
	}

	// ---- Téléportation ----------------------------------------------------------------------------

	/**
	 * La craie relie deux cercles de téléportation : le premier cercle touché s'inscrit dans la craie, le
	 * second se lie à lui (et lui à ce second). Les cercles peuvent être dans deux mondes différents.
	 */
	public static void link(ServerPlayer player, ItemStack chalk, MagicCircleBlockEntity circle) {
		// Les cercles d'un donjon sont tracés une fois pour toutes : la craie n'y change rien.
		if (com.ajustor.mushoku.dungeon.Dungeons.isDungeon(circle.getLevel()) && !player.isCreative()) {
			player.sendOverlayMessage(Component.translatable("dungeon.mushoku.sealed_circle").withStyle(ChatFormatting.GRAY));
			return;
		}
		GlobalPos here = GlobalPos.of(circle.getLevel().dimension(), circle.getBlockPos());
		GlobalPos first = chalk.get(MkComponents.CIRCLE_LINK);
		if (first == null || first.equals(here)) {
			chalk.set(MkComponents.CIRCLE_LINK, here);
			player.sendOverlayMessage(Component.translatable("circle.mushoku.link_first"));
			return;
		}
		chalk.remove(MkComponents.CIRCLE_LINK);
		MagicCircleBlockEntity other = at(player.level().getServer(), first);
		if (other == null || other.type() != CircleType.TELEPORT) {
			player.sendOverlayMessage(Component.translatable("circle.mushoku.link_lost").withStyle(ChatFormatting.RED));
			return;
		}
		// Un cercle ne garde qu'un jumeau : les anciens liens sont défaits.
		circle.link().ifPresent(old -> unlinkPartner((ServerLevel) circle.getLevel(), old));
		other.link().ifPresent(old -> unlinkPartner((ServerLevel) other.getLevel(), old));
		circle.link(first);
		other.link(here);
		ServerLevel level = (ServerLevel) circle.getLevel();
		Fx.shockwave(level, center(circle).add(0, 0.1, 0), CircleType.RADIUS, CircleType.TELEPORT.color(), 16);
		level.playSound(null, circle.getBlockPos(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1f, 1f);
		player.sendOverlayMessage(Component.translatable("circle.mushoku.linked").withStyle(ChatFormatting.AQUA));
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "circle");
		if (!chalk.isEmpty() && !player.isCreative()) {
			chalk.shrink(1);
		}
	}

	/** Lie deux cercles de téléportation l'un à l'autre (les donjons tracent ainsi leurs passages). */
	public static void pair(ServerLevel levelA, net.minecraft.core.BlockPos a, ServerLevel levelB, net.minecraft.core.BlockPos b) {
		if (levelA.getBlockEntity(a) instanceof MagicCircleBlockEntity ca && levelB.getBlockEntity(b) instanceof MagicCircleBlockEntity cb) {
			ca.link(GlobalPos.of(levelB.dimension(), b));
			cb.link(GlobalPos.of(levelA.dimension(), a));
		}
	}

	/** Un cercle qui mène à un autre sans que l'autre y ramène : les pièges des donjons. */
	public static void oneWay(ServerLevel level, net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to) {
		if (level.getBlockEntity(from) instanceof MagicCircleBlockEntity c) {
			c.linkOneWay(GlobalPos.of(level.dimension(), to));
		}
	}

	/** Le cercle à cette position, s'il existe encore (le tronçon est chargé au besoin). */
	private static MagicCircleBlockEntity at(net.minecraft.server.MinecraftServer server, GlobalPos pos) {
		ServerLevel level = server.getLevel(pos.dimension());
		if (level == null) {
			return null;
		}
		return level.getBlockEntity(pos.pos()) instanceof MagicCircleBlockEntity circle ? circle : null;
	}

	static void unlinkPartner(ServerLevel from, GlobalPos partner) {
		MagicCircleBlockEntity other = at(from.getServer(), partner);
		if (other != null) {
			other.link(null);
		}
	}

	private static Vec3 center(MagicCircleBlockEntity circle) {
		return Vec3.atBottomCenterOf(circle.getBlockPos());
	}

	/**
	 * Chaque tick, un cercle de téléportation compte le temps que chaque joueur passe en son centre ; au
	 * bout de deux secondes, il l'envoie à son jumeau. À l'arrivée, il faut sortir du cercle avant de pouvoir
	 * repartir.
	 */
	static void teleportTick(ServerLevel level, MagicCircleBlockEntity circle) {
		Vec3 center = center(circle);
		AABB zone = new AABB(center, center).inflate(1.2, 0, 1.2).expandTowards(0, 2, 0).move(0, -0.5, 0);
		Set<UUID> inside = new HashSet<>();
		for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, zone, p -> p.isAlive() && !p.isSpectator())) {
			UUID id = player.getUUID();
			inside.add(id);
			if (circle.arrived.contains(id) || circle.link().isEmpty()) {
				continue;
			}
			int t = circle.standing.merge(id, 1, Integer::sum);
			if (t == 1) {
				level.playSound(null, circle.getBlockPos(), SoundEvents.PORTAL_TRIGGER, SoundSource.BLOCKS, 0.4f, 1.6f);
			}
			if (t % 10 == 0) {
				Fx.helix(level, player, CircleType.TELEPORT.color(), 12);
			}
			if (t >= TELEPORT_TICKS) {
				circle.standing.remove(id);
				teleport(level, circle, player);
			}
		}
		circle.standing.keySet().retainAll(inside);
		circle.arrived.retainAll(inside);
	}

	private static void teleport(ServerLevel level, MagicCircleBlockEntity circle, ServerPlayer player) {
		GlobalPos target = circle.link().orElseThrow();
		MagicCircleBlockEntity other = at(level.getServer(), target);
		if (other == null || other.type() != CircleType.TELEPORT || !circle.oneWay()
				&& !other.link().map(l -> l.pos().equals(circle.getBlockPos()) && l.dimension() == level.dimension()).orElse(false)) {
			circle.link(null);
			player.sendOverlayMessage(Component.translatable("circle.mushoku.link_lost").withStyle(ChatFormatting.RED));
			return;
		}
		ServerLevel to = (ServerLevel) other.getLevel();
		Vec3 arrival = center(other).add(0, 0.1, 0);
		other.arrived.add(player.getUUID());
		Fx.shockwave(level, center(circle).add(0, 0.2, 0), CircleType.RADIUS, CircleType.TELEPORT.color(), 14);
		level.playSound(null, circle.getBlockPos(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1f, 0.8f);
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "teleport");
		if (circle.oneWay()) {
			player.sendOverlayMessage(Component.translatable("dungeon.mushoku.trap").withStyle(ChatFormatting.RED));
		}
		player.teleport(new TeleportTransition(to, arrival, Vec3.ZERO, player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
		Fx.shockwave(to, arrival.add(0, 0.1, 0), CircleType.RADIUS, CircleType.TELEPORT.color(), 14);
		to.playSound(null, other.getBlockPos(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1f, 1.1f);
	}
}
