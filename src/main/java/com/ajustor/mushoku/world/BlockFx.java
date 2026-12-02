package com.ajustor.mushoku.world;

import com.ajustor.mushoku.magic.Element;
import com.mojang.math.Transformation;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les effets en volume : de vrais blocs qui volent, tournent, grandissent et s'effacent. Ce sont des
 * entités d'affichage (block displays) du jeu de base : le serveur les crée et leur donne une
 * transformation, le client l'interpole tout seul, sans rien à installer de plus. Avec elles, la
 * magie arrache la terre, la projette en gerbes, fait onduler le sol, trace des rayons de lumière et
 * fait tourner des rochers autour du mage pendant les grandes incantations.
 * <p>
 * Ces entités ne vivent que quelques secondes ; on les marque pour qu'une partie interrompue au mauvais
 * moment ne laisse jamais de blocs flottants (on les supprime si elles sont rechargées depuis le disque).
 */
public final class BlockFx {
	public static final String TAG = "mushoku_fx";
	/** Combien d'effets peuvent vivre à la fois, pour ne jamais noyer les joueurs. */
	private static final int BUDGET = 900;

	private static final Map<Display, Life> LIVE = new IdentityHashMap<>();
	private static final Map<UUID, Orbit> ORBITS = new HashMap<>();

	private static final class Life {
		int ttl;
		final Entity follow;

		Life(int ttl, Entity follow) {
			this.ttl = ttl;
			this.follow = follow;
		}
	}

