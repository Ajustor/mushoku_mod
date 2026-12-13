package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.item.SpellBookItem;
import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.world.BlockFx;
import com.ajustor.mushoku.world.MagicTasks;
import com.ajustor.mushoku.world.TemporaryBlocks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que la maîtrise d'une école permet hors des sorts, comme Rudeus le fait sans y penser :
 * <ul>
 * <li>la terre maîtrisée (un sort intermédiaire à 50 de maîtrise) dresse sous le mage un pilier qui le
 * soulève ;</li>
 * <li>le vent maîtrisé (intermédiaire) amortit toute chute ;</li>
 * <li>le vent maîtrisé plus loin (avancé) porte le mage dans les airs, tant que son mana tient : on
 * s'envole d'un double saut, comme en créatif.</li>
 * </ul>
 */
public final class ElementalMovement {
	/** Bits de {@link MkAttachments#MOVEMENT_ARTS} : ce que le joueur a déjà été prévenu de savoir faire. */
	private static final int PILLAR = 1, FEATHER_FALL = 2, FLIGHT = 4;
	/** Le mana que coûte le coussin d'air, par point de dégât de chute évité. */
	public static final float CUSHION_MANA_PER_DAMAGE = 2f;
	/** Vrai pendant que le coussin, à court de mana, laisse passer le reste de la chute. */
	private static final ThreadLocal<Boolean> CUSHIONING = ThreadLocal.withInitial(() -> false);

	/** Toutes les combien de ticks on revoit le vol (droit, coût). */
	private static final int PERIOD = 10;
	/** Mana par seconde de vol ; le double en sprint. */
	public static final float FLIGHT_COST_PER_SECOND = 4f;
	/** Sous ce mana, le vent ne porte plus. */
	public static final float FLIGHT_MIN_MANA = 5f;
	/**
	 * Le vent ne reprend qu'une fois assez de mana revenu (15 % de la réserve, 15 au moins) : sinon le
	 * vol reviendrait et repartirait sans cesse, au rythme du mana qui remonte.
	 */
	public static float flightRegrantMana(MagicData data) {
		return Math.max(15f, data.maxMana() * 0.15f);
	}

	/** Combien de temps tient le pilier avant de s'enfoncer, en ticks. */
	public static final int PILLAR_LIFETIME = 600;
	public static final float PILLAR_BASE_COST = 6f;
	public static final float PILLAR_COST_PER_BLOCK = 2f;
	private static final int PILLAR_COOLDOWN = 20;
	private static final int RISE_INTERVAL = 2;
	private static final int SINK_INTERVAL = 3;
	private static final Map<UUID, Long> LAST_PILLAR = new HashMap<>();

	private ElementalMovement() {
	}

	// ---- Maîtrise -----------------------------------------------------------------------------

	/** Le plus haut rang de l'école où un sort atteint la maîtrise demandée pour apprendre le rang suivant. */
	public static SpellRank masteredRank(MagicData data, Element element) {
		SpellRank best = null;
		for (SpellRank rank : SpellRank.values()) {
			if (data.bestMastery(element, rank) >= SpellBookItem.PREREQUISITE_MASTERY) {
				best = rank;
			}
		}
		return best;
	}

	private static boolean mastered(MagicData data, Element element, SpellRank atLeast) {
		SpellRank rank = masteredRank(data, element);
		return rank != null && rank.atLeast(atLeast);
	}

	public static boolean canRaisePillar(MagicData data) {
		return mastered(data, Element.EARTH, SpellRank.INTERMEDIATE);
	}

	public static boolean canFeatherFall(MagicData data) {
		return mastered(data, Element.WIND, SpellRank.INTERMEDIATE);
	}

	public static boolean canFly(MagicData data) {
		return mastered(data, Element.WIND, SpellRank.ADVANCED);
	}

	/** Hauteur du pilier : plus la terre est maîtrisée, plus il monte haut. */
	public static int pillarHeight(MagicData data) {
		SpellRank rank = masteredRank(data, Element.EARTH);
		if (rank == null) {
			return 4;
		}
		return switch (rank) {
			case BEGINNER, INTERMEDIATE -> 4;
			case ADVANCED -> 6;
			case SAINT -> 8;
			default -> 10;
		};
	}

