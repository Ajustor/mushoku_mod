package com.ajustor.mushoku.client.portal;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity;
import com.ajustor.mushoku.dungeon.portal.PortalSnapshot;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Ce qu'on voit à travers les passages. Avant que le jeu ne dessine le monde, on dessine, dans une image à
 * part, la copie de l'autre côté ({@link PortalSnapshot}) telle qu'on la verrait si elle était posée derrière
 * le passage : même caméra, même projection, les blocs d'en face ramenés ici. Le passage relit ensuite cette
 * image pixel pour pixel (voir {@link PortalRenderer}) : on voit au travers, en perspective, comme par une
 * fenêtre.
 */
public final class PortalViews {
	public static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "portal_view");
	/** Au-delà, on ne dessine plus ce qu'il y a derrière : le passage n'est qu'un voile. */
	private static final double MAX_DISTANCE = 40;

	private static final Map<Integer, View> VIEWS = new HashMap<>();
	private static final ViewTexture TEXTURE = new ViewTexture();
	private static final SubmitNodeStorage STORAGE = new SubmitNodeStorage();
	private static TextureTarget target;
	private static GpuSampler sampler;
	private static boolean registered;
	/** Le passage dont l'image est à jour pour cette image du jeu (son identifiant d'entité), ou -1. */
	private static int shown = -1;

	private PortalViews() {
	}

	/** La copie d'un passage et les blocs qu'on en voit (ceux qui touchent l'air). */
	private record View(PortalSnapshot snapshot, List<Piece> pieces) {
	}

	/** Un bloc de la copie, tel que le jeu sait le dessiner : ses voisins et sa lumière viennent de la copie. */
	private static final class Piece extends MovingBlockRenderState {
		private final PortalSnapshot snapshot;
		private final boolean skyAsBlock;

		Piece(PortalSnapshot snapshot, BlockPos pos, BlockState state, Holder<Biome> biome, boolean skyAsBlock) {
			this.snapshot = snapshot;
			this.skyAsBlock = skyAsBlock;
			this.blockPos = pos;
			this.randomSeedPos = pos;
			this.blockState = state;
			this.biome = biome;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return snapshot.state(pos);
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			if (skyAsBlock) {
				// Ici, le ciel n'éclaire pas (les abîmes n'en ont pas) : la lumière du jour d'en face passe pour celle des blocs.
				return layer == LightLayer.BLOCK ? Math.max(snapshot.blockLight(pos), snapshot.skyLight(pos)) : 0;
			}
			return layer == LightLayer.BLOCK ? snapshot.blockLight(pos) : snapshot.skyLight(pos);
		}
	}

	public static void receive(int entity, PortalSnapshot snapshot) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		Holder<Biome> plains = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
		boolean skyAsBlock = !level.dimensionType().hasSkyLight();
		List<Piece> pieces = new ArrayList<>();
		BlockPos o = snapshot.origin();
		BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
		for (BlockPos pos : BlockPos.betweenClosed(o, o.offset(snapshot.sizeX() - 1, snapshot.sizeY() - 1, snapshot.sizeZ() - 1))) {
			BlockState state = snapshot.state(pos);
			if (state.isAir() || state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) {
				continue;
			}
			boolean exposed = false;
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
				n.setWithOffset(pos, d);
				if (!snapshot.contains(n) || !snapshot.state(n).isSolidRender()) {
					exposed = true;
					break;
				}
			}
			if (exposed) {
				pieces.add(new Piece(snapshot, pos.immutable(), state, plains, skyAsBlock));
			}
		}
		VIEWS.put(entity, new View(snapshot, pieces));
	}

	public static void clear() {
		VIEWS.clear();
		shown = -1;
	}

	/** Le passage dont l'image vient d'être dessinée, ou -1 : les autres ne montrent qu'un voile. */
	public static int shown() {
		return shown;
	}

	public static GpuSampler sampler() {
		if (sampler == null) {
			sampler = RenderSystem.getDevice().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR,
					FilterMode.LINEAR, 1, OptionalDouble.empty());
		}
		return sampler;
	}

	/** Le passage ouvert le plus proche qu'on regarde de face, s'il y en a un et si l'on connaît l'autre côté. */
	private static DungeonPortalEntity choose(ClientLevel level, Vec3 camera) {
		DungeonPortalEntity best = null;
		double bestDistance = MAX_DISTANCE * MAX_DISTANCE;
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof DungeonPortalEntity portal) || portal.state() != DungeonPortalEntity.OPEN || !VIEWS.containsKey(portal.getId())) {
				continue;
			}
			Vec3 rel = camera.subtract(portal.position());
			double d = rel.lengthSqr();
			// On ne voit l'autre côté que d'en face : de dos, le passage n'est qu'un voile.
			if (d < bestDistance && rel.dot(Vec3.atLowerCornerOf(portal.facing().getUnitVec3i())) < 0.05) {
				best = portal;
				bestDistance = d;
			}
		}
		return best;
	}

	/** Dessine, avant le monde, ce qu'on voit à travers le passage le plus proche. */
	public static void render(CameraRenderState camera) {
		shown = -1;
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || VIEWS.isEmpty()) {
			return;
		}
		VIEWS.keySet().removeIf(id -> !(level.getEntity(id) instanceof DungeonPortalEntity));
		DungeonPortalEntity portal = choose(level, camera.pos);
		if (portal == null) {
			return;
		}
		View view = VIEWS.get(portal.getId());
		// Passage dans le dos (et pas tout près) : rien à voir au travers cette image-ci.
		Vec3 toPortal = portal.position().add(0, DungeonPortalEntity.HEIGHT / 2, 0).subtract(camera.pos);
		Vec3 look = new Vec3(new org.joml.Vector3f(0, 0, -1).rotate(camera.orientation));
		if (toPortal.lengthSqr() > 9 && toPortal.normalize().dot(look) < 0.2) {
			return;
		}
		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTexture() == null) {
			return;
		}
		if (!registered) {
			mc.getTextureManager().register(TEXTURE_ID, TEXTURE);
			registered = true;
		}
		if (target == null || target.width != main.width || target.height != main.height) {
			if (target != null) {
				target.destroyBuffers();
			}
			target = new TextureTarget("Mushoku portal view", main.width, main.height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
			TEXTURE.show(target);
		}
		int sky = view.snapshot().sky();
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(),
				new Vector4f((sky >> 16 & 255) / 255f, (sky >> 8 & 255) / 255f, (sky & 255) / 255f, 1f), target.getDepthTexture(), 0.0);

		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		try {
			modelView.mul(camera.viewRotationMatrix);
			// Un bloc d'en face, en x', se dessine ici en P + R⁻¹(x' − A) : derrière le passage, à sa place.
			Vec3 p = portal.position().subtract(camera.pos);
			Vec3 a = portal.dest();
			PoseStack pose = new PoseStack();
			pose.translate(p.x, p.y, p.z);
			pose.rotateDegrees(Axis.YP, 90 * portal.turns());
			pose.translate(-a.x, -a.y, -a.z);
			STORAGE.setUseImprovedTransparency(false);
			// On ne dessine que les blocs qu'on voit par l'ouverture : la droite de l'œil au bloc doit passer
			// dans le passage (avec une marge d'un bloc, pour ceux qui le touchent presque).
			int turns = portal.turns();
			Vec3 f = Vec3.atLowerCornerOf(portal.facing().getUnitVec3i());
			Vec3 l = Vec3.atLowerCornerOf(portal.facing().getCounterClockWise().getUnitVec3i());
			Vec3 eye = camera.pos.subtract(portal.position());
			double eyeDepth = eye.dot(f), eyeSide = eye.dot(l);
			double halfWidth = DungeonPortalEntity.WIDTH / 2 + 1.2;
			for (Piece piece : view.pieces()) {
				// Le bloc, ramené ici, relativement au bas du passage.
				Vec3 b = DungeonPortalEntity.rotate(Vec3.atCenterOf(piece.blockPos).subtract(a), -turns);
				double depth = b.dot(f);
				if (depth < -0.9 || depth - eyeDepth <= 1e-3) {
					continue;
				}
				double t = -eyeDepth / (depth - eyeDepth);
				double side = eyeSide + t * (b.dot(l) - eyeSide);
				double up = eye.y + t * (b.y - eye.y);
				if (depth > 0.9 && (Math.abs(side) > halfWidth || up < -1.2 || up > DungeonPortalEntity.HEIGHT + 1.2)) {
					continue;
				}
				pose.pushPose();
				pose.translate(piece.blockPos.getX(), piece.blockPos.getY(), piece.blockPos.getZ());
				STORAGE.submitMovingBlock(pose, piece, 0);
				pose.popPose();
			}
			FeatureRenderDispatcher dispatcher = mc.gameRenderer.featureRenderDispatcher();
			try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(STORAGE);
					RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Mushoku portal view",
							target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				FeatureRenderDispatcher.renderAllFeatures(pass, frame);
			}
			shown = portal.getId();
		} finally {
			modelView.popMatrix();
		}
	}

	/** L'image de l'autre côté, vue comme une texture du jeu. Elle appartient à la cible : on ne la libère jamais ici. */
	private static final class ViewTexture extends AbstractTexture {
		void show(RenderTarget target) {
			texture = target.getColorTexture();
			textureView = target.getColorTextureView();
			sampler = PortalViews.sampler();
		}

		@Override
		public void close() {
		}
	}
}
