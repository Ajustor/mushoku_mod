package com.ajustor.mushoku.client.hud;

import com.ajustor.mushoku.client.config.ClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** La secousse de la caméra : forte à l'impact, elle s'amortit en une seconde environ. */
public final class CameraShake {
	private static float intensity;
	private static long start = System.nanoTime();

	private CameraShake() {
	}

	public static void add(float strength) {
		intensity = Math.min(1.5f, Math.max(intensity, 0) + strength);
	}

	public static void tick() {
		intensity *= 0.86f;
		if (intensity < 0.01f) {
			intensity = 0;
		}
	}

	public static void apply(PoseStack pose) {
		if (intensity <= 0 || !ClientConfig.get().cameraShake) {
			return;
		}
		double t = (System.nanoTime() - start) / 1e9;
		// Des sinus de fréquences sans rapport : un tremblement, pas une oscillation.
		float roll = (float) (Math.sin(t * 47) + Math.sin(t * 31) * 0.5) * intensity * 2.2f;
		float pitch = (float) (Math.sin(t * 39 + 1.3) + Math.sin(t * 23) * 0.5) * intensity * 1.6f;
		pose.rotateDegrees(Axis.ZP, roll);
		pose.rotateDegrees(Axis.XP, pitch);
	}
}
