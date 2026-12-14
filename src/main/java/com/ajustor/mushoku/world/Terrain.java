package com.ajustor.mushoku.world;

import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.SpellVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import java.util.List;
import java.util.ArrayList;

/**
 * Ce que la magie de feu et de terre fait au paysage : la pierre et le feu creusent des cratères, le
 * feu calcine et embrase ce qui l'entoure, la terre laisse des gravats. Les dégâts restent : comme
 * une explosion, sans rien lâcher. Les blocs très durs (obsidienne et au-delà), ceux qui contiennent
 * quelque chose (coffres, fours…) et les zones protégées ne sont pas touchés.
 */
public final class Terrain {
	/** Une limite de sécurité, pour que le serveur tienne : bien au-delà de ce qu'un mage met d'habitude. */
	private static final double MAX_RADIUS = 32;
	/** La dureté de l'obsidienne : rien de plus dur ne cède. */
	private static final float MAX_HARDNESS = 50;

	private Terrain() {
	}

	/**
	 * Un cratère de rayon {@code radius} centré sur {@code center}, creusé par la magie de {@code owner}.
	 * Il s'ouvre depuis le centre, couche après couche, comme une onde qui souffle le sol.
	 */
	/** Les donjons sont inaltérables : aucun sort n'en abîme les murs. */
	public static boolean protectedLevel(ServerLevel level) {
		return com.ajustor.mushoku.dungeon.Dungeons.isDungeon(level);
	}

	/** Le mage a choisi d'épargner le terrain : ses sorts ne laissent aucun dégât durable. */
	public static boolean spared(Entity owner) {
		return owner instanceof net.minecraft.world.entity.player.Player player
				&& Boolean.TRUE.equals(player.getAttached(com.ajustor.mushoku.registry.MkAttachments.SPARE_TERRAIN));
	}

