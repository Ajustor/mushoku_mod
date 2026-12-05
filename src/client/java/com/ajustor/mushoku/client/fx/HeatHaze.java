package com.ajustor.mushoku.client.fx;

import com.ajustor.mushoku.Mushoku;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.OptionalDouble;

/**
 * La déformation de l'air par la chaleur. Une fois le décor opaque dessiné, on en garde une copie (la
 * passe de rendu est coupée pour cela, voir {@code LevelRendererMixin}) ; les
 * effets de chaleur la redessinent ensuite par-dessus, décalée par un bruit qui ondule : l'air tremble
 * au-dessus des flammes et derrière les obus, comme dans l'anime.
 */
public final class HeatHaze {
	/** La copie de la scène, telle que les shaders la lisent (Sampler0). */
	public static final Identifier SCENE = Identifier.fromNamespaceAndPath(Mushoku.MOD_ID, "heat_haze_scene");

	private static final SceneTexture TEXTURE = new SceneTexture();
	private static TextureTarget copy;
	private static GpuSampler sampler;
	private static boolean registered;
	private static boolean wanted;
	/** Vrai une fois la copie remplie : avant, ou si le jeu ne passe jamais par la copie, on ne dessine rien. */
	private static boolean captured;

	private HeatHaze() {
	}

	/** Le filtre de lecture de la copie : lissé, sans répétition au bord de l'écran. */
	public static GpuSampler sampler() {
		if (sampler == null) {
			sampler = RenderSystem.getDevice().createSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR,
					FilterMode.LINEAR, 1, OptionalDouble.empty());
		}
		return sampler;
	}

	/**
	 * Demande une copie de la scène pour cette image. À appeler pendant la collecte, avant de soumettre
	 * un effet de chaleur. Renvoie faux tant que la copie n'a jamais été remplie (première image, ou rendu
	 * « Fabulous » qui ne passe pas par la copie) : on ne dessine alors pas la chaleur.
	 */
	public static boolean prepare() {
		Minecraft mc = Minecraft.getInstance();
		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		if (main == null || main.getColorTexture() == null) {
			return false;
		}
		if (!registered) {
			mc.getTextureManager().register(SCENE, TEXTURE);
			registered = true;
		}
		if (copy == null || copy.width != main.width || copy.height != main.height) {
			if (copy != null) {
				copy.destroyBuffers();
			}
			copy = new TextureTarget("Mushoku heat haze", main.width, main.height, main.getColorTexture().getFormat(), null);
			TEXTURE.show(copy);
			captured = false;
		}
		wanted = true;
		return captured;
	}

	/** Une copie est-elle demandée pour cette image ? */
	public static boolean pending() {
		return wanted && copy != null;
	}

	/** Copie la scène opaque. À appeler hors de toute passe de rendu. */
	public static void capture() {
		wanted = false;
		copy.copyColorFrom(Minecraft.getInstance().gameRenderer.mainRenderTarget());
		captured = true;
	}

	/** La copie, vue comme une texture du jeu. Elle appartient à la cible : on ne la libère jamais ici. */
	private static final class SceneTexture extends AbstractTexture {
		void show(RenderTarget target) {
			texture = target.getColorTexture();
			textureView = target.getColorTextureView();
			sampler = HeatHaze.sampler();
		}

		@Override
		public void close() {
		}
	}
}
