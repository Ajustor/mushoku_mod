package com.ajustor.mushoku.dungeon;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.circle.MagicCircles;
import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.registry.MkBeasts;
import com.ajustor.mushoku.registry.MkBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Bâtit un {@link DungeonLayout} dans une dimension vide. Chaque salle est une grande chambre close de pierre
 * des abîmes, seule dans le vide, loin des autres : on n'en sort que par ses cercles. Chacune a son
 * ambiance, tirée au hasard (ruinée, envahie de mousse, hérissée de cristaux, inondée) ; l'antre du gardien
 * est la plus vaste, inondée et cristalline comme celui de l'hydre de manatite du labyrinthe de
 * téléportation.
 */
public final class DungeonBuilder {
	/** L'écart entre deux salles, en blocs : assez pour qu'on ne les voie pas l'une de l'autre. */
	public static final int SPACING = 96;
	public static final int FLOOR_Y = 64;

	/** Le trésor d'une salle, selon le rang du donjon. */
	public static ResourceKey<LootTable> treasureLoot(DungeonRank rank) {
		return ResourceKey.create(Registries.LOOT_TABLE, Mushoku.id("chests/dungeon_treasure_" + rank.id()));
	}

	/** Le trésor du gardien, selon le rang du donjon. */
	public static ResourceKey<LootTable> guardianLoot(DungeonRank rank) {
		return ResourceKey.create(Registries.LOOT_TABLE, Mushoku.id("chests/dungeon_guardian_" + rank.id()));
	}

	private static final net.minecraft.resources.Identifier RANK_BONUS = Mushoku.id("dungeon_rank");

	/** L'ambiance d'une salle. */
	enum Mood {
		RUINED, OVERGROWN, CRYSTAL, FLOODED
	}

	private DungeonBuilder() {
	}

	/** La demi-largeur de la salle, murs compris : l'antre du gardien est la plus vaste, la salle au trésor la plus petite. */
	public static int half(DungeonLayout.Kind kind) {
		return switch (kind) {
			case ENTRANCE -> 11;
			case COMBAT -> 13;
			case TREASURE -> 9;
			case GUARDIAN -> 18;
		};
	}

	private static int height(DungeonLayout.Kind kind) {
		return switch (kind) {
			case ENTRANCE -> 10;
			case COMBAT -> 11;
			case TREASURE -> 9;
			case GUARDIAN -> 15;
		};
	}

	/** Le centre du sol de la salle {@code room}. */
	public static BlockPos origin(int room) {
		return new BlockPos(room * SPACING, FLOOR_Y, 0);
	}

	/** Là où l'on arrive en entrant : dans la salle d'entrée, à deux pas du portail. */
	public static Vec3 arrival() {
		return Vec3.atBottomCenterOf(origin(0).offset(0, 1, 2));
	}

	public static BlockPos exitGate(int room) {
		return origin(room).above();
	}

	/** Le passage du retour, dans la salle d'entrée : on y arrive en marchant vers le nord, vers la pierre du centre. */
	public static final Direction PORTAL_FACING = Direction.NORTH;

	/** Le milieu du bas du passage, dans la salle d'entrée. */
	public static Vec3 portalAnchor() {
		return Vec3.atBottomCenterOf(origin(0).offset(0, 1, 4));
	}

	/** Là où mènent les cercles piégés : un cercle muet, dans un coin de la salle d'entrée. */
	public static BlockPos landing() {
		return origin(0).offset(-5, 1, -5);
	}

	/** Le cercle de la place {@code slot} de la salle {@code room} : au milieu d'un mur, à trois pas de lui. */
	public static BlockPos circle(DungeonLayout layout, int room, int slot) {
		int d = half(layout.rooms().get(room).kind()) - 4;
		int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
		return origin(room).offset(dirs[slot][0] * d, 1, dirs[slot][1] * d);
	}