	public static void crater(ServerLevel level, Vec3 center, double radius, Element element, Entity owner) {
		if (element != Element.FIRE && element != Element.EARTH || radius < 0.6 || spared(owner) || protectedLevel(level)) {
			return;
		}
		double r0 = Math.min(MAX_RADIUS, radius);
		RandomSource random = level.getRandom();
		BlockPos origin = BlockPos.containing(center);
		int r = (int) Math.ceil(r0 + 1);
		// Les blocs touchés, rangés par distance au centre : une couche par tick.
		List<List<BlockPos>> shells = new ArrayList<>();
		List<List<BlockPos>> rims = new ArrayList<>();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					// Un cratère un peu aplati, aux bords irréguliers.
					double d = Math.sqrt(dx * dx + dy * dy * 1.6 + dz * dz) + random.nextDouble() * 0.8 - 0.4;
					if (d > r0 + 1.2) {
						continue;
					}
					int shell = Math.max(0, (int) d);
					while (shells.size() <= shell) {
						shells.add(new ArrayList<>());
						rims.add(new ArrayList<>());
					}
					(d <= r0 ? shells : rims).get(shell).add(origin.offset(dx, dy, dz));
				}
			}
		}
		// Couche après couche depuis le centre, avec un budget de blocs par tick : un énorme cratère
		// s'ouvre en quelques secondes sans figer le serveur.
		List<BlockPos> order = new ArrayList<>();
		List<Boolean> hole = new ArrayList<>();
		for (int k = 0; k < shells.size(); k++) {
			for (BlockPos pos : shells.get(k)) {
				order.add(pos);
				hole.add(true);
			}
			for (BlockPos pos : rims.get(k)) {
				order.add(pos);
				hole.add(false);
			}
		}
		int budget = 2500;
		int[] next = {0};
		int ticks = order.size() / budget + 2;
		MagicTasks.run(ticks, t -> {
			int end = Math.min(order.size(), next[0] + budget);
			for (int i = next[0]; i < end; i++) {
				BlockPos pos = order.get(i);
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || !state.getFluidState().isEmpty() || !breakable(level, pos, state, owner)) {
					continue;
				}
				if (hole.get(i)) {
					// Pas de mise à jour des voisins bloc par bloc : c'est ce qui coûte le plus cher.
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					if (random.nextFloat() < 0.04f) {
						level.sendParticles(SpellVisuals.shard(state), true, true, pos.getX() + 0.5, pos.getY() + 0.5,
								pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.2);
					}
				} else {
					scar(level, pos, state, element, random);
				}
			}
			next[0] = end;
			if (t == ticks - 1 && element == Element.FIRE) {
				ignite(level, origin, r0 + 1.5, random, owner);
			}
		});
	}

	/**
	 * Le tunnel d'un obus perceur, de {@code start} à {@code end} : tout ce qui se trouve à moins de
	 * {@code radius} de sa trajectoire part en poussière. Renvoie le nombre de blocs creusés.
	 */
	public static int sweep(ServerLevel level, Vec3 start, Vec3 end, double radius, Entity owner) {
		Vec3 travel = end.subtract(start);
		double length = travel.length();
		if (length < 1e-6 || spared(owner) || protectedLevel(level)) {
			return 0;
		}
		Vec3 axis = travel.scale(1 / length);
		// La pointe de l'obus mord un peu plus loin que là où il arrive.
		Vec3 tip = end.add(axis.scale(radius));
		int minX = (int) Math.floor(Math.min(start.x, tip.x) - radius), maxX = (int) Math.floor(Math.max(start.x, tip.x) + radius);
		int minY = (int) Math.floor(Math.min(start.y, tip.y) - radius), maxY = (int) Math.floor(Math.max(start.y, tip.y) + radius);
		int minZ = (int) Math.floor(Math.min(start.z, tip.z) - radius), maxZ = (int) Math.floor(Math.max(start.z, tip.z) + radius);
		double span = length + radius;
		int dug = 0;
		RandomSource random = level.getRandom();
		for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
			Vec3 c = Vec3.atCenterOf(pos);
			Vec3 rel = c.subtract(start);
			double along = Mth.clamp(rel.dot(axis), 0, span);
			// Vers la pointe, le tunnel se resserre : un cône, comme une mèche.
			double r = radius * Math.min(1, (span - along) / radius + 0.35);
			if (rel.subtract(axis.scale(along)).lengthSqr() > r * r) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !state.getFluidState().isEmpty() || !level.isLoaded(pos) || !breakable(level, pos, state, owner)) {
				continue;
			}
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			if (dug++ < 6 || random.nextFloat() < 0.1f) {
				level.sendParticles(SpellVisuals.shard(state), true, true, c.x, c.y, c.z, 3, 0.3, 0.3, 0.3, 0.25);
			}
		}
		return dug;
	}

	/** Un bloc léché par les flammes : il se calcine, et le feu prend sur la face touchée. */
	public static void scorch(ServerLevel level, BlockPos pos, Direction face, Entity owner) {
		if (spared(owner) || protectedLevel(level)) {
			return;
		}
		BlockState state = level.getBlockState(pos);
		RandomSource random = level.getRandom();
		if (!state.isAir() && state.getFluidState().isEmpty() && breakable(level, pos, state, owner) && random.nextFloat() < 0.5f) {
			scar(level, pos, state, Element.FIRE, random);
		}
		BlockPos above = pos.relative(face);
		if (level.getBlockState(above).isAir() && allowed(level, above, owner) && random.nextFloat() < 0.6f) {
			level.setBlock(above, BaseFireBlock.getState(level, above), Block.UPDATE_ALL);
		}
	}

	/** Le bord du cratère : calciné par le feu, retourné par la terre. */
	private static void scar(ServerLevel level, BlockPos pos, BlockState state, Element element, RandomSource random) {
		if (random.nextFloat() > 0.6f) {
			return;
		}
		BlockState into = null;
		if (element == Element.FIRE) {
			if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)) {
				into = Blocks.COAL_BLOCK.defaultBlockState();
			} else if (state.is(BlockTags.LEAVES)) {
				into = Blocks.AIR.defaultBlockState();
			} else if (state.is(BlockTags.SAND)) {
				into = Blocks.STAINED_GLASS.black().defaultBlockState();
			} else if (state.is(BlockTags.SUBSTRATE_OVERWORLD)) {
				into = random.nextFloat() < 0.3f ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
			} else if (state.is(BlockTags.BASE_STONE_OVERWORLD)) {
				into = random.nextFloat() < 0.25f ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
			}
		} else if (state.is(BlockTags.SUBSTRATE_OVERWORLD)) {
			into = random.nextFloat() < 0.5f ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.ROOTED_DIRT.defaultBlockState();
		} else if (state.is(BlockTags.BASE_STONE_OVERWORLD)) {
			into = random.nextFloat() < 0.5f ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
		}
		if (into != null) {
			level.setBlock(pos, into, Block.UPDATE_ALL);
		}
	}

	/** Des flammes prennent un peu partout autour de l'impact. */
	private static void ignite(ServerLevel level, BlockPos origin, double radius, RandomSource random, Entity owner) {
		int r = (int) Math.ceil(radius);
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > radius * radius || random.nextFloat() > 0.35f) {
					continue;
				}
				for (int dy = r; dy >= -r; dy--) {
					BlockPos pos = origin.offset(dx, dy, dz);
					if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
						if (allowed(level, pos, owner)) {
							level.setBlock(pos, BaseFireBlock.getState(level, pos), Block.UPDATE_ALL);
						}
						break;
					}
				}
			}
		}
	}

	private static boolean breakable(ServerLevel level, BlockPos pos, BlockState state, Entity owner) {
		float hardness = state.getDestroySpeed(level, pos);
		return hardness >= 0 && hardness < MAX_HARDNESS && !state.hasBlockEntity() && allowed(level, pos, owner);
	}

	private static boolean allowed(ServerLevel level, BlockPos pos, Entity owner) {
		return owner == null || level.mayInteract(owner, pos);
	}
}
