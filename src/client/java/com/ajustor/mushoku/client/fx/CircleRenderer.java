package com.ajustor.mushoku.client.fx;

import com.ajustor.mushoku.circle.CircleType;
import com.ajustor.mushoku.circle.MagicCircleBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Dessine les cercles magiques tracés au sol : des anneaux concentriques, une étoile à six branches et une
 * couronne de runes, en traits de lumière qui tournent lentement. Un cercle éteint (scellement vide,
 * téléportation sans jumeau) reste pâle ; allumé, il brille et tourne plus vite.
 */
public final class CircleRenderer {
	private static final Set<BlockPos> CIRCLES = new HashSet<>();
	private static final double MAX_DISTANCE = 64;
	private static ClientLevel world;

	private CircleRenderer() {
	}

	public static void register() {
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
			if (be instanceof MagicCircleBlockEntity) {
				sync(level);
				CIRCLES.add(be.getBlockPos().immutable());
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, level) -> {
			if (be instanceof MagicCircleBlockEntity) {
				CIRCLES.remove(be.getBlockPos());
			}
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(CircleRenderer::render);
	}

	private static void sync(ClientLevel level) {
		if (level != world) {
			CIRCLES.clear();
			world = level;
		}
	}

	/** Pour les tests : combien de cercles le client suit. */
	public static int tracked() {
		return CIRCLES.size();
	}

	private static void render(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		sync(level);
		if (CIRCLES.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float now = level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack poses = context.poseStack();
		for (BlockPos pos : CIRCLES) {
			Vec3 center = Vec3.atBottomCenterOf(pos).add(0, 0.07, 0);
			if (center.distanceToSqr(camera) > MAX_DISTANCE * MAX_DISTANCE
					|| !(level.getBlockEntity(pos) instanceof MagicCircleBlockEntity circle)) {
				continue;
			}
			CircleType type = circle.type();
			boolean lit = switch (type) {
				case AMPLIFICATION -> true;
				case SEAL -> circle.sealed();
				case TELEPORT -> circle.link().isPresent();
			};
			Vec3 c = center.subtract(camera);
			int rgb = type.color();
			int alpha = lit ? 210 : 90;
			float spin = now * (lit ? 0.012f : 0.004f);
			context.submitNodeCollector().submitCustomGeometry(poses, MkRenderTypes.GLOW,
					(pose, vc) -> circle(pose, vc, c, (float) CircleType.RADIUS, spin, rgb, alpha, type));
		}
	}

	/** Le dessin d'un cercle, à plat, centré sur c. */
	static void circle(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, float r, float spin, int rgb, int alpha, CircleType type) {
		ring(pose, vc, c, r, 0.07f, rgb, alpha);
		ring(pose, vc, c, r * 0.8f, 0.05f, rgb, alpha);
		ring(pose, vc, c, r * 0.36f, 0.04f, rgb, alpha);
		// La couronne de runes, entre les deux grands anneaux : de petits traits qui tournent.
		for (int i = 0; i < 24; i++) {
			double a = spin + i * Math.PI * 2 / 24;
			float len = i % 3 == 0 ? 0.16f : 0.08f;
			Vec3 p = c.add(Math.cos(a) * r * 0.9, 0, Math.sin(a) * r * 0.9);
			Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
			segment(pose, vc, p.subtract(dir.scale(len / 2)), p.add(dir.scale(len / 2)), 0.035f, rgb, alpha);
		}
		// L'étoile, qui tourne dans l'autre sens : six branches pour l'amplification et la téléportation,
		// un pentagramme pour le scellement.
		int points = type == CircleType.SEAL ? 5 : 6;
		int step = type == CircleType.SEAL ? 2 : 0;
		float sr = r * 0.8f;
		if (step == 2) {
			for (int i = 0; i < points; i++) {
				segment(pose, vc, star(c, sr, -spin * 1.5, i, points), star(c, sr, -spin * 1.5, i + 2, points), 0.045f, rgb, alpha);
			}
		} else {
			for (int t = 0; t < 2; t++) {
				for (int i = 0; i < 3; i++) {
					segment(pose, vc, star(c, sr, -spin * 1.5, t + i * 2, 6), star(c, sr, -spin * 1.5, t + i * 2 + 2, 6), 0.045f, rgb, alpha);
				}
			}
		}
	}

	private static Vec3 star(Vec3 c, float r, double spin, int i, int points) {
		double a = spin + i * Math.PI * 2 / points;
		return c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
	}

	private static void ring(PoseStack.Pose pose, VertexConsumer vc, Vec3 c, float r, float width, int rgb, int alpha) {
		int segments = 48;
		for (int i = 0; i < segments; i++) {
			double a0 = i * Math.PI * 2 / segments, a1 = (i + 1) * Math.PI * 2 / segments;
			Vec3 in0 = c.add(Math.cos(a0) * (r - width / 2), 0, Math.sin(a0) * (r - width / 2));
			Vec3 out0 = c.add(Math.cos(a0) * (r + width / 2), 0, Math.sin(a0) * (r + width / 2));
			Vec3 in1 = c.add(Math.cos(a1) * (r - width / 2), 0, Math.sin(a1) * (r - width / 2));
			Vec3 out1 = c.add(Math.cos(a1) * (r + width / 2), 0, Math.sin(a1) * (r + width / 2));
			WorldFxRenderer.Shapes.ribbon(pose, vc, in0, out0, out1, in1, rgb, alpha, alpha, 0, 1);
		}
	}

	/** Un trait de lumière à plat, de a à b. */
	private static void segment(PoseStack.Pose pose, VertexConsumer vc, Vec3 a, Vec3 b, float width, int rgb, int alpha) {
		Vec3 d = b.subtract(a);
		Vec3 side = new Vec3(-d.z, 0, d.x).normalize().scale(width / 2);
		WorldFxRenderer.Shapes.ribbon(pose, vc, a.subtract(side), a.add(side), b.add(side), b.subtract(side), rgb, alpha, alpha, 0, 1);
	}
}
