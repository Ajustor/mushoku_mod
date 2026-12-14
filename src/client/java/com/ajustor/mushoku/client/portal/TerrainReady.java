package com.ajustor.mushoku.client.portal;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

import java.lang.reflect.Method;

/**
 * Le terrain autour de la caméra est-il affiché ? Le jeu et Sodium (qui le remplace pour dessiner le terrain)
 * le disent chacun à leur façon ; on demande au bon.
 */
final class TerrainReady {
	private static boolean looked;
	private static Method instance;
	private static Method sectionReady;
	private static Method complete;

	private TerrainReady() {
	}

	static boolean at(Minecraft mc, BlockPos camera) {
		if (!looked) {
			looked = true;
			if (FabricLoader.getInstance().isModLoaded("sodium")) {
				try {
					Class<?> renderer = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
					instance = renderer.getMethod("instanceNullable");
					sectionReady = renderer.getMethod("isSectionReady", int.class, int.class, int.class);
					complete = renderer.getMethod("isTerrainRenderComplete");
				} catch (ReflectiveOperationException e) {
					instance = null;
				}
			}
		}
		if (instance != null) {
			try {
				Object sodium = instance.invoke(null);
				if (sodium == null) {
					return false;
				}
				return (boolean) sectionReady.invoke(sodium, SectionPos.blockToSectionCoord(camera.getX()),
						SectionPos.blockToSectionCoord(camera.getY()), SectionPos.blockToSectionCoord(camera.getZ()))
						&& (boolean) complete.invoke(sodium);
			} catch (ReflectiveOperationException e) {
				return true;
			}
		}
		return mc.levelRenderer.isSectionCompiledAndVisible(camera, 0) && mc.levelRenderer.hasRenderedAllSections();
	}
}
