package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.world.BlockFx;
import com.ajustor.mushoku.world.MagicTasks;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Ce que les sorts montrent : les cercles magiques qui se dessinent pendant l'incantation, l'éclat
 * du lancer, les ondes de choc. Tout est en particules envoyées par le serveur, visibles de loin, et
 * l'ampleur grandit avec le rang : un sort débutant a son petit cercle aux pieds du mage, un sort
 * saint couvre le sol de cercles et en ouvre un dans le ciel.
 */
public final class SpellVisuals {
	private SpellVisuals() {
	}

	// ---- Couleurs et particules par école ---------------------------------------------------------

	/** Une lueur de la couleur de l'école : ce dont les cercles et les traînées sont tracés. */
	public static ParticleOptions dust(Element element, float size) {
		return MkParticles.glow(element.color(), size * 0.3f, 9);
	}

	/** Un éclat de ce bloc, teinté de sa couleur. */
	public static ParticleOptions shard(BlockState state) {
		return MkParticles.shard(state.getBlock().defaultMapColor().col, 0.22f, 22);
	}

	/** La particule principale d'une école : ce dont ses sorts sont faits. */
	public static ParticleOptions matter(Element element) {
		return switch (element) {
			case FIRE -> MkParticles.ember(0xFF7A1A, 0.3f, 18);
			case WATER -> MkParticles.glow(0x7CC4FF, 0.22f, 14, 0.02f);
			case WIND -> MkParticles.smoke(0xEAF6FF, 0.5f, 18);
			case EARTH -> MkParticles.shard(0x8A6A48, 0.22f, 22);
			case HEALING -> MkParticles.glow(0x9CFF8A, 0.25f, 22, -0.01f);
			case BARRIER -> MkParticles.spark(0x9CE8FF, 0.22f, 16);
			case DETOX -> MkParticles.rune(0xC88CFF, 0.25f, 20);
		};
	}

	/** Une particule secondaire, plus rare, qui donne du relief. */
	public static ParticleOptions accent(Element element) {
		return switch (element) {
			case FIRE -> MkParticles.flare(0xFF9A3A, 0.8f, 6);
			case WATER -> MkParticles.spark(0xDDF2FF, 0.2f, 10);
			case WIND -> MkParticles.ring(0xF0F8FF, 1.2f, 8);
			case EARTH -> MkParticles.smoke(0x7A6A5A, 0.5f, 20);
			case HEALING -> MkParticles.rune(0xFFE89A, 0.3f, 24);
			case BARRIER -> MkParticles.rune(0x9CE8FF, 0.3f, 24);
			case DETOX -> MkParticles.glow(0xD6A6FF, 0.3f, 16);
		};
	}

	public static SoundEvent castSound(Element element) {
		return switch (element) {
			case FIRE -> SoundEvents.BLAZE_SHOOT;
			case WATER -> SoundEvents.PLAYER_SPLASH_HIGH_SPEED;
			case WIND -> SoundEvents.BREEZE_SHOOT;
			case EARTH -> SoundEvents.STONE_BREAK;
			case HEALING -> SoundEvents.AMETHYST_BLOCK_CHIME;
			case BARRIER -> SoundEvents.BEACON_ACTIVATE;
			case DETOX -> SoundEvents.BREWING_STAND_BREW;
		};
	}

	// ---- Primitives ---------------------------------------------------------------------------

	/** Une particule visible de loin (jusqu'à 512 blocs), comme les grands sorts doivent l'être. */
	public static void emit(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count,
			double spread, double speed) {
		level.sendParticles(particle, true, true, x, y, z, count, spread, spread, spread, speed);
	}

	private static void point(ServerLevel level, ParticleOptions particle, Vec3 p) {
		level.sendParticles(particle, true, true, p.x, p.y, p.z, 1, 0, 0, 0, 0);
	}

