package com.ajustor.mushoku.client.portal;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/**
 * Le passage d'un monde à l'autre par un portail, sans écran de chargement : le jeu attend l'autre côté
 * (déjà chargé au serveur, il arrive vite) pendant que l'écran baigne dans la lueur du passage, qui se
 * dissipe dès que le monde est là.
 */
public final class PortalTransition {
	/** Au-delà, l'annonce est trop vieille : un changement de monde ordinaire garde son écran. */
	private static final long WINDOW_MS = 4000;
	private static final float FADE_TICKS = 10;

	private static long announcedAt = -WINDOW_MS;
	private static int color = 0xFFFFFF;
	/** Vrai entre l'annonce et l'arrivée du monde d'en face. */
	private static boolean waiting;
	private static float fade;
	private static float previousFade;

	private PortalTransition() {
	}

	public static void announce(int rgb) {
		announcedAt = Util.getMillis();
		color = rgb & 0xFFFFFF;
		waiting = true;
		fade = previousFade = 1;
	}

	/** Le changement de monde en cours vient-il d'un passage ? Alors on ne montre pas l'écran de chargement. */
	public static boolean seamless() {
		return waiting && Util.getMillis() - announcedAt < WINDOW_MS;
	}

	/** Après la bascule : jusque-là, les morceaux de monde s'affichent d'un coup, sans fondu. */
	private static long instantUntil;
	/** Après la bascule : jusque-là (au plus), la copie de l'autre côté couvre l'écran, le temps que la salle s'affiche. */
	private static long coverUntil;
	private static boolean covered;

	/** Le client a repris un monde déjà prêt : rien à masquer, la lueur s'efface aussitôt. */
	public static void swapped() {
		waiting = false;
		fade = previousFade = 0;
		long now = Util.getMillis();
		instantUntil = now + 3000;
		coverUntil = now + 1500;
		covered = true;
		PortalViews.coverWithLastView();
	}

	/** Les morceaux de monde du nouveau monde s'affichent sans fondu (ils étaient déjà là, de l'autre côté du passage). */
	public static boolean instantSections() {
		return Util.getMillis() < instantUntil;
	}

	/** Faut-il encore couvrir l'écran de la copie ? Jusqu'à ce que la salle soit affichée, ou une seconde au plus. */
	public static boolean covering() {
		if (covered && Util.getMillis() > coverUntil) {
			covered = false;
		}
		return covered;
	}

	public static void uncover() {
		covered = false;
	}

	public static void tick(Minecraft mc) {
		previousFade = fade;
		if (waiting) {
			boolean loaded = mc.getConnection() != null && mc.getConnection().hasClientLoaded();
			if (loaded && Util.getMillis() - announcedAt > 150 || Util.getMillis() - announcedAt > WINDOW_MS + 2000) {
				waiting = false;
			}
			return;
		}
		fade = Math.max(0, fade - 1 / FADE_TICKS);
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		float f = previousFade + (fade - previousFade) * delta.getGameTimeDeltaPartialTick(false);
		if (f <= 0) {
			return;
		}
		int w = graphics.guiWidth(), h = graphics.guiHeight();
		// Le cœur blanchi de la lueur du passage, teinté de son rang ; les bords plus colorés.
		int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
		int core = (r + 255 * 2) / 3 << 16 | (g + 255 * 2) / 3 << 8 | (b + 255 * 2) / 3;
		int a = (int) (Math.min(1, f) * 255);
		graphics.fill(0, 0, w, h, a << 24 | core);
		int band = h / 3;
		graphics.fillGradient(0, 0, w, band, a << 24 | color, core);
		graphics.fillGradient(0, h - band, w, h, core, a << 24 | color);
	}
}