	/** Bâtit tout le donjon et renvoie l'identifiant du gardien. */
	public static UUID build(ServerLevel level, DungeonLayout layout, RandomSource random) {
		for (DungeonLayout.Room room : layout.rooms()) {
			BlockPos o = origin(room.index());
			int half = half(room.kind());
			// Les salles restent chargées tant que dure l'instance : rien ne s'y perd.
			for (int cx = (o.getX() - half) >> 4; cx <= (o.getX() + half) >> 4; cx++) {
				for (int cz = (o.getZ() - half) >> 4; cz <= (o.getZ() + half) >> 4; cz++) {
					level.setChunkForced(cx, cz, true);
				}
			}
			new Chamber(level, layout, room, random).build();
		}
		for (DungeonLayout.Link link : layout.links()) {
			BlockPos a = circle(layout, link.a(), link.slotA());
			BlockPos b = circle(layout, link.b(), link.slotB());
			level.setBlock(a, MkBlocks.TELEPORT_CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
			level.setBlock(b, MkBlocks.TELEPORT_CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
			MagicCircles.pair(level, a, level, b);
		}
		if (!layout.traps().isEmpty()) {
			level.setBlock(landing(), MkBlocks.TELEPORT_CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
		}
		for (DungeonLayout.Trap trap : layout.traps()) {
			BlockPos at = circle(layout, trap.room(), trap.slot());
			level.setBlock(at, MkBlocks.TELEPORT_CIRCLE.defaultBlockState(), Block.UPDATE_ALL);
			MagicCircles.oneWay(level, at, landing());
		}
		DungeonRank rank = layout.rank();
		UUID guardian = null;
		for (DungeonLayout.Room room : layout.rooms()) {
			BlockPos o = origin(room.index());
			int reach = half(room.kind()) - 6;
			switch (room.kind()) {
				case ENTRANCE -> level.setBlock(exitGate(room.index()), MkBlocks.DUNGEON_GATE.defaultBlockState(), Block.UPDATE_ALL);
				case TREASURE -> chest(level, o.above(2), treasureLoot(rank), random);
				case COMBAT -> {
					int count = 2 + rank.ordinal() + random.nextInt(2) + Math.min(room.depth(), 2);
					for (int k = 0, tries = 0; k < count && tries < 40; tries++) {
						BlockPos at = o.offset(random.nextInt(2 * reach + 1) - reach, 1, random.nextInt(2 * reach + 1) - reach);
						if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir()
								&& level.getBlockState(at.below()).isSolid()) {
							spawn(level, rank.pack()[random.nextInt(rank.pack().length)], at, rank.strength());
							k++;
						}
					}
				}
				case GUARDIAN -> {
					// Le gardien est plus fort que les bêtes de son rang.
					Entity boss = spawn(level, rank.guardian(), o.above(), rank.strength() * (rank.guardian() == Beast.MANATITE_HYDRA ? 1f : 2f));
					guardian = boss == null ? null : boss.getUUID();
				}
			}
		}
		return guardian;
	}

	static void chest(ServerLevel level, BlockPos pos, ResourceKey<LootTable> loot, RandomSource random) {
		level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
		if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest) {
			chest.setLootTable(loot);
			chest.setLootTableSeed(random.nextLong());
		}
	}

	private static Entity spawn(ServerLevel level, Beast beast, BlockPos pos, float strength) {
		// En paisible, le jeu refuse de créer les monstres : la salle reste vide.
		Entity e = MkBeasts.type(beast).create(level, EntitySpawnReason.STRUCTURE);
		if (e instanceof Mob mob) {
			mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
			mob.setPersistenceRequired();
			if (strength > 1) {
				var health = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
				if (health != null) {
					health.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(RANK_BONUS, strength - 1,
							net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
				}
				var attack = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
				if (attack != null) {
					attack.addPermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(RANK_BONUS, (strength - 1) / 2,
							net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
				}
				mob.setHealth(mob.getMaxHealth());
			}
			level.addFreshEntityWithPassengers(mob);
			return mob;
		}
		return null;
	}

	// ---- Une salle ----------------------------------------------------------------------------------

	private static final class Chamber {
		private final ServerLevel level;
		private final DungeonLayout layout;
		private final DungeonLayout.Room room;
		private final RandomSource random;
		private final BlockPos o;
		private final int half;
		private final int height;
		private final Set<Mood> moods = new HashSet<>();
		/** Les colonnes (dx, dz) laissées libres : le centre, l'arrivée et les abords des cercles. */
		private final Set<Long> kept = new HashSet<>();

		Chamber(ServerLevel level, DungeonLayout layout, DungeonLayout.Room room, RandomSource random) {
			this.level = level;
			this.layout = layout;
			this.room = room;
			this.random = random;
			this.o = origin(room.index());
			this.half = half(room.kind());
			this.height = height(room.kind());
			Mood[] all = Mood.values();
			if (room.kind() == DungeonLayout.Kind.GUARDIAN) {
				// L'antre ressemble à son gardien : l'hydre dans l'eau et les cristaux, le tréant sous la mousse,
				// l'ogre parmi les ruines.
				moods.add(Mood.RUINED);
				switch (layout.rank().guardian()) {
					case MANATITE_HYDRA -> {
						moods.add(Mood.FLOODED);
						moods.add(Mood.CRYSTAL);
					}
					case TREANT -> moods.add(Mood.OVERGROWN);
					default -> {
					}
				}
			} else {
				moods.add(all[random.nextInt(all.length)]);
				// Une fois sur trois, une seconde ambiance s'y mêle.
				if (random.nextInt(3) == 0) {
					moods.add(all[random.nextInt(all.length)]);
				}
			}
			int center = room.kind() == DungeonLayout.Kind.GUARDIAN ? 5 : 3;
			keep(0, 0, center);
			for (int slot = 0; slot < DungeonLayout.SLOTS; slot++) {
				BlockPos c = circle(layout, room.index(), slot);
				keep(c.getX() - o.getX(), c.getZ() - o.getZ(), 2);
			}
			if (room.kind() == DungeonLayout.Kind.ENTRANCE) {
				BlockPos l = landing();
				keep(l.getX() - o.getX(), l.getZ() - o.getZ(), 2);
				// Le passage du retour, et la vue qu'on a de lui.
				keep(-2, 4, 2);
				keep(2, 4, 2);
				keep(0, 6, 2);
			}
		}

		private void keep(int cx, int cz, int r) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					kept.add(key(cx + dx, cz + dz));
				}
			}
		}

		private static long key(int dx, int dz) {
			return ((long) dx << 32) ^ (dz & 0xffffffffL);
		}

		private boolean free(int dx, int dz) {
			return !kept.contains(key(dx, dz));
		}

		private void set(int dx, int dy, int dz, BlockState state) {
			level.setBlock(o.offset(dx, dy, dz), state, Block.UPDATE_CLIENTS);
		}

		private BlockState get(int dx, int dy, int dz) {
			return level.getBlockState(o.offset(dx, dy, dz));
		}

		private boolean air(int dx, int dy, int dz) {
			return get(dx, dy, dz).isAir();
		}

		void build() {
			shell();
			pillars();
			daises();
			kindDecor();
			if (moods.contains(Mood.FLOODED)) {
				flooded();
			}
			if (moods.contains(Mood.CRYSTAL)) {
				crystal();
			}
			if (moods.contains(Mood.OVERGROWN)) {
				overgrown();
			}
			if (moods.contains(Mood.RUINED)) {
				ruined();
			}
			lights();
		}

		// -- La coque : sol, murs, voûte.

		private void shell() {
			BlockState[] floor = {Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.DEEPSLATE_TILES.defaultBlockState(),
					Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState()};
			float cracked = moods.contains(Mood.RUINED) ? 0.35f : 0.15f;
			for (int dx = -half; dx <= half; dx++) {
				for (int dz = -half; dz <= half; dz++) {
					int edge = Math.max(Math.abs(dx), Math.abs(dz));
					set(dx, -1, dz, Blocks.DEEPSLATE_TILES.defaultBlockState());
					// Un dallage en couronnes autour du centre.
					int ring = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
					BlockState f = ring % 5 == 0 && ring > 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
							: floor[random.nextInt(floor.length)];
					set(dx, 0, dz, f);
					for (int dy = 1; dy < height; dy++) {
						if (edge == half) {
							boolean band = dy == 1 || dy == height - 3;
							set(dx, dy, dz, band ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
									: random.nextFloat() < cracked ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState()
									: Blocks.DEEPSLATE_BRICKS.defaultBlockState());
						} else {
							set(dx, dy, dz, Blocks.AIR.defaultBlockState());
						}
					}
					// La voûte : elle descend en gradins le long des murs.
					set(dx, height, dz, Blocks.DEEPSLATE_TILES.defaultBlockState());
					if (edge == half - 1) {
						set(dx, height - 1, dz, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
					} else if (edge == half - 2) {
						set(dx, height - 1, dz, Blocks.DEEPSLATE_BRICK_SLAB.defaultBlockState()
								.setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
					}
				}
			}
		}

		// -- Les piliers contre les murs, tous les quatre blocs.

		private void pillars() {
			int in = half - 1;
			for (int t = -in + 1; t <= in - 1; t += 4) {
				pillar(t, -in, Direction.SOUTH);
				pillar(t, in, Direction.NORTH);
				pillar(-in, t, Direction.EAST);
				pillar(in, t, Direction.WEST);
			}
			for (int sx : new int[] {-in, in}) {
				for (int sz : new int[] {-in, in}) {
					pillar(sx, sz, null);
				}
			}
		}

		private void pillar(int dx, int dz, Direction facing) {
			if (!free(dx, dz)) {
				return;
			}
			for (int dy = 1; dy < height - 1; dy++) {
				set(dx, dy, dz, dy == 1 ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
			}
			if (facing != null) {
				// Un corbeau sous la voûte, et parfois une bougie à mi-hauteur.
				int fx = dx + facing.getStepX(), fz = dz + facing.getStepZ();
				if (free(fx, fz)) {
					set(fx, height - 2, fz, Blocks.DEEPSLATE_BRICK_STAIRS.defaultBlockState()
							.setValue(StairBlock.FACING, facing.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
					if (random.nextInt(3) == 0) {
						set(fx, 1, fz, Blocks.SOUL_CAMPFIRE.defaultBlockState());
					}
				}
			}
		}

		// -- Les estrades des cercles : un dallage de pierre noire et quatre lanternes.

		private void daises() {
			for (int slot = 0; slot < DungeonLayout.SLOTS; slot++) {
				BlockPos c = circle(layout, room.index(), slot);
				int cx = c.getX() - o.getX(), cz = c.getZ() - o.getZ();
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						set(cx + dx, 0, cz + dz, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
					}
				}
				for (int sx : new int[] {-2, 2}) {
					for (int sz : new int[] {-2, 2}) {
						set(cx + sx, 0, cz + sz, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState());
						set(cx + sx, 1, cz + sz, Blocks.SOUL_LANTERN.defaultBlockState());
					}
				}
			}
		}

		// -- Ce qui fait chaque salle.

		private void kindDecor() {
			switch (room.kind()) {
				case ENTRANCE -> {
					// Le grand cercle gravé au sol, de prismarine sombre, et ses quatre feux.
					for (int dx = -5; dx <= 5; dx++) {
						for (int dz = -5; dz <= 5; dz++) {
							double r = Math.sqrt(dx * dx + dz * dz);
							if (Math.abs(r - 4.5) < 0.55 || Math.abs(r - 2.5) < 0.5) {
								set(dx, 0, dz, Blocks.DARK_PRISMARINE.defaultBlockState());
							}
						}
					}
					for (Direction d : Direction.Plane.HORIZONTAL) {
						set(d.getStepX() * 4, 0, d.getStepZ() * 4, Blocks.SEA_LANTERN.defaultBlockState());
					}
				}
				case TREASURE -> {
					// Un piédestal, des bougies, de l'or répandu et des jarres.
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							set(dx, 1, dz, dx == 0 && dz == 0 ? Blocks.CHISELED_DEEPSLATE.defaultBlockState()
									: Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState());
						}
					}
					for (int k = 0; k < 10; k++) {
						int dx = random.nextInt(2 * half - 5) - half + 3, dz = random.nextInt(2 * half - 5) - half + 3;
						if (free(dx, dz) && air(dx, 1, dz)) {
							set(dx, 1, dz, switch (random.nextInt(4)) {
								case 0 -> Blocks.DECORATED_POT.defaultBlockState();
								case 1 -> Blocks.RAW_GOLD_BLOCK.defaultBlockState();
								default -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + random.nextInt(4))
										.setValue(CandleBlock.LIT, true);
							});
						}
					}
					for (int sx : new int[] {-2, 2}) {
						for (int sz : new int[] {-2, 2}) {
							set(sx, 1, sz, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
						}
					}
				}
				case COMBAT -> {
					// Des colonnes brisées où se mettre à couvert.
					for (int k = 0; k < 3 + random.nextInt(3); k++) {
						int dx = random.nextInt(2 * half - 9) - half + 5, dz = random.nextInt(2 * half - 9) - half + 5;
						if (!free(dx, dz)) {
							continue;
						}
						int h = 1 + random.nextInt(height - 3);
						for (int dy = 1; dy <= h; dy++) {
							set(dx, dy, dz, dy == h ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState()
									: Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
						}
						set(dx + 1, 1, dz, Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState());
					}
				}
				case GUARDIAN -> {
					// L'île du gardien, et les os de ceux qui l'ont affronté.
					for (int dx = -5; dx <= 5; dx++) {
						for (int dz = -5; dz <= 5; dz++) {
							if (dx * dx + dz * dz <= 25) {
								set(dx, 0, dz, Blocks.SMOOTH_BASALT.defaultBlockState());
							}
						}
					}
					for (int k = 0; k < 14; k++) {
						int dx = random.nextInt(2 * half - 5) - half + 3, dz = random.nextInt(2 * half - 5) - half + 3;
						if (free(dx, dz) && air(dx, 1, dz)) {
							set(dx, 1, dz, random.nextInt(3) == 0
									? Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, random.nextInt(16))
									: Blocks.BONE_BLOCK.defaultBlockState());
						}
					}
				}
			}
		}

		// -- Les ambiances.

		/** Des bassins d'eau dormante sous des stalactites qui gouttent. */
		private void flooded() {
			int pools = 3 + random.nextInt(3) + (room.kind() == DungeonLayout.Kind.GUARDIAN ? 4 : 0);
			for (int p = 0; p < pools; p++) {
				int cx = random.nextInt(2 * half - 7) - half + 4, cz = random.nextInt(2 * half - 7) - half + 4;
				int r = 2 + random.nextInt(2);
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						int x = cx + dx, z = cz + dz;
						if (dx * dx + dz * dz <= r * r && Math.max(Math.abs(x), Math.abs(z)) < half - 2 && free(x, z) && air(x, 1, z)) {
							set(x, 0, z, Blocks.WATER.defaultBlockState());
						}
					}
				}
				stalactite(cx, cz, 1 + random.nextInt(3));
			}
		}

		private void stalactite(int dx, int dz, int length) {
			set(dx, height, dz, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
			for (int i = 0; i < length; i++) {
				int dy = height - 1 - i;
				if (!air(dx, dy, dz)) {
					return;
				}
				SpeleothemThickness thickness = i == length - 1 ? SpeleothemThickness.TIP
						: i == length - 2 ? SpeleothemThickness.FRUSTUM : i == 0 ? SpeleothemThickness.BASE : SpeleothemThickness.MIDDLE;
				set(dx, dy, dz, Blocks.POINTED_DRIPSTONE.defaultBlockState()
						.setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
						.setValue(PointedDripstoneBlock.THICKNESS, thickness));
			}
		}

		/** Des cristaux qui percent le sol et les murs, comme la manatite. */
		private void crystal() {
			int clusters = 4 + random.nextInt(4);
			for (int k = 0; k < clusters; k++) {
				int cx = random.nextInt(2 * half - 7) - half + 4, cz = random.nextInt(2 * half - 7) - half + 4;
				if (!free(cx, cz) || !air(cx, 1, cz)) {
					continue;
				}
				int h = 1 + random.nextInt(4);
				for (int dy = 1; dy <= h; dy++) {
					set(cx, dy, cz, Blocks.AMETHYST_BLOCK.defaultBlockState());
				}
				set(cx, h + 1, cz, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP));
				for (Direction d : Direction.Plane.HORIZONTAL) {
					int x = cx + d.getStepX(), z = cz + d.getStepZ();
					if (free(x, z) && air(x, 1, z) && random.nextBoolean()) {
						set(x, 0, z, Blocks.CALCITE.defaultBlockState());
						set(x, 1, z, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP));
					}
				}
			}
			// Des éclats sur les murs.
			for (int k = 0; k < half * 2; k++) {
				wallBlock((dx, dy, dz, facing) -> {
					set(dx, dy, dz, Blocks.AMETHYST_BLOCK.defaultBlockState());
					int x = dx + facing.getStepX(), z = dz + facing.getStepZ();
					if (air(x, dy, z)) {
						set(x, dy, z, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, facing));
					}
				});
			}
		}

		/** Mousse, racines, lianes lumineuses et fleurs de spores. */
		private void overgrown() {
			for (int k = 0; k < 6; k++) {
				int cx = random.nextInt(2 * half - 3) - half + 2, cz = random.nextInt(2 * half - 3) - half + 2;
				int r = 2 + random.nextInt(3);
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						int x = cx + dx, z = cz + dz;
						if (dx * dx + dz * dz <= r * r && Math.max(Math.abs(x), Math.abs(z)) < half && random.nextFloat() < 0.8f) {
							if (get(x, 0, z).is(Blocks.WATER)) {
								continue;
							}
							set(x, 0, z, Blocks.MOSS_BLOCK.defaultBlockState());
							if (free(x, z) && air(x, 1, z) && random.nextFloat() < 0.4f) {
								set(x, 1, z, Blocks.MOSS_CARPET.defaultBlockState());
							}
						}
					}
				}
			}
			for (int k = 0; k < half * 2; k++) {
				int dx = random.nextInt(2 * half - 3) - half + 2, dz = random.nextInt(2 * half - 3) - half + 2;
				int top = height - 1;
				if (!air(dx, top, dz)) {
					continue;
				}
				switch (random.nextInt(4)) {
					case 0 -> set(dx, top, dz, Blocks.HANGING_ROOTS.defaultBlockState());
					case 1 -> set(dx, top, dz, Blocks.SPORE_BLOSSOM.defaultBlockState());
					default -> {
						int length = 2 + random.nextInt(4);
						for (int i = 0; i < length && air(dx, top - i, dz) && top - i > 2; i++) {
							boolean end = i == length - 1;
							set(dx, top - i, dz, (end ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState()
									.setValue(CaveVines.BERRIES, random.nextInt(3) == 0));
						}
					}
				}
			}
			for (int k = 0; k < half * 3; k++) {
				wallBlock((dx, dy, dz, facing) -> {
					int x = dx + facing.getStepX(), z = dz + facing.getStepZ();
					if (air(x, dy, z)) {
						set(x, dy, z, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(facing.getOpposite()), true));
					}
				});
			}
		}

		/** Gravats, toiles d'araignée, ossements : une salle que le temps a rongée. */
		private void ruined() {
			for (int k = 0; k < half * 3; k++) {
				int dx = random.nextInt(2 * half - 1) - half + 1, dz = random.nextInt(2 * half - 1) - half + 1;
				if (free(dx, dz) && air(dx, 1, dz) && !get(dx, 0, dz).is(Blocks.WATER)) {
					set(dx, 1, dz, switch (random.nextInt(5)) {
						case 0 -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
						case 1 -> Blocks.BONE_BLOCK.defaultBlockState();
						default -> Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState();
					});
				}
			}
			// Des toiles dans les angles de la voûte.
			for (int k = 0; k < half * 2; k++) {
				int dx = random.nextInt(2 * half - 1) - half + 1, dz = random.nextInt(2 * half - 1) - half + 1;
				int edge = Math.max(Math.abs(dx), Math.abs(dz));
				int dy = edge >= half - 3 ? height - 2 : height - 1;
				if (air(dx, dy, dz)) {
					set(dx, dy, dz, Blocks.COBWEB.defaultBlockState());
				}
			}
		}

		// -- La lumière : des lanternes d'âme pendues à des chaînes.

		private void lights() {
			int step = 6;
			for (int dx = -half + 4; dx <= half - 4; dx += step) {
				for (int dz = -half + 4; dz <= half - 4; dz += step) {
					int jx = dx + random.nextInt(3) - 1, jz = dz + random.nextInt(3) - 1;
					int chain = 1 + random.nextInt(3);
					int dy = height - 1;
					if (!air(jx, dy, jz)) {
						continue;
					}
					for (int i = 0; i < chain && air(jx, dy, jz); i++, dy--) {
						set(jx, dy, jz, Blocks.IRON_CHAIN.defaultBlockState());
					}
					if (air(jx, dy, jz)) {
						set(jx, dy, jz, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
					}
				}
			}
		}

		/** Une pierre du mur, au hasard, et la direction qui regarde vers l'intérieur. */
		private void wallBlock(WallAction action) {
			int side = random.nextInt(4);
			int t = random.nextInt(2 * half - 3) - half + 2;
			int dy = 2 + random.nextInt(Math.max(1, height - 4));
			switch (side) {
				case 0 -> action.at(t, dy, -half, Direction.SOUTH);
				case 1 -> action.at(t, dy, half, Direction.NORTH);
				case 2 -> action.at(-half, dy, t, Direction.EAST);
				default -> action.at(half, dy, t, Direction.WEST);
			}
		}

		@FunctionalInterface
		private interface WallAction {
			void at(int dx, int dy, int dz, Direction facing);
		}
	}
}