	/**
	 * Un cercle magique : deux anneaux, une étoile à {@code points} branches entre eux, des runes sur
	 * l'anneau extérieur. Dessiné dans le plan défini par les axes {@code u} et {@code v} (le sol, ou
	 * face au mage).
	 */
	public static void magicCircle(ServerLevel level, Vec3 center, Vec3 u, Vec3 v, double radius, Element element,
			double rotation, int points, float density) {
		ParticleOptions ink = dust(element, radius > 3 ? 1.6f : 1.0f);
		int ring = (int) Math.max(16, radius * 14 * density);
		for (int i = 0; i < ring; i++) {
			double a = rotation + Mth.TWO_PI * i / ring;
			point(level, ink, at(center, u, v, radius, a));
			if (i % 2 == 0) {
				point(level, ink, at(center, u, v, radius * 0.78, -a));
			}
		}
		// L'étoile : chaque sommet relié au sommet situé deux crans plus loin.
		int steps = (int) Math.max(4, radius * 5 * density);
		for (int k = 0; k < points; k++) {
			Vec3 from = at(center, u, v, radius * 0.78, rotation + Mth.TWO_PI * k / points);
			Vec3 to = at(center, u, v, radius * 0.78, rotation + Mth.TWO_PI * (k + 2) / points);
			for (int s = 0; s <= steps; s++) {
				point(level, ink, from.lerp(to, (double) s / steps));
			}
		}
		// Les runes : de petits éclats sur l'anneau extérieur.
		for (int k = 0; k < points * 2; k++) {
			Vec3 rune = at(center, u, v, radius * 1.1, -rotation * 1.5 + Mth.TWO_PI * k / (points * 2));
			point(level, MkParticles.rune(0xB8A0FF, 0.28f, 24), rune);
		}
	}

	private static Vec3 at(Vec3 center, Vec3 u, Vec3 v, double radius, double angle) {
		return center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
	}

	public static final Vec3 X = new Vec3(1, 0, 0);
	public static final Vec3 Z = new Vec3(0, 0, 1);

	/** Un cercle posé à plat. */
	public static void groundCircle(ServerLevel level, Vec3 center, double radius, Element element, double rotation,
			int points, float density) {
		magicCircle(level, center, X, Z, radius, element, rotation, points, density);
	}

	/** Les deux axes du plan face au regard du mage. */
	public static Vec3[] facing(Vec3 look) {
		Vec3 u = look.cross(new Vec3(0, 1, 0));
		if (u.lengthSqr() < 1e-4) {
			u = X;
		}
		u = u.normalize();
		Vec3 v = u.cross(look).normalize();
		return new Vec3[] {u, v};
	}

	// ---- Les moments d'un sort ----------------------------------------------------------------

