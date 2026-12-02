package com.ajustor.mushoku.client.hud;

import com.ajustor.mushoku.client.config.ClientConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * L'éclat d'un grand sort : l'écran se teinte de la couleur de l'école et blanchit au cœur, puis
 * s'éclaircit en une seconde. Il suit le réglage des secousses (ceux qui les coupent n'aiment pas
 * non plus être éblouis).
 */
public final class ScreenFlash {
	private static float intensity;
	private static float previous;
	private static int color = 0xFFFFFF;

	private ScreenFlash() {
	}

	public static void add(int rgb, float strength) {
		if (strength <= 0) {
			return;
		}
		if (strength >= intensity) {
			color = rgb & 0xFFFFFF;
		}
		intensity = Math.min(1f, Math.max(intensity, strength));
		previous = intensity;
	}

	/** Pendant une grande incantation, le monde s'assombrit ; l'effet se dissipe lentement après. */
	public static void dim(float strength) {
		if (strength > 0) {
			dimTarget = Math.min(0.85f, Math.max(dimTarget, strength));
			dimHold = 14;
		}
	}

	private static float dimTarget;
	private static float dim;
	private static float dimPrevious;
	private static int dimHold;

	public static void tick() {
		previous = intensity;
		intensity *= 0.82f;
		if (intensity < 0.01f) {
			intensity = 0;
		}
		dimPrevious = dim;
		if (dimHold > 0) {
			dimHold--;
		} else {
			dimTarget *= 0.9f;
		}
		// L'ombre tombe en une seconde environ et se lève plus lentement.
		dim += (dimTarget - dim) * (dimTarget > dim ? 0.12f : 0.06f);
		if (dim < 0.005f && dimTarget < 0.005f) {
			dim = dimTarget = 0;
		}
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (!ClientConfig.get().cameraShake) {
			return;
		}
		float t = delta.getGameTimeDeltaPartialTick(false);
		int w = graphics.guiWidth(), h = graphics.guiHeight();
		float d = dimPrevious + (dim - dimPrevious) * t;
		if (d > 0) {
			// Un voile sombre, plus épais sur les bords (le ciel et le sol), comme un orage qui monte.
			graphics.fill(0, 0, w, h, (int) (d * 120) << 24 | 0x05040A);
			int band = h / 3;
			int edge = (int) (d * 150) << 24 | 0x05040A;
			graphics.fillGradient(0, 0, w, band, edge, 0x0005040A);
			graphics.fillGradient(0, h - band, w, h, 0x0005040A, edge);
		}
		if (intensity <= 0) {
			return;
		}
		float f = previous + (intensity - previous) * t;
		// La couleur de l'école sur tout l'écran, et un cœur blanc quand l'éclat est fort.
		int tint = (int) (f * 150) << 24 | color;
		graphics.fill(0, 0, w, h, tint);
		if (f > 0.4f) {
			int white = (int) ((f - 0.4f) / 0.6f * 170) << 24 | 0xFFFFFF;
			graphics.fill(0, 0, w, h, white);
		}
	}
}
