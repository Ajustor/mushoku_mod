package com.ajustor.mushoku.client.fx;

import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.network.MkNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Dessine les grands effets envoyés par le serveur (voir {@link Fx}) en géométrie lumineuse, image par
 * image : des rubans qui s'additionnent à la lumière du monde, comme de la vraie énergie. Rien n'est
 * dessiné avec des particules ici : ce sont des bandes, des anneaux et des dômes continus.
 */
public final class WorldFxRenderer {
	private static final class Live {
		MkNetwork.WorldFx fx;
		final long born;
		long refreshed;

		Live(MkNetwork.WorldFx fx, long now) {
			this.fx = fx;
			this.born = now;
			this.refreshed = now;
		}
	}

	private static final Map<Long, Live> LIVE = new HashMap<>();
	private static ClientLevel world;

	private WorldFxRenderer() {
	}

	public static void register() {
		MkRenderTypes.register();
		LevelRenderEvents.COLLECT_SUBMITS.register(WorldFxRenderer::render);
	}

	public static void receive(MkNetwork.WorldFx fx) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		if (level != world) {
			LIVE.clear();
			world = level;
		}
		long now = level.getGameTime();
		Live live = LIVE.get(fx.id());
		if (live == null) {
			LIVE.put(fx.id(), new Live(fx, now));
		} else {
			live.fx = fx;
			live.refreshed = now;
		}
	}

	private static void render(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || level != world || LIVE.isEmpty()) {
			if (level != world) {
				LIVE.clear();
				world = level;
			}
			return;
		}
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		long tick = level.getGameTime();
		float now = tick + partial;
		Vec3 camera = context.levelState().cameraRenderState.pos;
		LIVE.values().removeIf(live -> tick - live.refreshed > live.fx.life()
				|| live.fx.entity() >= 0 && level.getEntity(live.fx.entity()) == null);
		PoseStack poses = context.poseStack();
		for (Live live : LIVE.values()) {
			MkNetwork.WorldFx fx = live.fx;
			float age = now - live.born;
			float sinceRefresh = now - live.refreshed;
			switch (fx.kind()) {
				case Fx.SPIRAL -> {
					Vec3 base = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					float fade = Math.clamp(1 - (sinceRefresh - 2) / Math.max(1, fx.life() - 2), 0, 1) * Math.min(1, age / 15f);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.WIND,
							(pose, vc) -> Shapes.spiral(pose, vc, base, fx.radius(), fx.length(), now * 0.35f, fx.color(), fade));
				}
				case Fx.SHOCKWAVE -> {
					Vec3 at = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					float a = Math.clamp(age / fx.life(), 0, 1);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.ENERGY,
							(pose, vc) -> Shapes.shockwave(pose, vc, at, fx.radius(), a, fx.color()));
				}
				case Fx.DRILL -> {
					Entity shot = level.getEntity(fx.entity());
					if (shot == null) {
						continue;
					}
					Vec3 at = shot.getPosition(partial).subtract(camera);
					Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1e-4 ? shot.getDeltaMovement().normalize()
							: new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
					float reveal = Math.min(1, age / 4f);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.WIND,
							(pose, vc) -> Shapes.drill(pose, vc, at, dir, fx.radius(), fx.length(), now * 0.9f, fx.color(), reveal));
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.GLOW,
							(pose, vc) -> Shapes.pressureRings(pose, vc, at, dir, fx.radius(), fx.length(), now * 0.9f, reveal));
				}
				case Fx.CONE -> {
					Vec3 from = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
					float fade = Math.clamp(1 - (sinceRefresh - 1) / Math.max(1, fx.life() - 1), 0, 1) * Math.min(1, age / 4f);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.FLAME,
							(pose, vc) -> Shapes.cone(pose, vc, from, dir, fx.length(), fx.radius(), now, fade));
				}
				case Fx.BOLT -> {
					Vec3 ground = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					float a = Math.clamp(age / fx.life(), 0, 1);
					// L'éclair scintille : il se redessine autrement tous les deux ticks, et clignote.
					long seed = fx.id() ^ (tick / 2) * 0x9E3779B97F4A7C15L;
					float strobe = (tick % 3 == 1 ? 0.45f : 1f) * (1 - a * a);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.GLOW,
							(pose, vc) -> Shapes.bolt(pose, vc, ground, fx.length(), fx.radius(), seed, fx.color(), strobe));
				}
				case Fx.BLADE -> {
					Entity shot = level.getEntity(fx.entity());
					if (shot == null) {
						continue;
					}
					Vec3 at = shot.getPosition(partial).subtract(camera);
					Vec3 dir = shot.getDeltaMovement().lengthSqr() > 1e-4 ? shot.getDeltaMovement().normalize()
							: new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.WIND,
							(pose, vc) -> Shapes.blade(pose, vc, at, dir, fx.radius(), fx.color(), Math.min(1, age / 2f)));
				}
				case Fx.DOME -> {
					Entity around = level.getEntity(fx.entity());
					if (around == null) {
						continue;
					}
					Vec3 at = around.getPosition(partial).add(0, around.getBbHeight() / 2, 0).subtract(camera);
					float remaining = fx.life() - sinceRefresh;
					float fade = Math.clamp(remaining / 20f, 0, 1);
					// Le dôme se referme d'un éclat, puis ne reste qu'un voile qui ondule.
					float burst = Math.max(0, 1 - age / 12f);
					boolean inside = around == mc.getCameraEntity();
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.ENERGY,
							(pose, vc) -> Shapes.dome(pose, vc, at, fx.radius() * (0.6f + 0.4f * Math.min(1, age / 8f)), now, fx.color(),
									fade * (inside ? 0.35f : 1f), burst));
				}
				case Fx.HELIX -> {
					Entity around = level.getEntity(fx.entity());
					if (around == null) {
						continue;
					}
					Vec3 at = around.getPosition(partial).subtract(camera);
					float a = Math.clamp(age / fx.life(), 0, 1);
					context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.GLOW,
							(pose, vc) -> Shapes.helix(pose, vc, at, fx.radius(), fx.length(), now, a, fx.color()));
				}
				default -> {
				}
			}
		}
	}

	/**
	 * La géométrie des effets, en coordonnées relatives à la caméra. Chaque quadrilatère porte des
	 * coordonnées de forme (u en travers, v le long) que le shader de sa matière transforme en lumière.
	 */
	static final class Shapes {
		private Shapes() {
		}

		/**
		 * Un quadrilatère : a et b au début (v0), c et d à la fin (v1) ; a et d du côté u0, b et c du côté u1.
		 * Le pipeline ne retire aucune face : il se voit des deux côtés.
		 */
		static void quad(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha, int alpha2,
				float u0, float u1, float v0, float v1) {
			if (alpha <= 0 && alpha2 <= 0) {
				return;
			}
			int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, bl = rgb & 0xFF;
			int a1 = Math.clamp(alpha, 0, 255), a2 = Math.clamp(alpha2, 0, 255);
			vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setUv(u0, v0).setColor(r, g, bl, a1);
			vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setUv(u1, v0).setColor(r, g, bl, a1);
			vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setUv(u1, v1).setColor(r, g, bl, a2);
			vc.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setUv(u0, v1).setColor(r, g, bl, a2);
		}

		/** Un ruban : u de 0 à 1 en travers. */
		static void ribbon(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha, int alpha2, float v0,
				float v1) {
			quad(pose, vc, a, b, c, d, rgb, alpha, alpha2, 0, 1, v0, v1);
		}

		/** La tornade : des rubans de vent qui montent en tournant, de plus en plus larges et vites. */
		static void spiral(PoseStack.Pose pose, VertexConsumer vc, Vec3 base, float radius, float height, float phase, int rgb,
				float fade) {
			int ribbons = 7;
			int steps = 48;
			for (int k = 0; k < ribbons; k++) {
				float offset = k * (float) Math.PI * 2 / ribbons;
				for (int i = 0; i < steps; i++) {
					float t0 = (float) i / steps, t1 = (float) (i + 1) / steps;
					Vec3 p0 = spiralPoint(base, radius, height, phase, offset, t0);
					Vec3 p1 = spiralPoint(base, radius, height, phase, offset, t1);
					float w0 = 0.25f + t0 * 1.3f, w1 = 0.25f + t1 * 1.3f;
					int a0 = (int) (fade * 230 * Math.sin(Math.PI * t0) * (k % 2 == 0 ? 1 : 0.6));
					int a1 = (int) (fade * 230 * Math.sin(Math.PI * t1) * (k % 2 == 0 ? 1 : 0.6));
					ribbon(pose, vc, p0.add(0, -w0, 0), p0.add(0, w0, 0), p1.add(0, w1, 0), p1.add(0, -w1, 0), rgb, a0, a1,
							t0 * height * 1.5f + k * 3.1f, t1 * height * 1.5f + k * 3.1f);
				}
			}
		}

		private static Vec3 spiralPoint(Vec3 base, float radius, float height, float phase, float offset, float t) {
			double r = 0.4 + radius * Math.pow(t, 1.3);
			double a = phase * (1.6 - t * 0.6) + offset + t * 9;
			return base.add(Math.cos(a) * r, t * height, Math.sin(a) * r);
		}

		/** L'onde de choc : un anneau au sol, une paroi d'énergie qui s'élargit, un dôme qui s'efface. */
		static void shockwave(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, float radius, float a, int rgb) {
			float grow = 1 - (float) Math.pow(1 - a, 3);
			float r = radius * grow;
			float fade = 1 - a;
			int segments = 64;
			float wall = 0.3f + radius * 0.18f * fade;
			for (int i = 0; i < segments; i++) {
				double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
				float u0 = (float) i / segments, u1 = (float) (i + 1) / segments;
				Vec3 o0 = new Vec3(Math.cos(a0), 0, Math.sin(a0)), o1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
				// La paroi : vive en bas, transparente en haut.
				quad(pose, vc, at.add(o0.scale(r)), at.add(o1.scale(r)), at.add(o1.scale(r * 1.02)).add(0, wall, 0),
						at.add(o0.scale(r * 1.02)).add(0, wall, 0), rgb, (int) (255 * fade), 0, u0, u1, 0, 1);
				// L'anneau au sol.
				quad(pose, vc, at.add(o0.scale(r * 0.8)).add(0, 0.05, 0), at.add(o1.scale(r * 0.8)).add(0, 0.05, 0),
						at.add(o1.scale(r)).add(0, 0.05, 0), at.add(o0.scale(r)).add(0, 0.05, 0), rgb, 0, (int) (255 * fade), u0, u1, 0,
						0.3f);
			}
			// Le dôme : une sphère d'énergie qui gonfle et s'efface.
			hemisphere(pose, vc, at, r * 0.75f, 8, 32, rgb, (int) (120 * fade * fade), true);
		}

		/** Une demi-sphère (ou une sphère entière), u autour, v de bas en haut ; plus pâle vers le sommet si {@code fadeUp}. */
		private static void hemisphere(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, float radius, int rings, int segments, int rgb,
				int alpha, boolean fadeUp) {
			for (int j = 0; j < rings; j++) {
				double l0 = Math.PI / 2 * j / rings, l1 = Math.PI / 2 * (j + 1) / rings;
				int al0 = fadeUp ? (int) (alpha * (1 - (float) j / rings)) : alpha;
				int al1 = fadeUp ? (int) (alpha * (1 - (float) (j + 1) / rings)) : alpha;
				for (int i = 0; i < segments; i++) {
					double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
					quad(pose, vc, spherePoint(c, radius, a0, l0), spherePoint(c, radius, a1, l0), spherePoint(c, radius, a1, l1),
							spherePoint(c, radius, a0, l1), rgb, al0, al1, (float) i / segments, (float) (i + 1) / segments,
							(float) j / rings, (float) (j + 1) / rings);
				}
			}
		}

		private static Vec3 spherePoint(Vec3 c, float radius, double azimuth, double latitude) {
			return c.add(Math.cos(azimuth) * Math.cos(latitude) * radius, Math.sin(latitude) * radius,
					Math.sin(azimuth) * Math.cos(latitude) * radius);
		}

		/** La vrille d'un obus : des filets d'air enroulés autour de lui, qui s'évasent vers l'arrière. */
		static void drill(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, Vec3 dir, float radius, float length, float phase, int rgb,
				float reveal) {
			Vec3 side = side(dir);
			Vec3 up = side.cross(dir).normalize();
			int ribbons = 5;
			int steps = 40;
			for (int k = 0; k < ribbons; k++) {
				float offset = k * (float) Math.PI * 2 / ribbons;
				for (int i = 0; i < steps; i++) {
					float t0 = (float) i / steps, t1 = (float) (i + 1) / steps;
					Vec3 p0 = drillPoint(at, dir, side, up, radius, length, phase, offset, t0);
					Vec3 p1 = drillPoint(at, dir, side, up, radius, length, phase, offset, t1);
					Vec3 n0 = p0.subtract(at.add(dir.scale((0.6 - t0) * length))).normalize();
					Vec3 n1 = p1.subtract(at.add(dir.scale((0.6 - t1) * length))).normalize();
					Vec3 tan0 = dir.cross(n0).scale(radius * 0.16 * Math.sin(Math.PI * t0));
					Vec3 tan1 = dir.cross(n1).scale(radius * 0.16 * Math.sin(Math.PI * t1));
					int a0 = (int) (reveal * 255 * Math.sin(Math.PI * t0)), a1 = (int) (reveal * 255 * Math.sin(Math.PI * t1));
					ribbon(pose, vc, p0.subtract(tan0), p0.add(tan0), p1.add(tan1), p1.subtract(tan1), rgb, a0, a1, t0 * length + k * 2.3f,
							t1 * length + k * 2.3f);
				}
			}
		}

		/** Les anneaux de pression qui partent en arrière d'un obus. */
		static void pressureRings(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, Vec3 dir, float radius, float length, float phase,
				float reveal) {
			Vec3 side = side(dir);
			Vec3 up = side.cross(dir).normalize();
			for (int ring = 0; ring < 3; ring++) {
				float e = (phase * 0.12f + ring / 3f) % 1f;
				float r = radius * (0.6f + e * 1.8f);
				Vec3 c = at.subtract(dir.scale(e * length * 0.9));
				int alpha = (int) (reveal * 200 * (1 - e));
				for (int i = 0; i < 32; i++) {
					double a0 = Math.PI * 2 * i / 32, a1 = Math.PI * 2 * (i + 1) / 32;
					Vec3 o0 = side.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
					Vec3 o1 = side.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
					// u en travers de l'anneau : le shader en fait un trait net au bord doux.
					quad(pose, vc, c.add(o0.scale(r * 0.88)), c.add(o0.scale(r * 1.04)), c.add(o1.scale(r * 1.04)), c.add(o1.scale(r * 0.88)),
							0xE8F4FF, alpha, alpha, 0, 1, i * 0.4f, (i + 1) * 0.4f);
				}
			}
		}

		private static Vec3 drillPoint(Vec3 at, Vec3 dir, Vec3 side, Vec3 up, float radius, float length, float phase, float offset,
				float t) {
			double r = 0.12 + radius * Math.pow(t, 0.72);
			double a = phase + offset + t * 8.8;
			return at.add(dir.scale((0.6 - t) * length)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
		}

		private static Vec3 side(Vec3 dir) {
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			return side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		}

		/**
		 * Un jet de flammes : des coques de feu emboîtées qui ondulent. Le shader y fait monter des langues
		 * de flamme, blanches à la bouche, rouges puis fumantes au bout.
		 */
		static void cone(PoseStack.Pose pose, VertexConsumer vc, Vec3 from, Vec3 dir, float length, float spread, float time,
				float fade) {
			Vec3 side = side(dir);
			Vec3 up = side.cross(dir).normalize();
			int rings = 20;
			int segments = 24;
			for (int shell = 0; shell < 3; shell++) {
				float scale = 0.55f + shell * 0.25f;
				for (int j = 0; j < rings; j++) {
					float t0 = (float) j / rings, t1 = (float) (j + 1) / rings;
					for (int i = 0; i < segments; i++) {
						double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
						Vec3 q00 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a0, t0);
						Vec3 q10 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a1, t0);
						Vec3 q11 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a1, t1);
						Vec3 q01 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a0, t1);
						int alpha = (int) (fade * (200 - shell * 55));
						// Chaque coque a son décalage autour du jet : leurs flammes ne se superposent pas.
						float shift = shell * 0.31f;
						quad(pose, vc, q00, q10, q11, q01, 0xFFFFFF, alpha, alpha, (float) i / segments + shift,
								(float) (i + 1) / segments + shift, t0, t1);
					}
				}
			}
		}

		/** Un ruban face à la caméra, de {@code a} à {@code b} (les coordonnées sont relatives à la caméra). */
		static void beam(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, float width, int rgb, int alpha, float v0, float v1) {
			Vec3 along = b.subtract(a);
			Vec3 view = a.add(b).scale(0.5);
			Vec3 w = along.cross(view);
			if (w.lengthSqr() < 1e-8) {
				return;
			}
			w = w.normalize().scale(width / 2);
			ribbon(pose, vc, a.subtract(w), a.add(w), b.add(w), b.subtract(w), rgb, alpha, alpha, v0, v1);
		}

		/** Un éclair : un tronc en zigzag du ciel au sol, et des branches qui s'en échappent. */
		static void bolt(PoseStack.Pose pose, VertexConsumer vc, Vec3 ground, float height, float width, long seed, int rgb, float strobe) {
			java.util.Random random = new java.util.Random(seed);
			Vec3 top = ground.add((random.nextDouble() - 0.5) * height * 0.15, height, (random.nextDouble() - 0.5) * height * 0.15);
			branch(pose, vc, random, top, ground, 22, width, rgb, strobe, 2);
		}

		private static void branch(PoseStack.Pose pose, VertexConsumer vc, java.util.Random random, Vec3 from, Vec3 to, int segments,
				float width, int rgb, float strobe, int depth) {
			Vec3 prev = from;
			double jag = from.distanceTo(to) / segments * 0.9;
			float v = 0;
			for (int i = 1; i <= segments; i++) {
				double f = (double) i / segments;
				Vec3 p = i == segments ? to : from.lerp(to, f).add((random.nextDouble() - 0.5) * jag * 2, (random.nextDouble() - 0.5) * jag,
						(random.nextDouble() - 0.5) * jag * 2);
				float step = (float) prev.distanceTo(p);
				// Le shader en fait un cœur blanc éblouissant dans un halo coloré.
				beam(pose, vc, prev, p, width * 5f, rgb, (int) (255 * strobe), v, v + step);
				v += step;
				if (depth > 0 && random.nextFloat() < 0.18f) {
					Vec3 dir = to.subtract(from).normalize();
					Vec3 off = new Vec3(random.nextGaussian(), -Math.abs(random.nextGaussian()) * 0.5, random.nextGaussian()).normalize();
					Vec3 end = p.add(dir.scale(from.distanceTo(to) * 0.12).add(off.scale(from.distanceTo(to) * (0.1 + random.nextDouble() * 0.15))));
					branch(pose, vc, random, p, end, Math.max(4, segments / 3), width * 0.55f, rgb, strobe * 0.8f, depth - 1);
				}
				prev = p;
			}
		}

		/** Une lame de vent : un croissant d'air tranchant, suivi de deux échos qui s'effacent. */
		static void blade(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, Vec3 dir, float radius, int rgb, float reveal) {
			Vec3 side = side(dir);
			int steps = 24;
			for (int echo = 0; echo < 3; echo++) {
				Vec3 c = at.subtract(dir.scale(echo * 0.7));
				float fade = reveal * (1 - echo * 0.35f);
				for (int i = 0; i < steps; i++) {
					double a0 = Math.toRadians(-75 + 150.0 * i / steps), a1 = Math.toRadians(-75 + 150.0 * (i + 1) / steps);
					Vec3 o0 = c.add(dir.scale(Math.cos(a0) * radius * 0.45 - radius * 0.3)).add(side.scale(Math.sin(a0) * radius));
					Vec3 o1 = c.add(dir.scale(Math.cos(a1) * radius * 0.45 - radius * 0.3)).add(side.scale(Math.sin(a1) * radius));
					float th0 = (float) (radius * 0.2 * Math.cos(a0)), th1 = (float) (radius * 0.2 * Math.cos(a1));
					// Le tranchant (u = 0,5) est au milieu du croissant : on l'élargit des deux côtés.
					Vec3 out0 = o0.add(dir.scale(th0 * 0.3)), out1 = o1.add(dir.scale(th1 * 0.3));
					Vec3 in0 = o0.subtract(dir.scale(th0)), in1 = o1.subtract(dir.scale(th1));
					int alpha0 = (int) (fade * 255 * Math.cos(a0)), alpha1 = (int) (fade * 255 * Math.cos(a1));
					ribbon(pose, vc, out0, in0, in1, out1, rgb, alpha0, alpha1, i * radius * 0.4f + echo * 5, (i + 1) * radius * 0.4f + echo * 5);
				}
			}
		}

		/** Un dôme de barrière : une sphère d'énergie, son treillis et ses courants dessinés par le shader. */
		static void dome(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, float radius, float time, int rgb, float fade, float burst) {
			int alpha = (int) (fade * (110 + burst * 145));
			hemisphere(pose, vc, c, radius, 8, 40, rgb, alpha, false);
			// La moitié du bas : la même sphère, retournée.
			hemisphere(pose, vc, c, -radius, 8, 40, rgb, alpha, false);
		}

		/** Un soin : des spirales de lumière montent autour de la créature et se resserrent. */
		static void helix(PoseStack.Pose pose, VertexConsumer vc, Vec3 base, float radius, float height, float time, float a, int rgb) {
			float fade = (float) Math.sin(Math.PI * a);
			int steps = 40;
			for (int k = 0; k < 3; k++) {
				double offset = k * Math.PI * 2 / 3;
				Vec3 prev = null;
				for (int i = 0; i <= steps; i++) {
					double f = (double) i / steps;
					double y = f * height * (0.3 + a * 0.9);
					double r = radius * (1.1 - f * 0.4);
					double ang = time * 0.25 + offset + f * 7;
					Vec3 p = base.add(Math.cos(ang) * r, y, Math.sin(ang) * r);
					if (prev != null) {
						int alpha = (int) (fade * 255 * Math.sin(Math.PI * f));
						beam(pose, vc, prev, p, 0.3f, rgb, alpha, (float) (f - 1.0 / steps) * 6 + k, (float) f * 6 + k);
					}
					prev = p;
				}
			}
		}

		private static Vec3 conePoint(Vec3 from, Vec3 dir, Vec3 side, Vec3 up, float length, float spread, float time, double a,
				float t) {
			double wobble = 1 + 0.18 * Math.sin(a * 5 + time * 1.7 + t * 12) + 0.1 * Math.sin(a * 3 - time * 2.3);
			double r = (0.15 + spread * t * length) * wobble;
			return from.add(dir.scale(t * length)).add(side.scale(Math.cos(a + time * 0.3) * r)).add(up.scale(Math.sin(a + time * 0.3) * r));
		}
	}
}