	/**
	 * Pendant l'incantation : le cercle se dessine aux pieds du mage à mesure qu'il récite. Plus le rang
	 * est haut, plus il est grand ; au-delà du rang avancé, d'autres cercles s'ouvrent autour et le
	 * mana monte du sol.
	 */
	/** Un mot de l'incantation vient d'être dit : une pulsation de mana part des pieds du mage. */
	public static void word(ServerPlayer player, Spell spell, float progress) {
		ServerLevel level = player.level();
		Element element = spell.element();
		int rank = spell.rank().ordinal();
		Vec3 feet = player.position().add(0, 0.08, 0);
		level.sendParticles(MkParticles.ring(element.color(), (1.2f + rank * 0.5f) * (0.5f + progress), 12), true, true,
				feet.x, feet.y, feet.z, 1, 0, 0, 0, 0);
		level.sendParticles(MkParticles.rune(element.color(), 0.35f, 24), true, true, feet.x, feet.y + 1.2, feet.z,
				2 + rank, 0.6, 0.4, 0.6, 0.02);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
				SoundSource.PLAYERS, 0.6f, 0.7f + progress * 0.8f);
	}

	public static void chanting(ServerPlayer player, Spell spell, float progress, long tick) {
		ServerLevel level = player.level();
		int rank = spell.rank().ordinal();
		Element element = spell.element();
		Vec3 feet = player.position().add(0, 0.05, 0);
		double radius = (1.0 + rank * 0.6) * (0.35 + 0.65 * progress);
		double rotation = tick * (0.04 + rank * 0.01);

		// La spirale de mana : deux brins qui montent autour du mage, à chaque tick.
		if (rank >= SpellRank.INTERMEDIATE.ordinal()) {
			double spin = tick * 0.35;
			double r = 0.9 + rank * 0.12;
			for (int strand = 0; strand < 2; strand++) {
				for (int k = 0; k < 2 + rank / 2; k++) {
					double h = (tick * 0.08 + k * 0.45) % 2.6;
					double a = spin + strand * Math.PI + h * 2.4;
					double rr = r * (1 - h / 4.0);
					point(level, dust(element, 1.1f), new Vec3(player.getX() + Math.cos(a) * rr, player.getY() + h,
							player.getZ() + Math.sin(a) * rr));
				}
			}
		}
		// Aux hauts rangs, le mana arrache des blocs au sol ; ils montent et tournent autour du mage.
		if (rank >= SpellRank.ADVANCED.ordinal() && progress > 0.2f) {
			BlockFx.keepOrbit(player, element, rank >= SpellRank.SAINT.ordinal() ? 10 + (rank - 3) * 6 : 5, progress);
		}
		if (tick % 2 != 0) {
			return;
		}
		groundCircle(level, feet, radius, element, rotation, rank >= 3 ? 7 : 5, 0.45f + progress * 0.4f);
		// Le mana qui afflue vers le mage.
		emit(level, MkParticles.rune(0xB8A0FF, 0.28f, 24), player.getX(), player.getY() + 1.2, player.getZ(), 4 + rank * 3, 0.8, 0.6);
		emit(level, dust(element, 0.8f), player.getX(), player.getY() + 0.2, player.getZ(), 1 + rank, radius * 0.5, 0.01);
		if (rank >= SpellRank.INTERMEDIATE.ordinal()) {
			// Des étincelles aspirées depuis le bord du cercle vers le mage.
			for (int k = 0; k < rank; k++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double d = radius * 1.4;
				level.sendParticles(MkParticles.spark(0xFFFFFF, 0.22f, 20), true, true, player.getX() + Math.cos(a) * d, player.getY() + 0.3,
						player.getZ() + Math.sin(a) * d, 0, -Math.cos(a), 0.25, -Math.sin(a), 0.12 + rank * 0.02);
			}
		}
		if (rank >= SpellRank.ADVANCED.ordinal() && progress > 0.3f) {
			// Trois cercles satellites qui tournent autour du mage, chacun crachant une colonne de mana.
			for (int k = 0; k < 3; k++) {
				double a = -rotation * 0.7 + Mth.TWO_PI * k / 3;
				Vec3 c = feet.add(Math.cos(a) * radius * 1.6, 0, Math.sin(a) * radius * 1.6);
				groundCircle(level, c, 0.6 + rank * 0.1, element, rotation * 2, 5, 0.35f);
				emit(level, matter(element), c.x, c.y + 0.6, c.z, 2, 0.15, 0.03);
			}
			// Le pilier qui s'élève au-dessus du mage, d'autant plus haut que la récitation avance.
			double top = 3 + progress * (6 + rank * 2);
			for (double y = 0; y < top; y += 0.5) {
				point(level, y % 1.5 < 0.5 ? MkParticles.spark(0xFFFFFF, 0.22f, 20) : dust(element, 1.3f),
						new Vec3(player.getX(), player.getY() + 2.2 + y, player.getZ()));
			}
		}
		if (rank >= SpellRank.SAINT.ordinal() && progress > 0.4f) {
			// Le ciel répond : des cercles immenses se dessinent au-dessus du mage, reliés à lui par un rayon.
			double skyHeight = 14 + rank * 2;
			Vec3 sky = feet.add(0, skyHeight, 0);
			double skyRadius = (6 + rank * 1.5) * Math.min(1, (progress - 0.4) / 0.4);
			groundCircle(level, sky, skyRadius, element, -rotation * 0.5, 9, 0.5f);
			groundCircle(level, sky.add(0, -0.5, 0), skyRadius * 0.55, element, rotation * 0.8, 7, 0.5f);
			if (rank >= SpellRank.KING.ordinal()) {
				groundCircle(level, sky.add(0, 3, 0), skyRadius * 1.35, element, rotation * 0.3, 11, 0.4f);
			}
			for (double y = 0; y < skyHeight; y += 0.7) {
				point(level, dust(element, 1.6f), feet.add(0, y, 0));
			}
			// Des arcs de mana qui crépitent entre le sol et le mage.
			for (int k = 0; k < 2 + rank / 2; k++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				arc(level, feet.add(Math.cos(a) * radius, 0.1, Math.sin(a) * radius), player.position().add(0, 1.2, 0),
						element);
			}
			// Des débris soulevés par la pression du mana.
			emit(level, SpellVisuals.shard(level.getBlockState(player.blockPosition().below())),
					player.getX(), player.getY() + 0.3, player.getZ(), 6, radius * 0.7, 0.2);
			if (tick % 10 == 0) {
				// Le ciel s'assombrit autour du mage.
				impact(level, feet, 48, 0, element, 0, 0.25f + 0.45f * progress);
			}
			if (tick % 20 == 0) {
				shake(level, feet, 32, 0.15f + 0.3f * progress);
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_AMBIENT,
						SoundSource.PLAYERS, 2f, 0.5f + progress);
			}
			if (tick % 40 == 0) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_HEARTBEAT,
						SoundSource.PLAYERS, 2.5f, 0.6f + progress * 0.4f);
			}
		}
	}

	/** Un arc de mana, en zigzag, entre deux points. */
	public static void arc(ServerLevel level, Vec3 from, Vec3 to, Element element) {
		int steps = (int) Math.max(4, from.distanceTo(to) * 4);
		Vec3 last = from;
		for (int s = 1; s <= steps; s++) {
			Vec3 p = from.lerp(to, (double) s / steps);
			if (s < steps) {
				p = p.add((level.getRandom().nextDouble() - 0.5) * 0.4, (level.getRandom().nextDouble() - 0.5) * 0.4,
						(level.getRandom().nextDouble() - 0.5) * 0.4);
			}
			point(level, MkParticles.spark(0xA8D8FF, 0.28f, 8), p);
			point(level, dust(element, 0.6f), last.lerp(p, 0.5));
			last = p;
		}
	}

	/**
	 * Le lancer : un cercle face au mage, un éclat, un son. Dès le rang intermédiaire, un anneau de mana
	 * jaillit du cercle ; au rang avancé, trois cercles s'alignent comme un canon, une onde de choc part
	 * des pieds du mage et l'écran s'illumine ; au rang saint, le cercle céleste s'abat sur le mage en
	 * un rayon de lumière, avec un coup de tonnerre.
	 */
	public static void release(ServerPlayer player, Spell spell) {
		ServerLevel level = player.level();
		int rank = spell.rank().ordinal();
		Element element = spell.element();
		Vec3 look = player.getLookAngle();
		Vec3[] plane = facing(look);
		Vec3 center = player.getEyePosition().add(look.scale(1.2)).add(0, -0.2, 0);
		double radius = 0.7 + rank * 0.35;
		int layers = rank >= SpellRank.ADVANCED.ordinal() ? 3 : 1;
		MagicTasks.run(6 + rank * 2, t -> {
			for (int l = 0; l < layers; l++) {
				Vec3 c = center.add(look.scale(l * 0.9));
				double r = radius * (1 - l * 0.25) * (1 + t * 0.05);
				magicCircle(level, c, plane[0], plane[1], r, element, (l % 2 == 0 ? 1 : -1) * t * 0.25, rank >= 3 ? 7 : 5,
						0.6f);
			}
		});
		emit(level, matter(element), center.x, center.y, center.z, 10 + rank * 8, 0.3, 0.15);
		emit(level, MkParticles.flare(element.color(), 4.5f, 7), center.x, center.y, center.z, 1, 0, 0);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), castSound(element),
				SoundSource.PLAYERS, 1.0f + rank * 0.3f, 1.1f - rank * 0.08f);
		if (rank >= SpellRank.INTERMEDIATE.ordinal()) {
			int n = 24 + rank * 6;
			for (int i = 0; i < n; i++) {
				double a = Mth.TWO_PI * i / n;
				Vec3 dir = plane[0].scale(Math.cos(a)).add(plane[1].scale(Math.sin(a)));
				level.sendParticles(dust(element, 1.2f), true, true, center.x, center.y, center.z, 0, dir.x, dir.y, dir.z, 0.4);
				level.sendParticles(MkParticles.spark(0xFFFFFF, 0.22f, 20), true, true, center.x, center.y, center.z, 0, dir.x, dir.y, dir.z,
						0.25 + rank * 0.03);
			}
		}
		if (rank >= SpellRank.ADVANCED.ordinal()) {
			BlockFx.launchOrbit(player, SpellEffects.targetPoint(player, 40));
			BlockFx.groundWave(level, player.position(), 4 + rank * 1.5, 10 + rank, 0.5f + rank * 0.08f);
			shockwave(level, player.position(), 4 + rank * 1.5, element, 8 + rank);
			impact(level, player.position(), 16 + rank * 8, 0.2f + rank * 0.12f, element, 0.15f + rank * 0.07f);
		}
		if (rank >= SpellRank.SAINT.ordinal()) {
			// Le rayon : le cercle du ciel descend sur le mage dans une colonne de lumière qui se resserre.
			double skyHeight = 14 + rank * 2;
			Vec3 feet = player.position();
			MagicTasks.run(12, t -> {
				double w = 0.4 + (12 - t) * 0.08 + rank * 0.1;
				for (double y = 0; y < skyHeight; y += 0.4) {
					for (int k = 0; k < 3; k++) {
						double a = y * 1.7 + t * 0.6 + k * Mth.TWO_PI / 3;
						point(level, k == 0 ? MkParticles.spark(0xFFFFFF, 0.22f, 20) : dust(element, 2f),
								feet.add(Math.cos(a) * w, y, Math.sin(a) * w));
					}
				}
				groundCircle(level, feet.add(0, skyHeight - t, 0), (6 + rank * 1.5) * (1 - t / 14.0), element, t * 0.4, 9,
						0.5f);
			});
			BlockFx.beam(level, feet.add(0, skyHeight, 0), feet.add(0, -0.5, 0), element, 2.4f + (rank - 3) * 0.8f, 16);
			emit(level, MkParticles.ring(0xFFFFFF, 8f, 12), center.x, center.y, center.z, 1, 0, 0);
			emit(level, MkParticles.flare(0xFFFFFFFF, 4.5f, 7), feet.x, feet.y + 1, feet.z, 1, 0, 0);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER,
					SoundSource.PLAYERS, 3f, 0.6f + rank * 0.05f);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TOTEM_USE,
					SoundSource.PLAYERS, 1.2f, 0.7f);
		}
	}

	/** Un muei raté : le mana s'échappe sans forme. */
	public static void fizzle(ServerPlayer player, Spell spell) {
		ServerLevel level = player.level();
		emit(level, MkParticles.smoke(0x403A44, 0.6f, 24), player.getX(), player.getY() + 1.4, player.getZ(), 15, 0.3, 0.02);
		emit(level, dust(spell.element(), 0.7f), player.getX(), player.getY() + 1.4, player.getZ(), 10, 0.4, 0.05);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH,
				SoundSource.PLAYERS, 0.6f, 1.6f);
	}

	/**
	 * Une onde de choc : un anneau de matière qui s'élargit jusqu'à {@code radius} en {@code ticks}
	 * ticks, posé au sol.
	 */
	public static void shockwave(ServerLevel level, Vec3 center, double radius, Element element, int ticks) {
		MagicTasks.run(ticks, t -> {
			double r = radius * (t + 1) / ticks;
			int n = (int) (r * 10);
			for (int i = 0; i < n; i++) {
				double a = Mth.TWO_PI * i / n;
				double x = center.x + Math.cos(a) * r, z = center.z + Math.sin(a) * r;
				level.sendParticles(matter(element), true, true, x, center.y + 0.2, z, 1, 0.05, 0.1, 0.05,
						element == Element.FIRE ? 0.02 : 0.05);
				if (i % 4 == 0) {
					level.sendParticles(MkParticles.smoke(0xF0F0F5, 0.9f, 30), true, true, x, center.y + 0.1, z, 1, 0, 0, 0, 0.02);
				}
			}
		});
	}

	/** Fait trembler la caméra des joueurs proches, d'autant plus qu'ils sont près. */
	public static void shake(ServerLevel level, Vec3 center, double range, float strength) {
		impact(level, center, range, strength, null, 0, 0);
	}

	public static void impact(ServerLevel level, Vec3 center, double range, float strength, Element element,
			float flash) {
		impact(level, center, range, strength, element, flash, 0);
	}

	/**
	 * Un grand impact : la caméra des joueurs proches tremble et leur écran s'illumine de la couleur de
	 * l'école, d'autant plus qu'ils sont près.
	 */
	public static void impact(ServerLevel level, Vec3 center, double range, float strength, Element element,
			float flash, float dim) {
		int color = element == null ? 0xFFFFFF : element.color();
		for (ServerPlayer player : level.players()) {
			double d = player.position().distanceTo(center);
			if (d < range) {
				float near = (float) (1 - d / range);
				ServerPlayNetworking.send(player, new MkNetwork.SpellImpact(strength * near, color, flash * near, dim * Math.min(1, near * 1.5f)));
			}
		}
	}
}