	private BlockFx() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
		// Une partie fermée en plein sort : ses effets ne doivent pas revenir au chargement.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Display display && entity.entityTags().contains(TAG) && !LIVE.containsKey(display)) {
				entity.discard();
			}
		});
	}

	private static void tick() {
		Iterator<Map.Entry<Display, Life>> it = LIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Display, Life> e = it.next();
			Life life = e.getValue();
			boolean lost = life.follow != null && (life.follow.isRemoved() || !life.follow.isAlive());
			if (--life.ttl <= 0 || lost || e.getKey().isRemoved()) {
				e.getKey().discard();
				it.remove();
			}
		}
		ORBITS.values().removeIf(Orbit::tick);
	}

	public static boolean hasRoom(int count) {
		return LIVE.size() + count <= BUDGET;
	}

	// ---- Primitives ---------------------------------------------------------------------------

	/** Un bloc affiché, centré sur {@code pos}, qui disparaît après {@code ttl} ticks. */
	public static Display.BlockDisplay block(ServerLevel level, Vec3 pos, BlockState state, Transformation transform,
			int ttl, boolean bright) {
		Display.BlockDisplay d = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
		d.setPos(pos.x, pos.y, pos.z);
		d.setBlockState(state);
		d.setTransformation(transform);
		d.setViewRange(4f);
		// La boîte de visibilité : assez grande pour que l'effet ne disparaisse pas quand il s'éloigne
		// de son point d'ancrage.
		d.setWidth(24f);
		d.setHeight(24f);
		if (bright) {
			d.setBrightnessOverride(Brightness.FULL_BRIGHT);
		}
		d.addTag(TAG);
		LIVE.put(d, new Life(ttl, null));
		level.addFreshEntity(d);
		return d;
	}

	/** Un bloc de taille {@code scale}, tourné de {@code rotation}, dont le centre est à {@code offset}. */
	public static Transformation centered(Vector3f offset, Quaternionf rotation, Vector3f scale) {
		Vector3f half = new Vector3f(scale).mul(0.5f);
		Vector3f corner = rotation.transform(half, new Vector3f()).negate().add(offset);
		return new Transformation(corner, new Quaternionf(rotation), new Vector3f(scale), new Quaternionf());
	}

	public static Transformation centered(Vector3f offset, Quaternionf rotation, float scale) {
		return centered(offset, rotation, new Vector3f(scale));
	}

	/**
	 * Fait glisser le bloc vers une nouvelle transformation en {@code ticks} ticks. Le client ne relance
	 * l'interpolation que si son point de départ change : on l'alterne donc entre 0 et -1.
	 */
	public static void animate(Display d, Transformation to, int ticks) {
		if (d.isRemoved()) {
			return;
		}
		d.setTransformationInterpolationDelay(d.getTransformationInterpolationDelay() == 0 ? -1 : 0);
		d.setTransformationInterpolationDuration(ticks);
		d.setTransformation(to);
	}

	/** Comme {@link #animate}, mais au tick suivant (un bloc qui vient d'apparaître doit d'abord être vu). */
	public static void animateLater(Display d, Transformation to, int ticks, int delay) {
		MagicTasks.later(Math.max(1, delay), () -> animate(d, to, ticks));
	}

	private static Quaternionf randomRotation(RandomSource random, float maxDegrees) {
		return new Quaternionf().rotateAxis((float) Math.toRadians((random.nextFloat() * 2 - 1) * maxDegrees),
				new Vector3f(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f).normalize());
	}

	/** Le bloc de surface sous ce point (ou {@code null} s'il n'y a que de l'air ou de l'eau). */
	public static BlockPos surface(ServerLevel level, double x, double z) {
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z));
		BlockPos ground = top.below();
		BlockState state = level.getBlockState(ground);
		return state.isAir() || !state.getFluidState().isEmpty() || !state.isSolidRender() ? null : ground;
	}

	/** De quoi est faite la matière d'une école, quand il n'y a pas de sol à arracher. */
	public static BlockState matter(Element element, RandomSource random) {
		return switch (element) {
			case FIRE -> random.nextBoolean() ? Blocks.MAGMA_BLOCK.defaultBlockState()
					: random.nextBoolean() ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.SHROOMLIGHT.defaultBlockState();
			case WATER -> random.nextBoolean() ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.BLUE_ICE.defaultBlockState();
			case WIND -> Blocks.STAINED_GLASS.white().defaultBlockState();
			case EARTH -> random.nextBoolean() ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState();
			case HEALING -> random.nextBoolean() ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.STAINED_GLASS.yellow().defaultBlockState();
			case BARRIER -> random.nextBoolean() ? Blocks.AMETHYST_BLOCK.defaultBlockState()
					: Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
			case DETOX -> Blocks.STAINED_GLASS.purple().defaultBlockState();
		};
	}

	/** La matière lumineuse d'une école, pour les rayons. */
	public static BlockState glass(Element element) {
		return switch (element) {
			case FIRE -> Blocks.STAINED_GLASS.orange().defaultBlockState();
			case WATER -> Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
			case WIND -> Blocks.STAINED_GLASS.white().defaultBlockState();
			case EARTH -> Blocks.STAINED_GLASS.brown().defaultBlockState();
			case HEALING -> Blocks.STAINED_GLASS.yellow().defaultBlockState();
			case BARRIER -> Blocks.STAINED_GLASS.cyan().defaultBlockState();
			case DETOX -> Blocks.STAINED_GLASS.purple().defaultBlockState();
		};
	}

	/** Ce qu'on arrache près de ce point : le vrai sol si possible, sinon la matière de l'école. */
	private static BlockState rubble(ServerLevel level, Vec3 center, double radius, Element element) {
		RandomSource random = level.getRandom();
		if (element == Element.EARTH || element == Element.FIRE || element == null) {
			double a = random.nextDouble() * Mth.TWO_PI, d = random.nextDouble() * radius;
			BlockPos ground = surface(level, center.x + Math.cos(a) * d, center.z + Math.sin(a) * d);
			if (ground != null && random.nextFloat() < 0.75f) {
				return level.getBlockState(ground);
			}
		}
		return matter(element == null ? Element.EARTH : element, random);
	}

	// ---- Les effets -----------------------------------------------------------------------------

	/**
	 * Une gerbe de débris : des morceaux du sol arrachés et projetés en arcs, qui tournoient, retombent
	 * et s'effacent.
	 */
	public static void debris(ServerLevel level, Vec3 center, int count, double speed, Element element) {
		RandomSource random = level.getRandom();
		count = Math.min(count, BUDGET - LIVE.size());
		for (int i = 0; i < count; i++) {
			BlockState state = rubble(level, center, 2.5, element);
			float size = 0.25f + random.nextFloat() * 0.45f;
			double a = random.nextDouble() * Mth.TWO_PI;
			double out = speed * (0.4 + random.nextDouble() * 0.8);
			Vec3 v = new Vec3(Math.cos(a) * out, speed * (0.6 + random.nextDouble() * 0.9), Math.sin(a) * out);
			int segment = 5, segments = 4;
			Display.BlockDisplay d = block(level, center, state, centered(new Vector3f(), randomRotation(random, 180), size),
					segment * segments + 3, element == Element.FIRE || element == Element.HEALING);
			Quaternionf rot = randomRotation(random, 180);
			Quaternionf spin = randomRotation(random, 150);
			for (int s = 1; s <= segments; s++) {
				double t = s * segment;
				// Une parabole : la gravité tire les morceaux vers le bas.
				Vector3f p = new Vector3f((float) (v.x * t * 0.5), (float) (v.y * t * 0.5 - 0.02 * t * t),
						(float) (v.z * t * 0.5));
				rot = new Quaternionf(spin).mul(rot);
				float scale = s == segments ? 0.01f : size;
				Transformation to = centered(p, rot, scale);
				MagicTasks.later((s - 1) * segment + 1, () -> animate(d, to, segment));
			}
		}
	}

	/**
	 * Une onde dans le sol : à son passage, chaque bloc de surface bondit puis retombe, et l'anneau
	 * s'élargit jusqu'à {@code radius} en {@code ticks} ticks.
	 */
	public static void groundWave(ServerLevel level, Vec3 center, double radius, int ticks, float height) {
		RandomSource random = level.getRandom();
		MagicTasks.run(ticks, t -> {
			double r0 = radius * t / ticks, r1 = radius * (t + 1) / ticks;
			Set<BlockPos> ring = new HashSet<>();
			int samples = (int) Math.max(8, r1 * 7);
			for (int i = 0; i < samples; i++) {
				double a = Mth.TWO_PI * i / samples;
				for (double r = Math.max(0.5, r0); r < r1; r += 0.7) {
					ring.add(BlockPos.containing(center.x + Math.cos(a) * r, center.y, center.z + Math.sin(a) * r));
				}
			}
			List<BlockPos> cells = new ArrayList<>(ring);
			Collections.shuffle(cells, new java.util.Random(random.nextLong()));
			int room = Math.min(cells.size(), Math.min(90, BUDGET - LIVE.size()));
			for (int i = 0; i < room; i++) {
				BlockPos column = cells.get(i);
				BlockPos ground = surface(level, column.getX() + 0.5, column.getZ() + 0.5);
				if (ground == null || Math.abs(ground.getY() - center.y) > 6) {
					continue;
				}
				// Le bloc soulevé, exactement par-dessus le vrai (à peine plus grand, sans scintillement).
				Vec3 at = Vec3.atCenterOf(ground);
				float lift = height * (0.6f + random.nextFloat() * 0.6f) * (float) (1 - 0.5 * t / ticks);
				Display.BlockDisplay d = block(level, at, level.getBlockState(ground),
						centered(new Vector3f(), new Quaternionf(), 1.002f), 11, false);
				Transformation up = centered(new Vector3f(0, lift, 0), randomRotation(random, 18), 1.002f);
				Transformation down = centered(new Vector3f(0, -0.02f, 0), new Quaternionf(), 1.002f);
				animateLater(d, up, 3, 1);
				animateLater(d, down, 5, 5);
			}
		});
	}

	/**
	 * Un rayon de lumière entre deux points : un cœur blanc éclatant dans une gaine de verre teinté. Il
	 * s'ouvre en deux ticks, tient, puis se resserre jusqu'à disparaître.
	 */
	public static void beam(ServerLevel level, Vec3 from, Vec3 to, Element element, float width, int ttl) {
		if (!hasRoom(2)) {
			return;
		}
		Vec3 dir = to.subtract(from);
		float length = (float) dir.length();
		Quaternionf rot = new Quaternionf().rotationTo(0, 1, 0, (float) dir.x, (float) dir.y, (float) dir.z);
		layer(level, from, rot, length, width, ttl, glass(element), element);
		layer(level, from, rot, length, width * 0.38f, ttl, Blocks.CONCRETE.white().defaultBlockState(), null);
	}

	private static void layer(ServerLevel level, Vec3 from, Quaternionf rot, float length, float width, int ttl,
			BlockState state, Element glow) {
		Display.BlockDisplay d = block(level, from, state, column(rot, length, 0.01f), ttl, true);
		if (glow != null) {
			d.setGlowingTag(true);
			d.setGlowColorOverride(glow.color() & 0xFFFFFF);
		}
		animateLater(d, column(rot, length, width), 2, 1);
		animateLater(d, column(rot, length, 0.01f), Math.min(6, ttl / 2), ttl - Math.min(6, ttl / 2) - 1);
	}

	/** Une colonne partant de l'ancre dans la direction de {@code rot}, centrée sur son axe. */
	private static Transformation column(Quaternionf rot, float length, float width) {
		Vector3f corner = rot.transform(new Vector3f(-width / 2, 0, -width / 2), new Vector3f());
		return new Transformation(corner, new Quaternionf(rot), new Vector3f(width, length, width), new Quaternionf());
	}

	/** Des blocs arrachés qui montent en spirale (le cœur d'une tornade, un tourbillon de flammes). */
	public static void spiral(ServerLevel level, Vec3 center, double radius, double height, int count, Element element) {
		RandomSource random = level.getRandom();
		count = Math.min(count, BUDGET - LIVE.size());
		for (int i = 0; i < count; i++) {
			BlockState state = rubble(level, center, radius, element);
			float size = 0.3f + random.nextFloat() * 0.5f;
			double a0 = random.nextDouble() * Mth.TWO_PI;
			Display.BlockDisplay d = block(level, center, state, centered(new Vector3f(
					(float) (Math.cos(a0) * radius), 0, (float) (Math.sin(a0) * radius)), new Quaternionf(), size), 26, false);
			for (int s = 1; s <= 5; s++) {
				double h = height * s / 5;
				double a = a0 + s * 1.1;
				double r = radius * (1 + s * 0.12);
				Transformation to = centered(new Vector3f((float) (Math.cos(a) * r), (float) h, (float) (Math.sin(a) * r)),
						randomRotation(random, 170), s == 5 ? 0.01f : size);
				animateLater(d, to, 5, (s - 1) * 5 + 1);
			}
		}
	}

	// ---- Le corps des projectiles ----------------------------------------------------------------

	/**
	 * Donne un corps à un projectile : une boule de magma qui tourne sur elle-même, une lance de glace
	 * pointée dans le sens du vol, un rocher, une lame de vent… Le bloc chevauche le projectile (le
	 * client le suit sans à-coups) et disparaît avec lui.
	 */
	/** La matière d'un projectile, selon son école. */
	public static BlockState bodyState(Element element, boolean lance) {
		return switch (element) {
			case FIRE -> Blocks.MAGMA_BLOCK.defaultBlockState();
			case WATER -> lance ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
			case WIND -> Blocks.STAINED_GLASS.white().defaultBlockState();
			case EARTH -> lance ? Blocks.DRIPSTONE_BLOCK.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
			case HEALING -> Blocks.GLOWSTONE.defaultBlockState();
			case BARRIER -> Blocks.AMETHYST_BLOCK.defaultBlockState();
			case DETOX -> Blocks.STAINED_GLASS.purple().defaultBlockState();
		};
	}

	/** La taille d'un projectile, selon sa puissance. */
	public static float bodySize(float power) {
		return Math.min(2.4f, 0.35f + power * 0.12f);
	}

	public static void body(ServerLevel level, Entity shot, Element element, boolean lance, float power, Vec3 velocity) {
		if (!hasRoom(1)) {
			return;
		}
		BlockState state = bodyState(element, lance);
		float size = bodySize(power);
		Vector3f scale = lance ? new Vector3f(size * 0.45f, size * 0.45f, size * 3.2f)
				: element == Element.WIND ? new Vector3f(size * 2.2f, size * 0.12f, size * 0.8f) : new Vector3f(size);
		Quaternionf aim = velocity.lengthSqr() < 1e-6 ? new Quaternionf()
				: new Quaternionf().rotationTo(0, 0, 1, (float) velocity.x, (float) velocity.y, (float) velocity.z);
		Vector3f offset = new Vector3f(0, -0.15f, 0);
		Display.BlockDisplay d = block(level, shot.position(), state, centered(offset, aim, scale), 400,
				element != Element.EARTH);
		LIVE.put(d, new Life(400, shot));
		d.startRiding(shot, true, false);
		boolean flat = element == Element.WIND;
		MagicTasks.run(400, t -> {
			if (d.isRemoved() || t % 6 != 1) {
				return;
			}
			// Les boules roulent dans tous les sens ; les lances vrillent autour de leur axe.
			float angle = (t / 6 + 1) * 2.6f;
			Quaternionf rot = lance ? new Quaternionf(aim).rotateZ(angle)
					: flat ? new Quaternionf(aim).rotateY(angle) : new Quaternionf().rotateXYZ(angle, angle * 0.7f, angle * 0.4f);
			animate(d, centered(offset, rot, scale), 6);
		});
	}

	// ---- L'obus du Canon de pierre -------------------------------------------------------------

	/** Les pièces d'un obus : décalage le long de l'axe, largeur et longueur, en tailles d'obus. */
	private static final float[][] BULLET = {{0f, 1f, 1.7f}, {1.1f, 0.72f, 0.5f}, {1.5f, 0.4f, 0.3f}};

	/** Un obus de pierre lisse, pointu, invisible tant que {@link #bulletPart} ne l'a pas fait grandir. */
	public static List<Display.BlockDisplay> bullet(ServerLevel level, Vec3 pos) {
		if (!hasRoom(BULLET.length)) {
			return List.of();
		}
		List<Display.BlockDisplay> parts = new ArrayList<>();
		for (int i = 0; i < BULLET.length; i++) {
			BlockState state = i == 0 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
			Display.BlockDisplay d = block(level, pos, state, bulletPart(i, new Quaternionf(), 0, 0.01f, new Vector3f()), Integer.MAX_VALUE, false);
			d.setPosRotInterpolationDuration(1);
			parts.add(d);
		}
		return parts;
	}

	/** La pièce {@code i} de l'obus, pointé selon {@code aim} et tourné de {@code spin} autour de son axe. */
	public static Transformation bulletPart(int i, Quaternionf aim, float spin, float size, Vector3f center) {
		float[] p = BULLET[i];
		// L'ogive est taillée en biais : en tournant, ses arêtes accrochent la lumière.
		Quaternionf rot = new Quaternionf(aim).rotateZ(spin + (i > 0 ? (float) Math.PI / 4 : 0));
		Vector3f offset = aim.transform(new Vector3f(0, 0, p[0] * size), new Vector3f()).add(center);
		return centered(offset, rot, new Vector3f(size * p[1], size * p[1], size * p[2]));
	}

	/** Le bloc disparaîtra avec {@code entity} (par exemple le projectile qu'il habille). */
	public static void follow(Display d, Entity entity) {
		LIVE.computeIfPresent(d, (k, life) -> new Life(life.ttl, entity));
	}

	// ---- Les rochers en orbite autour du mage ---------------------------------------------------

	/**
	 * Pendant une grande incantation, le mana arrache des blocs au sol ; ils montent et tournent autour
	 * du mage. Il faut appeler {@link #keepOrbit} à chaque tick de l'incantation ; si elle s'arrête, ils
	 * retombent. Au lancer, {@link #launchOrbit} les projette sur la cible.
	 */
	public static void keepOrbit(ServerPlayer player, Element element, int count, float progress) {
		Orbit orbit = ORBITS.computeIfAbsent(player.getUUID(), id -> new Orbit(player, element));
		orbit.kept = 2;
		orbit.target = Math.min(count, Math.round(count * Math.min(1, progress * 1.6f)));
	}

	public static void launchOrbit(ServerPlayer player, Vec3 target) {
		Orbit orbit = ORBITS.remove(player.getUUID());
		if (orbit != null) {
			orbit.launch(target);
		}
	}

	private static final class Orbit {
		final ServerPlayer player;
		final Element element;
		final List<Display.BlockDisplay> rocks = new ArrayList<>();
		final List<float[]> params = new ArrayList<>();
		int kept;
		int target;
		int age;

		Orbit(ServerPlayer player, Element element) {
			this.player = player;
			this.element = element;
		}

		/** Un tick ; vrai quand l'orbite est finie (incantation interrompue). */
		boolean tick() {
			if (player.isRemoved()) {
				drop();
				return true;
			}
			if (--kept < 0) {
				drop();
				return true;
			}
			age++;
			ServerLevel level = player.level();
			RandomSource random = level.getRandom();
			if (rocks.size() < target && age % 2 == 0 && hasRoom(1)) {
				BlockState state = rubble(level, player.position(), 4, element);
				float size = 0.35f + random.nextFloat() * 0.55f;
				float radius = 2.2f + random.nextFloat() * 2.5f;
				float height = 0.3f + random.nextFloat() * 2.8f;
				float speed = (0.05f + random.nextFloat() * 0.05f) * (random.nextBoolean() ? 1 : -1);
				float phase = random.nextFloat() * Mth.TWO_PI;
				Display.BlockDisplay d = block(level, player.position(), state,
						centered(new Vector3f((float) Math.cos(phase) * radius, -0.6f, (float) Math.sin(phase) * radius),
								new Quaternionf(), size), 2400, element == Element.FIRE || element == Element.HEALING);
				d.setPosRotInterpolationDuration(2);
				rocks.add(d);
				params.add(new float[] {size, radius, height, speed, phase});
			}
			if (age % 2 == 0) {
				for (int i = 0; i < rocks.size(); i++) {
					Display.BlockDisplay d = rocks.get(i);
					float[] p = params.get(i);
					double a = p[4] + age * p[3];
					float bob = (float) Math.sin(age * 0.1 + p[4]) * 0.3f;
					d.setPos(player.getX(), player.getY(), player.getZ());
					animate(d, centered(new Vector3f((float) Math.cos(a) * p[1], p[2] + bob, (float) Math.sin(a) * p[1]),
							new Quaternionf().rotateXYZ(age * 0.07f + p[4], age * 0.05f, p[4]), p[0]), 2);
				}
			}
			return false;
		}

		/** L'incantation est interrompue : les blocs retombent et s'effacent. */
		void drop() {
			for (int i = 0; i < rocks.size(); i++) {
				Display.BlockDisplay d = rocks.get(i);
				float[] p = params.get(i);
				double a = p[4] + age * p[3];
				animate(d, centered(new Vector3f((float) Math.cos(a) * p[1], -0.5f, (float) Math.sin(a) * p[1]),
						new Quaternionf(), 0.01f), 10);
				Life life = LIVE.get(d);
				if (life != null) {
					life.ttl = 12;
				}
			}
		}

		/** Le lancer : chaque bloc fond sur la cible, l'un après l'autre. */
		void launch(Vec3 target) {
			ServerLevel level = player.level();
			Vec3 anchor = player.position();
			Vector3f goal = new Vector3f((float) (target.x - anchor.x), (float) (target.y - anchor.y),
					(float) (target.z - anchor.z));
			for (int i = 0; i < rocks.size(); i++) {
				Display.BlockDisplay d = rocks.get(i);
				float size = params.get(i)[0];
				int delay = 1 + i / 3;
				int flight = 6;
				Vector3f jitter = new Vector3f(level.getRandom().nextFloat() - 0.5f, level.getRandom().nextFloat() * 0.5f,
						level.getRandom().nextFloat() - 0.5f).mul(2f);
				animateLater(d, centered(new Vector3f(goal).add(jitter), randomRotation(level.getRandom(), 180), size),
						flight, delay);
				animateLater(d, centered(new Vector3f(goal).add(jitter), new Quaternionf(), 0.01f), 4, delay + flight);
				Life life = LIVE.get(d);
				if (life != null) {
					life.ttl = delay + flight + 6;
				}
			}
			if (!rocks.isEmpty()) {
				MagicTasks.later(8, () -> debris(level, target, Math.min(24, rocks.size() * 2), 0.5, element));
			}
		}
	}
}
