package com.ajustor.mushoku.dungeon.portal;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.dungeon.DungeonRank;
import com.ajustor.mushoku.dungeon.Dungeons;
import com.ajustor.mushoku.particle.MkParticles;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Un passage, dans le style des portails d'Immersive Portals : une ellipse dressée qu'on regarde comme une
 * fenêtre (on y voit l'autre côté, en perspective, voir {@link PortalSnapshot}) et qu'on traverse en marchant.
 * On en ressort de l'autre côté sans rupture : même pas, même regard, même élan.
 * <p>
 * Sa position est le milieu du bas de l'ellipse ; {@link #facing()} est le sens de la marche quand on la
 * franchit. De l'autre côté, on arrive en {@link #dest()} et l'on marche vers {@link #destFacing()}.
 * <p>
 * Un portail de donjon commence par se charger : une petite boule de magie se concentre pendant que le
 * donjon se bâtit, puis s'élargit d'un coup en passage.
 */
public class DungeonPortalEntity extends Entity {
	public static final int CHARGING = 0;
	public static final int OPEN = 1;
	/** La durée de la charge, en ticks : le donjon se bâtit pendant ce temps. */
	public static final int CHARGE_TICKS = 60;
	/** Quand le donjon est bâti et sa lumière calculée, on en prend la copie. */
	private static final int BUILD_TICK = 8;
	private static final int SNAPSHOT_TICK = 45;
	public static final float WIDTH = 2.4f;
	public static final float HEIGHT = 3.4f;

	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(DungeonPortalEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> RANK = SynchedEntityData.defineId(DungeonPortalEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FACING = SynchedEntityData.defineId(DungeonPortalEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DEST_FACING = SynchedEntityData.defineId(DungeonPortalEntity.class,
			EntityDataSerializers.INT);
	private static final EntityDataAccessor<org.joml.Vector3fc> DEST = SynchedEntityData.defineId(DungeonPortalEntity.class,
			EntityDataSerializers.VECTOR3);
	/** Le tick (du portail) où il s'est ouvert, pour l'animation d'ouverture. */
	private static final EntityDataAccessor<Integer> OPENED_AT = SynchedEntityData.defineId(DungeonPortalEntity.class, EntityDataSerializers.INT);

	/** Le monde d'en face ; vide tant que le donjon n'est pas bâti. */
	private ResourceKey<Level> target;
	private PortalSnapshot snapshot;
	/** Le côté du plan où se trouvait chaque joueur au tick d'avant : on franchit en passant de l'un à l'autre. */
	private final Map<UUID, Double> side = new HashMap<>();
	/** Ceux qui viennent d'arriver par ce portail ne le reprennent pas aussitôt. */
	private final Map<UUID, Integer> cooldown = new HashMap<>();
	/** Les joueurs qui ont déjà reçu l'autre côté (voir {@link RemoteChunks}). */
	private final java.util.Set<UUID> preloaded = new java.util.HashSet<>();
	/** À cette distance, on envoie d'avance l'autre côté au joueur. */
	private static final double PRELOAD_DISTANCE = 32;
	/** Le portail d'en face, sa copie à faire, et la tâche de charge (le portail d'un donjon). */
	private Runnable onBuild;
	private Runnable onSnapshot;

	public DungeonPortalEntity(EntityType<? extends DungeonPortalEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	// ---- Réseau : la copie de l'autre côté --------------------------------------------------------

	/** La copie de l'autre côté d'un portail, pour les joueurs qui le voient. */
	public record View(int entity, PortalSnapshot snapshot) implements CustomPacketPayload {
		public static final Type<View> TYPE = new Type<>(Mushoku.id("portal_view"));
		public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, View::entity,
				PortalSnapshot.CODEC.cast(), View::snapshot, View::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur franchit un passage : son client attend l'autre côté sans écran de chargement, dans la lueur du passage. */
	public record Crossing(int color) implements CustomPacketPayload {
		public static final Type<Crossing> TYPE = new Type<>(Mushoku.id("portal_crossing"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Crossing> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Crossing::color,
				Crossing::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Crossing.TYPE, Crossing.CODEC);
		RemoteChunks.register();
		EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
			if (entity instanceof DungeonPortalEntity portal && portal.snapshot != null) {
				ServerPlayNetworking.send(player, new View(portal.getId(), portal.snapshot));
			}
		});
	}

	// ---- Mise en place ------------------------------------------------------------------------------

	/** Un passage déjà ouvert vers {@code target}, en {@code dest}. */
	public void link(ResourceKey<Level> target, Vec3 dest, Direction facing, Direction destFacing, DungeonRank rank) {
		this.target = target;
		entityData.set(FACING, facing.get2DDataValue());
		entityData.set(DEST_FACING, destFacing.get2DDataValue());
		entityData.set(DEST, new Vector3f((float) dest.x, (float) dest.y, (float) dest.z));
		entityData.set(RANK, rank.ordinal());
	}

	/** Le portail commence par se charger ; {@code build} bâtit l'autre côté, {@code snapshot} en prend la copie. */
	public void charge(Runnable build, Runnable snapshot) {
		entityData.set(STATE, CHARGING);
		this.onBuild = build;
		this.onSnapshot = snapshot;
	}

	public void open() {
		entityData.set(STATE, OPEN);
		entityData.set(OPENED_AT, tickCount);
	}

	public void target(ResourceKey<Level> target) {
		this.target = target;
	}

	public void show(PortalSnapshot snapshot) {
		this.snapshot = snapshot;
		for (ServerPlayer player : PlayerLookup.tracking(this)) {
			ServerPlayNetworking.send(player, new View(getId(), snapshot));
		}
	}

	/** La boîte du monde d'en face qu'on voit à travers ce portail : devant l'arrivée, sur toute la largeur de la vue. */
	public static PortalSnapshot captureFor(ServerLevel other, Vec3 dest, Direction destFacing, int depth, int sky) {
		net.minecraft.core.BlockPos a = net.minecraft.core.BlockPos.containing(dest);
		Direction left = destFacing.getCounterClockWise();
		net.minecraft.core.BlockPos c1 = a.relative(left, 12).below(3);
		net.minecraft.core.BlockPos c2 = a.relative(left.getOpposite(), 12).relative(destFacing, depth).above(10);
		net.minecraft.core.BlockPos min = new net.minecraft.core.BlockPos(Math.min(c1.getX(), c2.getX()), Math.min(c1.getY(), c2.getY()),
				Math.min(c1.getZ(), c2.getZ()));
		net.minecraft.core.BlockPos max = new net.minecraft.core.BlockPos(Math.max(c1.getX(), c2.getX()), Math.max(c1.getY(), c2.getY()),
				Math.max(c1.getZ(), c2.getZ()));
		return PortalSnapshot.capture(other, min, max, sky);
	}

	// ---- Ce que lit le client -----------------------------------------------------------------------

	public int state() {
		return entityData.get(STATE);
	}

	public DungeonRank rank() {
		return DungeonRank.of(entityData.get(RANK));
	}

	public Direction facing() {
		return Direction.from2DDataValue(entityData.get(FACING));
	}

	public Direction destFacing() {
		return Direction.from2DDataValue(entityData.get(DEST_FACING));
	}

	public Vec3 dest() {
		org.joml.Vector3fc d = entityData.get(DEST);
		return new Vec3(d.x(), d.y(), d.z());
	}

	public int openedAt() {
		return entityData.get(OPENED_AT);
	}

	/** Le nombre de quarts de tour (dans le sens des aiguilles d'une montre, vu d'en haut) d'ici vers l'autre côté. */
	public int turns() {
		return Math.floorMod(destFacing().get2DDataValue() - facing().get2DDataValue(), 4);
	}

	/** Ramène un point d'ici au point correspondant de l'autre côté. */
	public Vec3 transform(Vec3 here) {
		return dest().add(rotate(here.subtract(position()), turns()));
	}

	public static Vec3 rotate(Vec3 v, int turns) {
		return switch (Math.floorMod(turns, 4)) {
			case 1 -> new Vec3(-v.z, v.y, v.x);
			case 2 -> new Vec3(-v.x, v.y, -v.z);
			case 3 -> new Vec3(v.z, v.y, -v.x);
			default -> v;
		};
	}

	// ---- Chaque tick ----------------------------------------------------------------------------------

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		if (state() == CHARGING) {
			chargeTick(level);
			return;
		}
		if (target == null || level.getServer().getLevel(target) == null) {
			discard();
			return;
		}
		if (tickCount % 100 == 1) {
			// L'autre côté reste chargé tant que le passage est ouvert : on le franchit sans attendre.
			ServerLevel other = level.getServer().getLevel(target);
			if (other != null) {
				other.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL,
						net.minecraft.world.level.ChunkPos.containing(net.minecraft.core.BlockPos.containing(dest())), 3);
			}
		}
		if (tickCount % 5 == 0) {
			ServerLevel other = level.getServer().getLevel(target);
			if (other != null) {
				for (ServerPlayer player : level.players()) {
					if (!preloaded.contains(player.getUUID()) && player.distanceToSqr(this) < PRELOAD_DISTANCE * PRELOAD_DISTANCE
							&& RemoteChunks.send(player, other, dest()) > 0) {
						preloaded.add(player.getUUID());
					}
				}
			}
		}
		cooldown.replaceAll((id, t) -> t - 1);
		cooldown.values().removeIf(t -> t <= 0);
		Vec3 f = Vec3.atLowerCornerOf(facing().getUnitVec3i());
		Vec3 l = Vec3.atLowerCornerOf(facing().getCounterClockWise().getUnitVec3i());
		for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(4), p -> p.isAlive() && !p.isSpectator())) {
			Vec3 rel = player.position().subtract(position());
			double d = rel.dot(f);
			Double before = side.put(player.getUUID(), d);
			if (before != null && before < 0 && d >= 0 && Math.abs(rel.dot(l)) < WIDTH / 2 && rel.y > -0.5 && rel.y < HEIGHT - 0.5
					&& !cooldown.containsKey(player.getUUID())) {
				cross(level, player);
			}
		}
		side.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);
		if (tickCount % 4 == 0) {
			// Des étincelles aux couleurs du rang montent le long du bord.
			double a = random.nextDouble() * Math.PI * 2;
			Vec3 at = position().add(l.scale(Math.cos(a) * WIDTH / 2)).add(0, HEIGHT / 2 + Math.sin(a) * HEIGHT / 2, 0);
			level.sendParticles(MkParticles.glow(rank().color(), 0.15f, 20), at.x, at.y, at.z, 1, 0, 0.02, 0, 0.01);
		}
	}

	private void chargeTick(ServerLevel level) {
		int t = tickCount;
		if (t == BUILD_TICK && onBuild != null) {
			onBuild.run();
			onBuild = null;
		}
		if (t == SNAPSHOT_TICK && onSnapshot != null) {
			onSnapshot.run();
			onSnapshot = null;
		}
		Vec3 heart = position().add(0, HEIGHT / 2, 0);
		if (t % 2 == 0) {
			// La magie afflue vers la boule.
			for (int k = 0; k < 3; k++) {
				Vec3 from = heart.add((random.nextDouble() - 0.5) * 5, (random.nextDouble() - 0.5) * 4, (random.nextDouble() - 0.5) * 5);
				Vec3 v = heart.subtract(from).scale(0.08);
				level.sendParticles(MkParticles.glow(rank().color(), 0.12f, 14), from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
			}
		}
		if (t % 20 == 0) {
			level.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 1f, 0.6f + t / 120f);
		}
		if (t >= CHARGE_TICKS && target != null) {
			open();
			level.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4f, 1.2f);
			level.playSound(null, blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.BLOCKS, 1.2f, 0.6f);
			level.sendParticles(MkParticles.glow(rank().color(), 0.25f, 20), heart.x, heart.y, heart.z, 40, 0.6, 0.9, 0.6, 0.15);
		}
	}

	/** Le joueur franchit le portail : il reparaît de l'autre côté, au point correspondant, avec le même regard et le même élan. */
	private void cross(ServerLevel level, ServerPlayer player) {
		ServerLevel to = level.getServer().getLevel(target);
		if (to == null) {
			return;
		}
		int turns = turns();
		Vec3 at = transform(player.position());
		Vec3 motion = rotate(player.getDeltaMovement(), turns);
		float yaw = player.getYRot() + 90 * turns;
		boolean entering = !Dungeons.isDungeon(level);
		for (DungeonPortalEntity other : to.getEntitiesOfClass(DungeonPortalEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(4))) {
			other.cooldown.put(player.getUUID(), 20);
			// Son client vient de basculer dans ce monde-là : il lui faudra de nouveau l'autre côté.
			other.preloaded.remove(player.getUUID());
			other.side.put(player.getUUID(), 1.0);
		}
		preloaded.remove(player.getUUID());
		ServerPlayNetworking.send(player, new Crossing(rank().color()));
		player.teleport(new TeleportTransition(to, at, motion, yaw, player.getXRot(), TeleportTransition.DO_NOTHING));
		to.playSound(null, net.minecraft.core.BlockPos.containing(at), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.4f);
		if (entering) {
			Dungeons.entered(player, this);
		} else {
			Dungeons.leftThroughPortal(player, level);
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(STATE, OPEN);
		builder.define(RANK, 0);
		builder.define(FACING, Direction.NORTH.get2DDataValue());
		builder.define(DEST_FACING, Direction.NORTH.get2DDataValue());
		builder.define(DEST, new Vector3f());
		builder.define(OPENED_AT, -100);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		// Un portail ne survit pas au monde d'en face : les donjons s'effacent à l'arrêt du serveur.
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
