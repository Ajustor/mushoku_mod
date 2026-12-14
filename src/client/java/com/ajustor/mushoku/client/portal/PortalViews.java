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
	/** La dernière vue montrée, et celle qui couvre l'écran juste après la bascule. */
	private static View last;
	private static View cover;
	/** Vrai si l'image de cette image du jeu est la couverture plein écran. */
	private static boolean covering;
	/** Les images d'affilée où la salle semblait prête : on attend d'en être sûr avant de découvrir. */
	private static int settled;

	private PortalViews() {
	}

	/** La copie d'un passage et les blocs qu'on en voit (ceux qui touchent l'air). */
	private record View(PortalSnapshot snapshot, List<Piece> pieces) {
	}

	/** Un bloc de la copie, tel que le jeu sait le dessiner : ses voisins et sa lumière viennent de la copie. */
	private static final class Piece extends MovingBlockRenderState {
		private final PortalSnapshot snapshot;
		private final boolean skyAsBlock;
		/** Ses faces, éclairées, calculées une fois pour toutes (voir {@link #bake}). */
		private List<Face> faces;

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

	/** Une face de bloc toute prête : la forme, la lumière et la couleur déjà calculées. */
	private record Face(float x, float y, float z, net.minecraft.client.resources.model.geometry.BakedQuad quad,
			com.mojang.blaze3d.vertex.QuadInstance instance, net.minecraft.client.renderer.chunk.ChunkSectionLayer layer) {
	}

	/**
	 * Calcule une fois les faces d'un bloc de la copie : c'est le plus coûteux (faces cachées, ombrage, teintes).
	 * Ensuite, chaque image ne fait que les recopier.
	 */
	private static List<Face> bake(Minecraft mc, Piece piece) {
		if (piece.faces != null) {
			return piece.faces;
		}
		List<Face> faces = new ArrayList<>();
		var renderer = new net.minecraft.client.renderer.block.ModelBlockRenderer(mc.options.ambientOcclusion().get(), false, mc.getBlockColors());
		var model = mc.getModelManager().getBlockStateModelSet().get(piece.blockState);
		renderer.tesselateBlock((x, y, z, quad, instance) -> {
			var copy = new com.mojang.blaze3d.vertex.QuadInstance();
			for (int v = 0; v < 4; v++) {
				copy.setColor(v, instance.getColor(v));
				copy.setLightCoords(v, instance.getLightCoords(v));
			}
			copy.setOverlayCoords(instance.overlayCoords());
			faces.add(new Face(x, y, z, quad, copy, quad.materialInfo().layer()));
		}, 0, 0, 0, piece, piece.blockPos, piece.blockState, model, piece.blockState.getSeed(piece.randomSeedPos));
		piece.faces = faces;
		return faces;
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
		last = cover = null;
	}

	/** Juste après la bascule : la copie de l'autre côté, qu'on regardait, couvre l'écran le temps que la salle s'affiche. */
	static void coverWithLastView() {
		cover = last;
		settled = 0;
	}

	/** Vrai si, cette image-ci, la copie couvre l'écran (voir {@link PortalRenderer}). */
	public static boolean covering() {
		return covering;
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
	/**
	 * L'œil est-il dans le passage, ou juste au-delà ? On le franchit : le serveur va nous faire basculer, et
	 * d'ici là (même si le jeu fige un instant), on ne doit plus voir que l'autre côté.
	 */
	private static boolean inside(DungeonPortalEntity portal, Vec3 camera) {
		Vec3 rel = camera.subtract(portal.position());
		double depth = rel.dot(Vec3.atLowerCornerOf(portal.facing().getUnitVec3i()));
		double side = rel.dot(Vec3.atLowerCornerOf(portal.facing().getCounterClockWise().getUnitVec3i()));
		return depth > 0 && depth < 2.5 && Math.abs(side) < DungeonPortalEntity.WIDTH / 2 + 0.3 && rel.y > -0.5
				&& rel.y < DungeonPortalEntity.HEIGHT;
	}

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
			if (d < bestDistance && (rel.dot(Vec3.atLowerCornerOf(portal.facing().getUnitVec3i())) < 0.05 || inside(portal, camera))) {
				best = portal;
				bestDistance = d;
			}
		}
		return best;
	}

	/** Dessine, avant le monde, ce qu'on voit à travers le passage le plus proche. */
	/** Chaque image, quelques millisecondes pour préparer d'avance les faces des copies reçues. */
	private static void warm(Minecraft mc) {
		long until = System.nanoTime() + 2_500_000;
		for (View view : VIEWS.values()) {
			for (Piece piece : view.pieces()) {
				if (piece.faces == null) {
					bake(mc, piece);
					if (System.nanoTime() > until) {
						return;
					}
				}
			}
		}
	}

	public static void render(CameraRenderState camera) {
		shown = -1;
		covering = false;
		Minecraft mc = Minecraft.getInstance();
		warm(mc);
		ClientLevel level = mc.level;
		if (cover != null && PortalTransition.covering()) {
			if (TerrainReady.at(mc, BlockPos.containing(camera.pos)) && ++settled > 2) {
				// La salle est là : plus rien à couvrir.
				PortalTransition.uncover();
				cover = null;
			} else if (prepare(mc)) {
				// La copie est déjà dans les coordonnées de ce monde-ci : on la dessine à sa place.
				PoseStack pose = new PoseStack();
				pose.translate(-camera.pos.x, -camera.pos.y, -camera.pos.z);
				draw(mc, camera, cover, pose, null, false);
				covering = true;
				return;
			}
		}
		if (level == null || VIEWS.isEmpty()) {
			return;
		}
		VIEWS.keySet().removeIf(id -> !(level.getEntity(id) instanceof DungeonPortalEntity));
		DungeonPortalEntity portal = choose(level, camera.pos);
		if (portal == null) {
			return;
		}
		View view = VIEWS.get(portal.getId());
		last = view;
		boolean through = inside(portal, camera.pos);
		// Passage dans le dos (et pas tout près) : rien à voir au travers cette image-ci.
		Vec3 toPortal = portal.position().add(0, DungeonPortalEntity.HEIGHT / 2, 0).subtract(camera.pos);
		Vec3 look = new Vec3(new org.joml.Vector3f(0, 0, -1).rotate(camera.orientation));
		if (!through && toPortal.lengthSqr() > 9 && toPortal.normalize().dot(look) < 0.2) {
			return;
		}
		if (!prepare(mc)) {
			return;
		}
		Vec3 p = portal.position().subtract(camera.pos);
		Vec3 a = portal.dest();
		PoseStack pose = new PoseStack();
		pose.translate(p.x, p.y, p.z);
		pose.rotateDegrees(Axis.YP, 90 * portal.turns());
		pose.translate(-a.x, -a.y, -a.z);
		draw(mc, camera, view, pose, portal, !through);
		shown = portal.getId();
		// Dans le passage : l'autre côté couvre tout l'écran.
		covering = through;
	}

	/** Prépare l'image à part, à la taille de l'écran. */
	private static boolean prepare(Minecraft mc) {
		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTexture() == null) {
			return false;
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
		return true;
	}

	/**
	 * Dessine la copie dans l'image à part, ses blocs placés par {@code pose} (relative à la caméra). Avec un
	 * passage, on ne dessine que ce qu'on voit par son ouverture.
	 */
	private static void draw(Minecraft mc, CameraRenderState camera, View view, PoseStack pose, DungeonPortalEntity portal, boolean cull) {
		int sky = view.snapshot().sky();
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(),
				new Vector4f((sky >> 16 & 255) / 255f, (sky >> 8 & 255) / 255f, (sky & 255) / 255f, 1f), target.getDepthTexture(), 0.0);

		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		try {
			modelView.mul(camera.viewRotationMatrix);
			// Un bloc d'en face, en x', se dessine ici en P + R⁻¹(x' − A) : derrière le passage, à sa place.
			STORAGE.setUseImprovedTransparency(false);
			Vec3 a = portal == null ? Vec3.ZERO : portal.dest();
			// On ne dessine que les blocs qu'on voit par l'ouverture : la droite de l'œil au bloc doit passer
			// dans le passage (avec une marge d'un bloc, pour ceux qui le touchent presque).
			int turns = portal == null ? 0 : portal.turns();
			Vec3 f = portal == null ? Vec3.ZERO : Vec3.atLowerCornerOf(portal.facing().getUnitVec3i());
			Vec3 l = portal == null ? Vec3.ZERO : Vec3.atLowerCornerOf(portal.facing().getCounterClockWise().getUnitVec3i());
			Vec3 eye = portal == null ? Vec3.ZERO : camera.pos.subtract(portal.position());
			double eyeDepth = eye.dot(f), eyeSide = eye.dot(l);
			double halfWidth = DungeonPortalEntity.WIDTH / 2 + 1.2;
			List<Piece> visible = new ArrayList<>();
			for (Piece piece : view.pieces()) {
				if (portal == null || !cull) {
					visible.add(piece);
					continue;
				}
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
				visible.add(piece);
			}
			// Les faces toutes prêtes, recopiées couche par couche.
			for (var layer : net.minecraft.client.renderer.chunk.ChunkSectionLayer.values()) {
				net.minecraft.client.renderer.rendertype.RenderType type = switch (layer) {
					case SOLID -> net.minecraft.client.renderer.rendertype.RenderTypes.solidMovingBlock();
					case CUTOUT -> net.minecraft.client.renderer.rendertype.RenderTypes.cutoutMovingBlock();
					case TRANSLUCENT -> net.minecraft.client.renderer.rendertype.RenderTypes.translucentMovingBlock();
				};
				STORAGE.submitCustomGeometry(pose, type, (base, vc) -> {
					PoseStack at = new PoseStack();
					at.mulPose(base.pose());
					for (Piece piece : visible) {
						List<Face> faces = bake(mc, piece);
						if (faces.isEmpty()) {
							continue;
						}
						at.pushPose();
						at.translate(piece.blockPos.getX(), piece.blockPos.getY(), piece.blockPos.getZ());
						for (Face face : faces) {
							if (face.layer() == layer) {
								at.pushPose();
								at.translate(face.x(), face.y(), face.z());
								vc.putBakedQuad(at.last(), face.quad(), face.instance());
								at.popPose();
							}
						}
						at.popPose();
					}
				});
			}
			FeatureRenderDispatcher dispatcher = mc.gameRenderer.featureRenderDispatcher();
			try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(STORAGE);
					RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Mushoku portal view",
							target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				RenderSystem.bindDefaultUniforms(pass);
				FeatureRenderDispatcher.renderAllFeatures(pass, frame);
			}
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