	/** Le joueur vole-t-il en ce moment porté par le vent (et non par le mode créatif) ? */
	public static boolean windFlying(ServerPlayer player) {
		return Boolean.TRUE.equals(player.getAttached(MkAttachments.WIND_FLIGHT)) && player.getAbilities().flying;
	}

	// ---- Événements ---------------------------------------------------------------------------

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			boolean period = server.getTickCount() % PERIOD == 0;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (period) {
					updateFlight(player);
					announce(player);
				}
				if (windFlying(player) && server.getTickCount() % 2 == 0) {
					flightTrail(player);
				}
			}
		});
		// Le vent amortit la chute : un coussin d'air sous le mage, juste avant le sol. Il coûte du mana, à la
		// mesure de la chute ; s'il en manque, le coussin n'amortit qu'une part et le reste fait mal.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (CUSHIONING.get() || !(entity instanceof ServerPlayer player) || !source.is(DamageTypeTags.IS_FALL)
					|| !canFeatherFall(MagicState.get(player))) {
				return true;
			}
			MagicData data = MagicState.get(player);
			float cost = amount * CUSHION_MANA_PER_DAMAGE;
			float paid = Math.min(cost, data.mana());
			if (paid <= 0) {
				player.sendOverlayMessage(Component.translatable("movement.mushoku.cushion_no_mana").withColor(0xFF8A8A));
				return true;
			}
			MagicState.set(player, data.withMana(data.mana() - paid));
			cushion(player.level(), player.position());
			if (paid >= cost) {
				return false;
			}
			// Pas assez de mana : le coussin cède, le reste de la chute fait mal.
			player.sendOverlayMessage(Component.translatable("movement.mushoku.cushion_no_mana").withColor(0xFF8A8A));
			float left = amount * (1 - paid / cost);
			CUSHIONING.set(true);
			try {
				player.hurtServer(player.level(), source, left);
			} finally {
				CUSHIONING.set(false);
			}
			return false;
		});
	}

	// ---- Vol ----------------------------------------------------------------------------------

	private static void updateFlight(ServerPlayer player) {
		boolean granted = Boolean.TRUE.equals(player.getAttached(MkAttachments.WIND_FLIGHT));
		// Le créatif et le spectateur volent déjà : on n'y touche pas, on oublie seulement notre part.
		if (player.isCreative() || player.isSpectator()) {
			if (granted) {
				player.removeAttached(MkAttachments.WIND_FLIGHT);
			}
			return;
		}
		MagicData data = MagicState.get(player);
		float needed = granted ? FLIGHT_MIN_MANA : flightRegrantMana(data);
		boolean eligible = player.isAlive() && canFly(data) && data.mana() >= needed;
		if (!eligible) {
			if (granted) {
				boolean wasFlying = player.getAbilities().flying;
				revoke(player);
				if (wasFlying) {
					player.sendOverlayMessage(Component.translatable("movement.mushoku.flight_out_of_mana")
							.withStyle(ChatFormatting.GRAY));
				}
			}
			return;
		}
		if (!granted) {
			// Si un autre mod donne déjà le vol, on le laisse faire : ce vol-là n'est pas le nôtre.
			if (player.getAbilities().mayfly) {
				return;
			}
			player.getAbilities().mayfly = true;
			player.onUpdateAbilities();
			player.setAttached(MkAttachments.WIND_FLIGHT, true);
			return;
		}
		if (!player.getAbilities().mayfly) {
			// Quelque chose (une commande, un changement de mode) a retiré le vol : on le rend.
			player.getAbilities().mayfly = true;
			player.onUpdateAbilities();
		}
		if (player.getAbilities().flying) {
			float cost = FLIGHT_COST_PER_SECOND * PERIOD / 20f * (player.isSprinting() ? 2 : 1);
			MagicState.set(player, data.withMana(data.mana() - cost));
		}
	}

	/** Retire le vol que le vent donnait. */
	public static void revoke(ServerPlayer player) {
		player.getAbilities().mayfly = false;
		player.getAbilities().flying = false;
		player.onUpdateAbilities();
		player.removeAttached(MkAttachments.WIND_FLIGHT);
	}

	private static void flightTrail(ServerPlayer player) {
		ServerLevel level = player.level();
		int color = Element.WIND.color() & 0xFFFFFF;
		level.sendParticles(MkParticles.glow(color, 0.18f, 14), true, false, player.getX(), player.getY() - 0.1, player.getZ(),
				3, 0.3, 0.05, 0.3, 0.02);
		if (level.getRandom().nextInt(4) == 0) {
			level.sendParticles(MkParticles.ring(color, 0.6f, 10), true, false, player.getX(), player.getY() - 0.2, player.getZ(),
					1, 0, 0, 0, 0);
		}
		if (player.tickCount % 30 == 0) {
			level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.25f, 1.6f);
		}
	}

	private static void cushion(ServerLevel level, Vec3 at) {
		int color = Element.WIND.color() & 0xFFFFFF;
		level.sendParticles(MkParticles.ring(color, 1.6f, 12), true, true, at.x, at.y + 0.1, at.z, 1, 0, 0, 0, 0);
		level.sendParticles(MkParticles.glow(color, 0.25f, 16), true, true, at.x, at.y + 0.2, at.z, 14, 0.6, 0.05, 0.6, 0.08);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.BREEZE_LAND, SoundSource.PLAYERS, 0.8f, 1.2f);
	}

	// ---- Pilier de terre ----------------------------------------------------------------------

	/** Le joueur demande un pilier sous ses pieds. */
	public static void raisePillar(ServerPlayer player) {
		ServerLevel level = player.level();
		MagicData data = MagicState.get(player);
		if (!player.isCreative() && !canRaisePillar(data)) {
			player.sendOverlayMessage(Component.translatable("movement.mushoku.pillar_locked",
					(int) SpellBookItem.PREREQUISITE_MASTERY).withStyle(ChatFormatting.RED));
			return;
		}
		long now = level.getGameTime();
		Long last = LAST_PILLAR.get(player.getUUID());
		if (last != null && now - last < PILLAR_COOLDOWN) {
			return;
		}
		// Le sol juste sous le mage (il peut être en train de sauter, pas de tomber de haut).
		BlockPos feet = player.blockPosition();
		BlockPos column = null;
		for (int dy = 0; dy <= 3; dy++) {
			BlockPos pos = feet.below(dy);
			if (!level.getBlockState(pos.below()).canBeReplaced() && level.getBlockState(pos).canBeReplaced()) {
				column = pos;
				break;
			}
		}
		if (column == null) {
			player.sendOverlayMessage(Component.translatable("movement.mushoku.pillar_no_ground").withStyle(ChatFormatting.RED));
			return;
		}
		// Il faut de la place pour le pilier, et pour le mage au-dessus (deux blocs).
		int wanted = pillarHeight(data);
		int height = 0;
		while (height < wanted && level.getBlockState(column.above(height + 2)).canBeReplaced()
				&& level.getBlockState(column.above(height)).canBeReplaced()) {
			height++;
		}
		if (height < 1) {
			player.sendOverlayMessage(Component.translatable("movement.mushoku.pillar_no_room").withStyle(ChatFormatting.RED));
			return;
		}
		float cost = PILLAR_BASE_COST + PILLAR_COST_PER_BLOCK * height;
		if (!Mana.has(player, cost)) {
			player.sendOverlayMessage(Component.translatable("cast.mushoku.no_mana").withStyle(ChatFormatting.RED));
			return;
		}
		Mana.spend(player, cost);
		LAST_PILLAR.put(player.getUUID(), now);
		rise(level, player, column.immutable(), height);
	}

	private static void rise(ServerLevel level, ServerPlayer player, BlockPos column, int height) {
		BlockState ground = level.getBlockState(column.below());
		boolean rocky = ground.is(BlockTags.BASE_STONE_OVERWORLD);
		BlockState body = (rocky ? Blocks.STONE : Blocks.PACKED_MUD).defaultBlockState();
		BlockState cap = (rocky ? Blocks.STONE_BRICKS : Blocks.MUD_BRICKS).defaultBlockState();
		Vec3 base = Vec3.atBottomCenterOf(column);
		int sink = height * SINK_INTERVAL;
		int[] built = {0};
		// Le mage se place au centre de la colonne : le pilier le prend sous les pieds.
		player.teleportTo(base.x, Math.max(player.getY(), column.getY()), base.z);
		level.playSound(null, column, SoundEvents.ROOTED_DIRT_PLACE, SoundSource.PLAYERS, 1.4f, 0.5f);
		BlockFx.groundWave(level, base, 2.5, 6, 0.2f);
		MagicTasks.run(height * RISE_INTERVAL + 1, t -> {
			if (t % RISE_INTERVAL != 0 || built[0] >= height) {
				return;
			}
			int row = built[0];
			BlockPos pos = column.above(row);
			// Le mage monte d'un bloc, puis le bloc se pose là où étaient ses pieds.
			boolean riding = player.isAlive() && player.level() == level && Math.abs(player.getX() - base.x) < 0.8
					&& Math.abs(player.getZ() - base.z) < 0.8 && player.getY() < pos.getY() + 1 && player.getY() > pos.getY() - 1.5;
			if (riding) {
				player.teleportTo(player.getX(), pos.getY() + 1, player.getZ());
				player.resetFallDistance();
			}
			BlockState state = row == height - 1 ? cap : body;
			if (!TemporaryBlocks.place(level, pos, state, PILLAR_LIFETIME + sink + 40, true)) {
				built[0] = height + 1;
				return;
			}
			built[0]++;
			level.sendParticles(MkParticles.smoke(0x8A7356, 0.9f, 24), true, true, base.x, column.getY() + 0.2, base.z, 4,
					0.6, 0.1, 0.6, 0.03);
			level.sendParticles(SpellVisuals.shard(state), true, true, base.x, pos.getY() + 0.5, base.z, 6, 0.5, 0.3, 0.5, 0.12);
			level.playSound(null, pos, SoundEvents.GRAVEL_BREAK, SoundSource.PLAYERS, 1.1f, 0.5f + row * 0.05f);
			if (row % 2 == 0) {
				SpellVisuals.shake(level, base, 10, 0.08f);
			}
		});
		// Le pilier s'enfonce doucement, du haut vers le bas : on redescend bloc par bloc, sans se blesser.
		MagicTasks.later(height * RISE_INTERVAL + PILLAR_LIFETIME, () -> {
			level.playSound(null, column, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1.2f, 0.5f);
			MagicTasks.run(sink + 1, t -> {
				if (t % SINK_INTERVAL != 0) {
					return;
				}
				int row = height - 1 - t / SINK_INTERVAL;
				if (row < 0) {
					return;
				}
				BlockPos pos = column.above(row);
				TemporaryBlocks.expireIn(level, pos, 0);
				level.sendParticles(MkParticles.smoke(0x8A7356, 0.7f, 20), true, true, base.x, pos.getY() + 0.5, base.z, 3, 0.4,
						0.2, 0.4, 0.02);
			});
		});
	}

	// ---- Découverte ---------------------------------------------------------------------------

	/** Prévient le joueur, une fois, de ce que sa maîtrise lui permet désormais. */
	private static void announce(ServerPlayer player) {
		MagicData data = MagicState.get(player);
		int known = player.getAttachedOrElse(MkAttachments.MOVEMENT_ARTS, 0);
		int now = known;
		if (canRaisePillar(data) && (known & PILLAR) == 0) {
			player.sendSystemMessage(Component.translatable("movement.mushoku.unlock_pillar",
					Component.keybind("key.mushoku.earth_pillar")).withColor(Element.EARTH.color()));
			now |= PILLAR;
		}
		if (canFeatherFall(data) && (known & FEATHER_FALL) == 0) {
			player.sendSystemMessage(Component.translatable("movement.mushoku.unlock_feather_fall").withColor(Element.WIND.color()));
			now |= FEATHER_FALL;
		}
		if (canFly(data) && (known & FLIGHT) == 0) {
			player.sendSystemMessage(Component.translatable("movement.mushoku.unlock_flight").withColor(Element.WIND.color()));
			now |= FLIGHT;
		}
		if (now != known) {
			player.setAttached(MkAttachments.MOVEMENT_ARTS, now);
		}
	}
}
