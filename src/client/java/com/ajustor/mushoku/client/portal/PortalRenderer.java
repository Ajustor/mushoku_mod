package com.ajustor.mushoku.client.portal;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.client.mixin.RenderPipelinesAccessor;
import com.ajustor.mushoku.client.mixin.RenderTypeAccessor;
import com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Dessine les passages : l'ellipse dressée, sa fenêtre sur l'autre côté (voir {@link PortalViews}) ou son
 * voile, et, pendant la charge, la boule de magie qui se concentre puis s'élargit d'un coup en passage.
 */
public final class PortalRenderer {
	private static final RenderType WINDOW = create("window", 0, true, BlendFunction.TRANSLUCENT);
	private static final RenderType VEIL = create("veil", 1, false, BlendFunction.TRANSLUCENT);
	private static final RenderType ORB = create("orb", 2, false, BlendFunction.LIGHTNING);
	/** Juste après la bascule, la copie de l'autre côté couvre l'écran, le temps que la salle s'affiche. */
	private static final RenderType COVER = create("cover", 3, true, BlendFunction.TRANSLUCENT);
	/** La durée de l'ouverture, en ticks : la boule s'élargit d'un coup, avec un léger rebond. */
	private static final float OPENING = 7f;

	private PortalRenderer() {
	}

	public static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(PortalRenderer::render);
	}

	private static RenderType create(String name, int mode, boolean view, BlendFunction blend) {
		Identifier shader = Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "core/portal");
		RenderPipeline.Builder builder = RenderPipeline.builder();
		if (view) {
			builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
		}
		RenderPipeline pipeline = builder
				.withLocation(Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "pipeline/portal_" + name))
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withShaderDefine("MODE", mode)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, mode != 2))
				.withColorTargetState(new ColorTargetState(blend))
				.withCull(false)
				.build();
		RenderPipelinesAccessor.mushoku$pipelines().put(pipeline.getLocation(), pipeline);
		RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline);
		if (view) {
			setup.withTexture("Sampler0", PortalViews.TEXTURE_ID, PortalViews::sampler);
		}
		return RenderTypeAccessor.mushoku$create(Mushoku.MOD_ID + "_portal_" + name, setup.createRenderSetup());
	}

	private static void render(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PoseStack poses = context.poseStack();
		if (PortalViews.covering()) {
			var cam = context.levelState().cameraRenderState;
			Vec3 ahead = new Vec3(new org.joml.Vector3f(0, 0, -1).rotate(cam.orientation)).scale(0.3);
			context.submitNodeCollector().submitCustomGeometry(poses, COVER, (pose, vc) -> billboard(pose, vc, ahead, 3f, 0xFFFFFF, cam));
		}
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof DungeonPortalEntity portal)) {
				continue;
			}
			int rgb = portal.rank().color();
			Vec3 base = portal.position().subtract(camera);
			Vec3 lateral = Vec3.atLowerCornerOf(portal.facing().getCounterClockWise().getUnitVec3i());
			float age = portal.tickCount + partial;
			if (portal.state() == DungeonPortalEntity.CHARGING) {
				// La boule grossit pendant la charge, et palpite de plus en plus vite.
				float t = Math.min(1, age / DungeonPortalEntity.CHARGE_TICKS);
				float size = 0.15f + 0.45f * t + 0.05f * (float) Math.sin(age * (0.3 + t * 0.9));
				Vec3 heart = base.add(0, DungeonPortalEntity.HEIGHT / 2, 0);
				context.submitNodeCollector().submitCustomGeometry(poses, ORB, (pose, vc) -> billboard(pose, vc, heart, size, rgb,
						context.levelState().cameraRenderState));
				continue;
			}
			float since = age - portal.openedAt();
			float open = since >= OPENING ? 1 : easeOutBack(Math.max(0, since) / OPENING);
			float w = DungeonPortalEntity.WIDTH * open, h = DungeonPortalEntity.HEIGHT * open;
			Vec3 center = base.add(0, DungeonPortalEntity.HEIGHT / 2, 0);
			RenderType type = PortalViews.shown() == portal.getId() ? WINDOW : VEIL;
			float reveal = Math.min(1, Math.max(0, since - 2) / 10f);
			context.submitNodeCollector().submitCustomGeometry(poses, type, (pose, vc) -> quad(pose, vc, center, lateral, w, h, rgb, reveal));
		}
	}

	private static float easeOutBack(float t) {
		float c1 = 1.9f, c3 = c1 + 1;
		float x = t - 1;
		return 1 + c3 * x * x * x + c1 * x * x;
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer vc, Vec3 center, Vec3 lateral, float w, float h, int rgb, float open) {
		Matrix4f m = pose.pose();
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, a = Math.round(open * 255);
		Vec3 half = lateral.scale(w / 2);
		float hy = h / 2;
		vertex(vc, m, center.subtract(half).add(0, -hy, 0), 0, 0, r, g, b, a);
		vertex(vc, m, center.add(half).add(0, -hy, 0), 1, 0, r, g, b, a);
		vertex(vc, m, center.add(half).add(0, hy, 0), 1, 1, r, g, b, a);
		vertex(vc, m, center.subtract(half).add(0, hy, 0), 0, 1, r, g, b, a);
	}

	private static void billboard(PoseStack.Pose pose, VertexConsumer vc, Vec3 at, float size, int rgb,
			net.minecraft.client.renderer.state.level.CameraRenderState camera) {
		Matrix4f m = pose.pose();
		org.joml.Vector3f right = new org.joml.Vector3f(size, 0, 0).rotate(camera.orientation);
		org.joml.Vector3f up = new org.joml.Vector3f(0, size, 0).rotate(camera.orientation);
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		Vec3 rv = new Vec3(right.x, right.y, right.z), uv = new Vec3(up.x, up.y, up.z);
		vertex(vc, m, at.subtract(rv).subtract(uv), 0, 0, r, g, b, 255);
		vertex(vc, m, at.add(rv).subtract(uv), 1, 0, r, g, b, 255);
		vertex(vc, m, at.add(rv).add(uv), 1, 1, r, g, b, 255);
		vertex(vc, m, at.subtract(rv).add(uv), 0, 1, r, g, b, 255);
	}

	private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, float u, float v, int r, int g, int b, int a) {
		vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setUv(u, v).setColor(r, g, b, a);
	}
}
