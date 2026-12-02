package com.ajustor.mushoku.client.fx;

import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.network.MkNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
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
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
							(pose, vc) -> Shapes.spiral(pose, vc, base, fx.radius(), fx.length(), now * 0.35f, fx.color(), fade));
				}
				case Fx.SHOCKWAVE -> {
					Vec3 at = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					float a = Math.clamp(age / fx.life(), 0, 1);
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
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
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
							(pose, vc) -> Shapes.drill(pose, vc, at, dir, fx.radius(), fx.length(), now * 0.9f, fx.color(), reveal));
				}
				case Fx.CONE -> {
					Vec3 from = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
					float fade = Math.clamp(1 - (sinceRefresh - 1) / Math.max(1, fx.life() - 1), 0, 1) * Math.min(1, age / 4f);
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
							(pose, vc) -> Shapes.cone(pose, vc, from, dir, fx.length(), fx.radius(), now, fade));
				}
				case Fx.BOLT -> {
					Vec3 ground = new Vec3(fx.x(), fx.y(), fx.z()).subtract(camera);
					float a = Math.clamp(age / fx.life(), 0, 1);
					// L'éclair scintille : il se redessine autrement tous les deux ticks, et clignote.
					long seed = fx.id() ^ (tick / 2) * 0x9E3779B97F4A7C15L;
					float strobe = (tick % 3 == 1 ? 0.45f : 1f) * (1 - a * a);
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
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
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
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
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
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
					context.submitNodeCollector().submitCustomGeometry(poses, RenderTypes.lightning(),
							(pose, vc) -> Shapes.helix(pose, vc, at, fx.radius(), fx.length(), now, a, fx.color()));
				}
				default -> {
				}
			}
		}
	}

	/** La géométrie des effets, en coordonnées relatives à la caméra. */
	static final class Shapes {
		private Shapes() {
		}

		/** Un quadrilatère lumineux, visible des deux côtés. */
		static void quad(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha, int alpha2) {
			if (alpha <= 0 && alpha2 <= 0) {
				return;
			}
			int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, bl = rgb & 0xFF;
			vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha);
			vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha);
			vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, alpha2);
			vc.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(r, g, bl, alpha2);
			vc.addVertex(pose, (float) d.x, (float) d.y, (float) d.z).setColor(r, g, bl, alpha2);
			vc.addVertex(pose, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, alpha2);
			vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha);
			vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha);
		}

		/** La tornade : des rubans qui montent en tournant, de plus en plus larges et vites. */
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
					float w0 = 0.15f + t0 * 0.9f, w1 = 0.15f + t1 * 0.9f;
					int a0 = (int) (fade * 120 * Math.sin(Math.PI * t0) * (k % 2 == 0 ? 1 : 0.6));
					int a1 = (int) (fade * 120 * Math.sin(Math.PI * t1) * (k % 2 == 0 ? 1 : 0.6));
					quad(pose, vc, p0.add(0, -w0, 0), p0.add(0, w0, 0), p1.add(0, w1, 0), p1.add(0, -w1, 0), rgb, a0, a1);
					// Un fil plus vif au cœur de chaque ruban.
					quad(pose, vc, p0.add(0, -w0 * 0.15, 0), p0.add(0, w0 * 0.15, 0), p1.add(0, w1 * 0.15, 0), p1.add(0, -w1 * 0.15, 0),
							0xFFFFFF, a0 / 2, a1 / 2);
				}
			}
		}

		private static Vec3 spiralPoint(Vec3 base, float radius, float height, float phase, float offset, float t) {
			double r = 0.4 + radius * Math.pow(t, 1.3);
			double a = phase * (1.6 - t * 0.6) + offset + t * 9;
			return base.add(Math.cos(a) * r, t * height, Math.sin(a) * r);
		}

		/** L'onde de choc : un anneau au sol, une paroi de lumière qui s'élargit, un dôme qui s'efface. */
		static void shockwave(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, float radius, float a, int rgb) {
			float grow = 1 - (float) Math.pow(1 - a, 3);
			float r = radius * grow;
			float fade = 1 - a;
			int segments = 64;
			float wall = 0.2f + radius * 0.15f * fade;
			for (int i = 0; i < segments; i++) {
				double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
				Vec3 o0 = new Vec3(Math.cos(a0), 0, Math.sin(a0)), o1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
				// La paroi : vive en bas, transparente en haut.
				quad(pose, vc, at.add(o0.scale(r)), at.add(o1.scale(r)), at.add(o1.scale(r * 1.02)).add(0, wall, 0),
						at.add(o0.scale(r * 1.02)).add(0, wall, 0), rgb, (int) (200 * fade), 0);
				// L'anneau au sol.
				quad(pose, vc, at.add(o0.scale(r * 0.82)).add(0, 0.05, 0), at.add(o1.scale(r * 0.82)).add(0, 0.05, 0),
						at.add(o1.scale(r)).add(0, 0.05, 0), at.add(o0.scale(r)).add(0, 0.05, 0), rgb, 0, (int) (230 * fade));
			}
			// Le dôme : une sphère d'énergie qui gonfle et s'efface.
			int rings = 8;
			float dome = r * 0.75f;
			for (int j = 0; j < rings; j++) {
				double l0 = Math.PI / 2 * j / rings, l1 = Math.PI / 2 * (j + 1) / rings;
				for (int i = 0; i < 32; i++) {
					double a0 = Math.PI * 2 * i / 32, a1 = Math.PI * 2 * (i + 1) / 32;
					Vec3 p00 = at.add(Math.cos(a0) * Math.cos(l0) * dome, Math.sin(l0) * dome, Math.sin(a0) * Math.cos(l0) * dome);
					Vec3 p10 = at.add(Math.cos(a1) * Math.cos(l0) * dome, Math.sin(l0) * dome, Math.sin(a1) * Math.cos(l0) * dome);
					Vec3 p11 = at.add(Math.cos(a1) * Math.cos(l1) * dome, Math.sin(l1) * dome, Math.sin(a1) * Math.cos(l1) * dome);
					Vec3 p01 = at.add(Math.cos(a0) * Math.cos(l1) * dome, Math.sin(l1) * dome, Math.sin(a0) * Math.cos(l1) * dome);
					int alpha = (int) (55 * fade * fade * (1 - (float) j / rings));
					quad(pose, vc, p00, p10, p11, p01, rgb, alpha, (int) (55 * fade * fade * (1 - (float) (j + 1) / rings)));
				}
			}
		}

		/** La vrille d'un obus : des filets d'air enroulés autour de lui, qui s'évasent vers l'arrière. */
		static void drill(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, Vec3 dir, float radius, float length, float phase, int rgb,
				float reveal) {
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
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
					Vec3 tan0 = dir.cross(n0).scale(radius * 0.1 * Math.sin(Math.PI * t0));
					Vec3 tan1 = dir.cross(n1).scale(radius * 0.1 * Math.sin(Math.PI * t1));
					int a0 = (int) (reveal * 170 * Math.sin(Math.PI * t0)), a1 = (int) (reveal * 170 * Math.sin(Math.PI * t1));
					quad(pose, vc, p0.subtract(tan0), p0.add(tan0), p1.add(tan1), p1.subtract(tan1), rgb, a0, a1);
				}
			}
			// Des anneaux de pression qui partent en arrière.
			for (int ring = 0; ring < 3; ring++) {
				float e = (phase * 0.12f + ring / 3f) % 1f;
				float r = radius * (0.6f + e * 1.8f);
				Vec3 c = at.subtract(dir.scale(e * length * 0.9));
				int alpha = (int) (reveal * 150 * (1 - e));
				for (int i = 0; i < 32; i++) {
					double a0 = Math.PI * 2 * i / 32, a1 = Math.PI * 2 * (i + 1) / 32;
					Vec3 o0 = side.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
					Vec3 o1 = side.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
					quad(pose, vc, c.add(o0.scale(r * 0.92)), c.add(o1.scale(r * 0.92)), c.add(o1.scale(r)), c.add(o0.scale(r)), 0xE8F4FF,
							alpha, alpha);
				}
			}
		}

		private static Vec3 drillPoint(Vec3 at, Vec3 dir, Vec3 side, Vec3 up, float radius, float length, float phase, float offset,
				float t) {
			double r = 0.12 + radius * Math.pow(t, 0.72);
			double a = phase + offset + t * 8.8;
			return at.add(dir.scale((0.6 - t) * length)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
		}

		/** Un jet de flammes : des coques de feu emboîtées, qui ondulent et virent du blanc au rouge. */
		static void cone(PoseStack.Pose pose, VertexConsumer vc, Vec3 from, Vec3 dir, float length, float spread, float time,
				float fade) {
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(dir).normalize();
			int rings = 20;
			int segments = 24;
			for (int shell = 0; shell < 3; shell++) {
				float scale = 0.55f + shell * 0.25f;
				for (int j = 0; j < rings; j++) {
					float t0 = (float) j / rings, t1 = (float) (j + 1) / rings;
					int c0 = flameColor(t0), c1 = flameColor(t1);
					for (int i = 0; i < segments; i++) {
						double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
						Vec3 q00 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a0, t0);
						Vec3 q10 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a1, t0);
						Vec3 q11 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a1, t1);
						Vec3 q01 = conePoint(from, dir, side, up, length, spread * scale, time + shell * 7, a0, t1);
						int alpha0 = (int) (fade * (70 - shell * 18) * (1 - t0));
						int alpha1 = (int) (fade * (70 - shell * 18) * (1 - t1));
						quad(pose, vc, q00, q10, q11, q01, j % 2 == 0 ? c0 : c1, alpha0, alpha1);
					}
				}
			}
		}

		/** Un ruban face à la caméra, de {@code a} à {@code b} (les coordonnées sont relatives à la caméra). */
		static void beam(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, float width, int rgb, int alpha) {
			Vec3 along = b.subtract(a);
			Vec3 view = a.add(b).scale(0.5);
			Vec3 w = along.cross(view);
			if (w.lengthSqr() < 1e-8) {
				return;
			}
			w = w.normalize().scale(width / 2);
			quad(pose, vc, a.subtract(w), a.add(w), b.add(w), b.subtract(w), rgb, alpha, alpha);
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
			for (int i = 1; i <= segments; i++) {
				double f = (double) i / segments;
				Vec3 p = i == segments ? to : from.lerp(to, f).add((random.nextDouble() - 0.5) * jag * 2, (random.nextDouble() - 0.5) * jag,
						(random.nextDouble() - 0.5) * jag * 2);
				// Un halo large et coloré, un cœur fin et blanc.
				beam(pose, vc, prev, p, width * 3.5f, rgb, (int) (70 * strobe));
				beam(pose, vc, prev, p, width, 0xFFFFFF, (int) (230 * strobe));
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
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(dir).normalize();
			int steps = 24;
			for (int echo = 0; echo < 3; echo++) {
				Vec3 c = at.subtract(dir.scale(echo * 0.7));
				float fade = reveal * (1 - echo * 0.35f);
				for (int i = 0; i < steps; i++) {
					double a0 = Math.toRadians(-75 + 150.0 * i / steps), a1 = Math.toRadians(-75 + 150.0 * (i + 1) / steps);
					Vec3 o0 = c.add(dir.scale(Math.cos(a0) * radius * 0.45 - radius * 0.3)).add(side.scale(Math.sin(a0) * radius));
					Vec3 o1 = c.add(dir.scale(Math.cos(a1) * radius * 0.45 - radius * 0.3)).add(side.scale(Math.sin(a1) * radius));
					float th0 = (float) (radius * 0.16 * Math.cos(a0)), th1 = (float) (radius * 0.16 * Math.cos(a1));
					Vec3 i0 = o0.subtract(dir.scale(th0)), i1 = o1.subtract(dir.scale(th1));
					int alpha0 = (int) (fade * 200 * Math.cos(a0)), alpha1 = (int) (fade * 200 * Math.cos(a1));
					quad(pose, vc, o0, o1, i1, i0, rgb, alpha0, alpha1);
					// Une très légère inclinaison : la lame a de l'épaisseur.
					quad(pose, vc, o0, o1, o1.add(up.scale(th1 * 0.3)), o0.add(up.scale(th0 * 0.3)), 0xFFFFFF, alpha0 / 2, alpha1 / 2);
				}
			}
		}

		/** Un dôme de barrière : un voile en sphère, des méridiens lumineux, des bandes qui montent. */
		static void dome(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, float radius, float time, int rgb, float fade, float burst) {
			int lat = 12, lon = 32;
			for (int j = 0; j < lat; j++) {
				double l0 = -Math.PI / 2 + Math.PI * j / lat, l1 = -Math.PI / 2 + Math.PI * (j + 1) / lat;
				// Une bande plus vive monte lentement sur la sphère.
				double band = (time * 0.04) % 1.0;
				double v = (double) j / lat;
				float glow = (float) Math.max(0, 1 - Math.abs(v - band) * 6);
				for (int i = 0; i < lon; i++) {
					double a0 = Math.PI * 2 * i / lon, a1 = Math.PI * 2 * (i + 1) / lon;
					Vec3 p00 = c.add(Math.cos(a0) * Math.cos(l0) * radius, Math.sin(l0) * radius, Math.sin(a0) * Math.cos(l0) * radius);
					Vec3 p10 = c.add(Math.cos(a1) * Math.cos(l0) * radius, Math.sin(l0) * radius, Math.sin(a1) * Math.cos(l0) * radius);
					Vec3 p11 = c.add(Math.cos(a1) * Math.cos(l1) * radius, Math.sin(l1) * radius, Math.sin(a1) * Math.cos(l1) * radius);
					Vec3 p01 = c.add(Math.cos(a0) * Math.cos(l1) * radius, Math.sin(l1) * radius, Math.sin(a0) * Math.cos(l1) * radius);
					int alpha = (int) (fade * (14 + glow * 40 + burst * 120));
					quad(pose, vc, p00, p10, p11, p01, rgb, alpha, alpha);
					if (i % 4 == 0) {
						// Les méridiens : des fils de lumière.
						beam(pose, vc, p00, p01, 0.035f, 0xFFFFFF, (int) (fade * (60 + burst * 150)));
					}
				}
			}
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
						int alpha = (int) (fade * 200 * Math.sin(Math.PI * f));
						beam(pose, vc, prev, p, 0.18f, rgb, alpha / 2);
						beam(pose, vc, prev, p, 0.06f, 0xFFFFFF, alpha);
					}
					prev = p;
				}
			}
		}

		private static int flameColor(float t) {
			return t < 0.15f ? 0xFFF2C8 : t < 0.45f ? 0xFFB040 : t < 0.75f ? 0xFF6A18 : 0xC03008;
		}

		private static Vec3 conePoint(Vec3 from, Vec3 dir, Vec3 side, Vec3 up, float length, float spread, float time, double a,
				float t) {
			double wobble = 1 + 0.18 * Math.sin(a * 5 + time * 1.7 + t * 12) + 0.1 * Math.sin(a * 3 - time * 2.3);
			double r = (0.15 + spread * t * length) * wobble;
			return from.add(dir.scale(t * length)).add(side.scale(Math.cos(a + time * 0.3) * r)).add(up.scale(Math.sin(a + time * 0.3) * r));
		}
	}
}
