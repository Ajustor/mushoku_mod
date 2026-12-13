package com.ajustor.mushoku.dungeon;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.registry.MkBlocks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import xyz.nucleoid.fantasy.Fantasy;
import xyz.nucleoid.fantasy.RuntimeLevelConfig;
import xyz.nucleoid.fantasy.RuntimeLevelHandle;
import xyz.nucleoid.fantasy.util.VoidChunkGenerator;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les donjons : chaque portail ancien ouvre une instance, une dimension créée pour l'occasion et effacée
 * quand tout le monde en est sorti. Le groupe qui entre ensemble la partage ; un autre portail en ouvre une
 * autre. Mourir dans un donjon, c'est en être rejeté, sans rien perdre ; vaincre le gardien fait apparaître
 * la sortie et son trésor.
 */
public final class Dungeons {
	public static final ResourceKey<DimensionType> TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, Mushoku.id("dungeon"));
	/** Une instance vide depuis ce temps (en ticks) est effacée, et son passage avec. */
	public static final int EMPTY_TIMEOUT = 5 * 60 * 20;
	/** Le temps qu'un portail met à se recharger après que son donjon s'est refermé. */
	public static final int RECHARGE = 5 * 60 * 20;

	/** Une instance ouverte. */
	public static final class Instance {
		final RuntimeLevelHandle handle;
		final GlobalPos gate;
		final DungeonLayout layout;
		UUID guardian;
		/** Le passage ouvert devant la pierre. */
		UUID portal;
		boolean cleared;
		int empty;

		Instance(RuntimeLevelHandle handle, GlobalPos gate, DungeonLayout layout) {
			this.handle = handle;
			this.gate = gate;
			this.layout = layout;
		}

		public ServerLevel level() {
			return handle.asLevel();
		}

		public DungeonLayout layout() {
			return layout;
		}

		public boolean cleared() {
			return cleared;
		}

		public UUID guardian() {
			return guardian;
		}
	}

	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("mushoku/dungeons");
	private static final Map<ResourceKey<Level>, Instance> INSTANCES = new HashMap<>();
	private static final Map<GlobalPos, ResourceKey<Level>> BY_GATE = new HashMap<>();
	private static final Map<GlobalPos, Long> RECHARGING = new HashMap<>();
	/** Les portails qui se chargent : leur donjon n'est pas encore bâti. */
	private static final java.util.Set<GlobalPos> OPENING = new java.util.HashSet<>();

	private Dungeons() {
	}

	public static boolean isDungeon(Level level) {
		return INSTANCES.containsKey(level.dimension());
	}

	public static Instance instance(Level level) {
		return INSTANCES.get(level.dimension());
	}

	/** L'instance ouverte par ce portail, s'il y en a une. */
	public static Instance instanceOf(GlobalPos gate) {
		ResourceKey<Level> key = BY_GATE.get(gate);
		return key == null ? null : INSTANCES.get(key);
	}

	public static int open() {
		return INSTANCES.size();
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Dungeons::tick);
		// Mourir au donjon : on en est rejeté, affaibli, mais rien n'est perdu (la dimension, elle, s'efface).
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player && isDungeon(player.level())) {
				player.setHealth(Math.max(2f, player.getMaxHealth() * 0.2f));
				player.clearFire();
				player.removeAllEffects();
				player.sendSystemMessage(Component.translatable("dungeon.mushoku.defeated").withStyle(ChatFormatting.RED));
				player.level().getServer().execute(() -> leave(player));
				return false;
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			Instance instance = INSTANCES.get(entity.level().dimension());
			if (instance != null && !instance.cleared && entity.getUUID().equals(instance.guardian)) {
				victory(instance);
			}
		});
		// Les murs du donjon ne se cassent pas : on n'en sort que par les cercles.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !isDungeon(level) || player.isCreative());
		// Celui qui se reconnecte dans un donjon disparu (le serveur s'est arrêté) revient à son portail.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			if (player.getAttached(MkAttachments.DUNGEON_RETURN) != null && !isDungeon(player.level())) {
				server.execute(() -> leave(player));
			}
		});
		// À l'arrêt, Fantasy efface les instances ; ceux qui y étaient reviendront à leur portail en se reconnectant.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			INSTANCES.clear();
			BY_GATE.clear();
			RECHARGING.clear();
			OPENING.clear();
		});
	}

	/** Toucher un portail ancien. */
	public static void use(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		if (isDungeon(level)) {
			// Dans le donjon, la pierre ne ramène plus : on ressort par un passage.
			player.sendOverlayMessage(Component.translatable("dungeon.mushoku.take_portal").withStyle(ChatFormatting.GRAY));
			return;
		}
		GlobalPos gate = GlobalPos.of(level.dimension(), pos);
		if (instanceOf(gate) != null || OPENING.contains(gate)) {
			// Le passage est déjà ouvert (ou s'ouvre) devant la pierre : on y entre en marchant.
			return;
		}
		long now = level.getServer().overworld().getGameTime();
		Long ready = RECHARGING.get(gate);
		if (ready != null && now < ready && !player.isCreative()) {
			player.sendOverlayMessage(Component.translatable("dungeon.mushoku.recharging", (ready - now) / 20 / 60 + 1)
					.withStyle(ChatFormatting.GRAY));
			return;
		}
		DungeonRank rank = DungeonRank.of(level.getBlockState(pos).getOptionalValue(DungeonGateBlock.RANK).orElse(0));
		openPortal(level, gate, rank, player.position(), level.getRandom().nextLong());
	}

	/**
	 * Fait se lever un passage devant la pierre, du côté de {@code from} : une petite boule de magie se
	 * concentre pendant que le donjon se bâtit, puis s'élargit d'un coup.
	 */
	public static DungeonPortalEntity openPortal(ServerLevel level, GlobalPos gate, DungeonRank rank, Vec3 from, long seed) {
		Vec3 stone = Vec3.atBottomCenterOf(gate.pos());
		Direction facing = Direction.getApproximateNearest(stone.x - from.x, 0, stone.z - from.z);
		if (facing.getAxis().isVertical()) {
			facing = Direction.NORTH;
		}
		// Le passage se dresse à un pas et demi de la pierre, face à celui qui l'a touchée ; on le franchit en marchant vers elle.
		Vec3 at = stone.subtract(Vec3.atLowerCornerOf(facing.getUnitVec3i()).scale(1.6));
		DungeonPortalEntity portal = new DungeonPortalEntity(com.ajustor.mushoku.registry.MkEntities.DUNGEON_PORTAL, level);
		portal.snapTo(at.x, at.y, at.z, 0, 0);
		Vec3 dest = DungeonBuilder.portalAnchor();
		Direction destFacing = DungeonBuilder.PORTAL_FACING;
		portal.link(null, dest, facing, destFacing, rank);
		Direction outFacing = facing.getOpposite();
		OPENING.add(gate);
		Instance[] made = new Instance[1];
		DungeonPortalEntity[] back = new DungeonPortalEntity[1];
		portal.charge(() -> {
			OPENING.remove(gate);
			Instance instance = create(level.getServer(), gate, seed, rank);
			made[0] = instance;
			instance.portal = portal.getUUID();
			portal.target(instance.level().dimension());
			// Le passage du retour, dans la salle d'entrée : on le franchit en revenant sur ses pas.
			DungeonPortalEntity ret = new DungeonPortalEntity(com.ajustor.mushoku.registry.MkEntities.DUNGEON_PORTAL, instance.level());
			ret.snapTo(dest.x, dest.y, dest.z, 0, 0);
			ret.link(level.dimension(), at, destFacing.getOpposite(), outFacing, rank);
			ret.open();
			instance.level().addFreshEntity(ret);
			back[0] = ret;
		}, () -> {
			if (made[0] == null) {
				return;
			}
			portal.show(DungeonPortalEntity.captureFor(made[0].level(), dest, destFacing, 2 * DungeonBuilder.half(DungeonLayout.Kind.ENTRANCE), 0x07050C));
			back[0].show(DungeonPortalEntity.captureFor(level, at, outFacing, 18, 0x8CB4FF));
		});
		level.addFreshEntity(portal);
		return portal;
	}

	/** Ouvre une instance neuve pour ce portail, et la bâtit. */
	public static Instance create(MinecraftServer server, GlobalPos gate, long seed, DungeonRank rank) {
		RuntimeLevelConfig config = new RuntimeLevelConfig()
				.setDimensionType(TYPE)
				.setGenerator(new VoidChunkGenerator(server, Biomes.THE_VOID))
				.setSeed(seed)
				.setMirrorOverworldGameRules(true)
				.setMirrorOverworldDifficulty(true);
		RuntimeLevelHandle handle = Fantasy.get(server).openTemporaryLevel(config);
		DungeonLayout layout = DungeonLayout.generate(seed, rank);
		Instance instance = new Instance(handle, gate, layout);
		INSTANCES.put(handle.getRegistryKey(), instance);
		BY_GATE.put(gate, handle.getRegistryKey());
		instance.guardian = DungeonBuilder.build(handle.asLevel(), layout, net.minecraft.util.RandomSource.create(seed));
		LOGGER.info("Donjon ouvert : {} ({} salles)", handle.getRegistryKey().identifier(), layout.rooms().size());
		return instance;
	}

	/** Le joueur vient de franchir le passage d'un portail ancien : le voilà dans le donjon. */
	public static void entered(ServerPlayer player, DungeonPortalEntity portal) {
		Instance instance = INSTANCES.get(player.level().dimension());
		if (instance == null) {
			return;
		}
		if (player.getAttached(MkAttachments.DUNGEON_RETURN) == null) {
			player.setAttached(MkAttachments.DUNGEON_RETURN, instance.gate);
		}
		instance.empty = 0;
		player.sendSystemMessage(Component.translatable("dungeon.mushoku.entered",
				Component.translatable("dungeon.mushoku.rank." + instance.layout.rank().id())).withStyle(ChatFormatting.DARK_AQUA));
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "dungeon");
	}

	/** Le joueur est ressorti par un passage. Un donjon vaincu qu'on laisse vide se referme ; sinon, il attend un temps. */
	public static void leftThroughPortal(ServerPlayer player, Level from) {
		player.removeAttached(MkAttachments.DUNGEON_RETURN);
		Instance instance = INSTANCES.get(from.dimension());
		if (instance != null && instance.cleared && instance.level().players().isEmpty()) {
			close(instance);
		}
	}

	/** Le gardien vaincu, un passage se lève devant la pierre de sa salle : il ramène dehors, près du portail ancien. */
	private static void exitPortal(Instance instance, BlockPos stone) {
		ServerLevel level = instance.level();
		ServerLevel outside = level.getServer().getLevel(instance.gate.dimension());
		if (outside == null) {
			return;
		}
		// On le franchit en marchant vers la pierre (vers le sud) ; dehors, on s'éloigne du portail ancien.
		Direction facing = Direction.SOUTH;
		Vec3 at = Vec3.atBottomCenterOf(stone).subtract(0, 0, 1.6);
		Direction outFacing = Direction.SOUTH;
		Vec3 dest = Vec3.atBottomCenterOf(instance.gate.pos()).add(0, 0, 1.6);
		DungeonPortalEntity portal = new DungeonPortalEntity(com.ajustor.mushoku.registry.MkEntities.DUNGEON_PORTAL, level);
		portal.snapTo(at.x, at.y, at.z, 0, 0);
		portal.link(outside.dimension(), dest, facing, outFacing, instance.layout.rank());
		portal.charge(() -> {
		}, () -> portal.show(DungeonPortalEntity.captureFor(outside, dest, outFacing, 18, 0x8CB4FF)));
		level.addFreshEntity(portal);
	}

	/** Ramène le joueur à son portail ; un donjon qu'on laisse vide se referme. */
	public static void leave(ServerPlayer player) {
		GlobalPos gate = player.getAttached(MkAttachments.DUNGEON_RETURN);
		player.removeAttached(MkAttachments.DUNGEON_RETURN);
		Level from = player.level();
		MinecraftServer server = from.getServer();
		ServerLevel to = gate == null ? null : server.getLevel(gate.dimension());
		if (to == null) {
			// Le monde du portail n'existe plus : au point d'apparition.
			player.teleport(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
		} else {
			Vec3 at = Vec3.atBottomCenterOf(gate.pos().above());
			player.teleport(new TeleportTransition(to, at, Vec3.ZERO, player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
			to.playSound(null, gate.pos(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1f, 1.1f);
		}
		Instance instance = INSTANCES.get(from.dimension());
		if (instance != null && instance.level().players().isEmpty()) {
			close(instance);
		}
	}

	/** Efface l'instance : les joueurs encore dedans sont ramenés à leur portail. */
	public static void close(Instance instance) {
		ResourceKey<Level> key = instance.handle.getRegistryKey();
		if (INSTANCES.remove(key) == null) {
			return;
		}
		BY_GATE.remove(instance.gate);
		for (ServerPlayer player : List.copyOf(instance.level().players())) {
			leave(player);
		}
		MinecraftServer server = instance.level().getServer();
		ServerLevel gateLevel = server.getLevel(instance.gate.dimension());
		if (gateLevel != null && instance.portal != null && gateLevel.getEntity(instance.portal) instanceof DungeonPortalEntity portal) {
			portal.discard();
		}
		RECHARGING.put(instance.gate, server.overworld().getGameTime() + RECHARGE);
		instance.handle.delete();
		LOGGER.info("Donjon refermé : {}", key.identifier());
	}

	private static void victory(Instance instance) {
		instance.cleared = true;
		LOGGER.info("Donjon vaincu : {}", instance.handle.getRegistryKey().identifier());
		ServerLevel level = instance.level();
		int room = instance.layout.guardian().index();
		BlockPos exit = DungeonBuilder.exitGate(room);
		level.setBlock(exit, MkBlocks.DUNGEON_GATE.defaultBlockState(), Block.UPDATE_ALL);
		DungeonBuilder.chest(level, exit.offset(0, 0, 3), DungeonBuilder.guardianLoot(instance.layout.rank()), level.getRandom());
		level.playSound(null, exit, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
		exitPortal(instance, exit);
		for (ServerPlayer player : level.players()) {
			player.sendSystemMessage(Component.translatable("dungeon.mushoku.cleared").withStyle(ChatFormatting.GOLD));
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "dungeon_cleared");
		}
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0 || INSTANCES.isEmpty()) {
			return;
		}
		for (Instance instance : List.copyOf(INSTANCES.values())) {
			// Un gardien absent (en paisible, il n'apparaît même pas) ou disparu sans mourir ouvre aussi la sortie :
			// ses salles restent chargées, il n'a donc pas pu s'éloigner.
			// Le gardien manquant ne compte que si sa salle est chargée : sinon, il n'est pas encore là, pas vaincu.
			BlockPos lair = DungeonBuilder.origin(instance.layout.guardian().index());
			if (!instance.cleared && (instance.guardian == null || instance.level().areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(lair))
					&& instance.level().getEntity(instance.guardian) == null)) {
				victory(instance);
			}
			if (instance.level().players().isEmpty()) {
				instance.empty += 20;
				if (instance.empty >= EMPTY_TIMEOUT) {
					close(instance);
				}
			} else {
				instance.empty = 0;
			}
		}
	}
}
