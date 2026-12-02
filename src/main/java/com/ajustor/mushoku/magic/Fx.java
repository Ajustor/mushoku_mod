package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Les grands effets dessinés par le client lui-même, en géométrie lumineuse : rubans de vent en
 * spirale, ondes de choc, vrille d'air autour d'un obus. Le serveur dit seulement quoi, où et combien
 * de temps ; chaque joueur proche les dessine, image par image, bien plus finement que des particules.
 */
public final class Fx {
	public static final int SPIRAL = 0;
	public static final int SHOCKWAVE = 1;
	public static final int DRILL = 2;
	public static final int CONE = 3;
	public static final int BOLT = 4;
	public static final int BLADE = 5;
	public static final int DOME = 6;
	public static final int HELIX = 7;
	public static final int WATERFALL = 8;
	public static final int FLAME_SHEET = 9;
	public static final int GUST = 10;
	public static final int FIREBALL = 11;
	public static final int ARC = 12;
	public static final int MIST = 13;

	/** Au-delà, un joueur ne voit pas l'effet. */
	private static final double RANGE = 160;

	private Fx() {
	}

	/** Un identifiant pour un effet qu'on rafraîchira (une tornade qui avance, un jet qui suit le regard). */
	public static long newId() {
		return ThreadLocalRandom.current().nextLong();
	}

	/** Une colonne de rubans de vent qui tournent en s'évasant vers le haut (tornade). */
	public static void spiral(ServerLevel level, long id, Vec3 base, double radius, double height, int color, int life) {
		send(level, base, new MkNetwork.WorldFx(SPIRAL, id, base.x, base.y, base.z, 0, 1, 0, (float) radius, (float) height, color,
				life, -1));
	}

	/** Une onde de choc : un anneau de lumière qui s'élargit au sol, et un dôme qui gonfle et s'efface. */
	public static void shockwave(ServerLevel level, Vec3 at, double radius, int color, int life) {
		send(level, at, new MkNetwork.WorldFx(SHOCKWAVE, newId(), at.x, at.y, at.z, 0, 1, 0, (float) radius, 0, color, life, -1));
	}

	/** La vrille d'air arrachée par un obus qui tourne : elle suit le projectile tant qu'il vole. */
	public static void drill(ServerLevel level, Entity shot, double radius, int color) {
		Vec3 v = shot.getDeltaMovement();
		send(level, shot.position(), new MkNetwork.WorldFx(DRILL, newId(), shot.getX(), shot.getY(), shot.getZ(), (float) v.x,
				(float) v.y, (float) v.z, (float) radius, (float) (radius * 3.2), color, 200, shot.getId()));
	}

	/** Un cône de lumière (un jet de flammes) depuis {@code from}, dans la direction {@code dir}. */
	public static void cone(ServerLevel level, long id, Vec3 from, Vec3 dir, double length, double spread, int color, int life) {
		send(level, from, new MkNetwork.WorldFx(CONE, id, from.x, from.y, from.z, (float) dir.x, (float) dir.y, (float) dir.z,
				(float) spread, (float) length, color, life, -1));
	}

	/** Un éclair ramifié qui tombe du ciel sur {@code ground}, et scintille quelques instants. */
	public static void bolt(ServerLevel level, Vec3 ground, double height, double width, int color, int life) {
		send(level, ground, new MkNetwork.WorldFx(BOLT, newId(), ground.x, ground.y, ground.z, 0, 1, 0, (float) width, (float) height,
				color, life, -1));
	}

	/** Une lame de vent en croissant, qui suit le projectile qu'elle habille. */
	public static void blade(ServerLevel level, Entity shot, double radius, int color) {
		Vec3 v = shot.getDeltaMovement();
		send(level, shot.position(), new MkNetwork.WorldFx(BLADE, newId(), shot.getX(), shot.getY(), shot.getZ(), (float) v.x,
				(float) v.y, (float) v.z, (float) radius, 0, color, 200, shot.getId()));
	}

	/** Un dôme de lumière autour d'une créature (une barrière), pour {@code life} ticks. */
	public static void dome(ServerLevel level, long id, Entity around, double radius, int color, int life) {
		send(level, around.position(), new MkNetwork.WorldFx(DOME, id, around.getX(), around.getY(), around.getZ(), 0, 1, 0,
				(float) radius, 0, color, life, around.getId()));
	}

	/** Des spirales de lumière qui montent autour d'une créature (un soin). */
	public static void helix(ServerLevel level, Entity around, int color, int life) {
		send(level, around.position(), new MkNetwork.WorldFx(HELIX, newId(), around.getX(), around.getY(), around.getZ(), 0, 1, 0,
				around.getBbWidth() * 0.9f + 0.3f, around.getBbHeight() + 0.6f, color, life, around.getId()));
	}

	/** Une colonne d'eau qui s'abat du ciel sur {@code base} ; à rafraîchir tant qu'elle tombe. */
	public static void waterfall(ServerLevel level, long id, Vec3 base, double radius, double height, int life) {
		send(level, base, new MkNetwork.WorldFx(WATERFALL, id, base.x, base.y, base.z, 0, 1, 0, (float) radius, (float) height, 0x3F8FE0,
				life, -1));
	}

	/** Un rideau de flammes dressé depuis {@code base}, large de {@code half} de chaque côté le long de {@code along}. */
	public static void flameSheet(ServerLevel level, long id, Vec3 base, Vec3 along, double half, double height, int life) {
		send(level, base, new MkNetwork.WorldFx(FLAME_SHEET, id, base.x, base.y, base.z, (float) along.x, (float) along.y, (float) along.z,
				(float) half, (float) height, 0xFFFFFF, life, -1));
	}

	/** Une bourrasque : des anneaux de vent qui jaillissent du mage et s'élargissent. */
	public static void gust(ServerLevel level, Vec3 at, double radius, int life) {
		send(level, at, new MkNetwork.WorldFx(GUST, newId(), at.x, at.y, at.z, 0, 1, 0, (float) radius, 0, 0xE8F4FF, life, -1));
	}

	/** Une boule de feu : une sphère de flammes qui traîne une queue de comète derrière le projectile. */
	public static void fireball(ServerLevel level, Entity shot, double radius) {
		Vec3 v = shot.getDeltaMovement();
		send(level, shot.position(), new MkNetwork.WorldFx(FIREBALL, newId(), shot.getX(), shot.getY(), shot.getZ(), (float) v.x,
				(float) v.y, (float) v.z, (float) radius, 0, 0xFFFFFF, 200, shot.getId()));
	}

	/** Un arc électrique de {@code from} à {@code to}, qui crépite quelques ticks. */
	public static void arc(ServerLevel level, Vec3 from, Vec3 to, double width, int color, int life) {
		send(level, from, new MkNetwork.WorldFx(ARC, newId(), from.x, from.y, from.z, (float) to.x, (float) to.y, (float) to.z, (float) width,
				0, color, life, -1));
	}

	/** Un banc de brume posé sur le sol ; à rafraîchir tant qu'il demeure. */
	public static void mist(ServerLevel level, long id, Vec3 center, double radius, double height, int life) {
		send(level, center, new MkNetwork.WorldFx(MIST, id, center.x, center.y, center.z, 0, 1, 0, (float) radius, (float) height, 0xE4ECF2,
				life, -1));
	}

	private static void send(ServerLevel level, Vec3 at, MkNetwork.WorldFx payload) {
		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(at) < RANGE * RANGE) {
				ServerPlayNetworking.send(player, payload);
			}
		}
	}
}
