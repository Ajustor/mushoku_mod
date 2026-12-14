package com.ajustor.mushoku.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Au-dessus de l'inventaire, où en est le projectile qu'on tient : sa formation pendant l'incantation, puis sa
 * charge en pourcentage (100 % = puissance normale, sans limite). Chaque palier de 100 % remplit la
 * jauge une fois de plus ; la jauge s'empile en couleurs de plus en plus vives.
 */
public final class ChargeHud {
	private static final int BAR_WIDTH = 80;
	/** Sans nouvelles du serveur depuis ce temps, on cesse d'afficher. */
	private static final long TIMEOUT_MS = 500;

	private static float formed = -1;
	private static float charge;
	private static int color;
	private static long updated;

	private ChargeHud() {
	}

	/** La charge du projectile en main, telle que le serveur l'a dite (1 = juste lancé). */
	public static float charge() {
		return charge;
	}

	public static void update(float formed, float charge, int color) {
		ChargeHud.formed = formed;
		ChargeHud.charge = charge;
		ChargeHud.color = color;
		updated = System.currentTimeMillis();
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || formed < 0 || System.currentTimeMillis() - updated > TIMEOUT_MS) {
			return;
		}
		Font font = mc.font;
		int cx = graphics.guiWidth() / 2;
		// Au-dessus de la barre d'inventaire, des cœurs et de l'expérience.
		int y = graphics.guiHeight() - 84;
		boolean forming = formed < 0.97f && charge <= 1.001f;
		Component label;
		float fill;
		int full = 0xFF000000 | color;
		if (forming) {
			label = Component.translatable("hud.mushoku.forming", Math.round(formed * 100) + "%");
			fill = formed;
		} else if (charge < 1.01f) {
			// Prêt à partir : il attend en main, sans rien coûter, qu'on y verse du mana ou qu'on le lâche.
			label = Component.translatable("hud.mushoku.ready", mc.options.keyShift.getTranslatedKeyMessage());
			fill = 1;
		} else {
			label = Component.translatable("hud.mushoku.charge", Math.round(charge * 100) + "%");
			fill = charge - (float) Math.floor(charge);
		}
		int x = cx - BAR_WIDTH / 2;
		graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + 4, 0xA0000000);
		if (!forming && charge >= 2) {
			// Le palier déjà rempli reste en fond, plus sombre.
			graphics.fill(x, y, x + BAR_WIDTH, y + 3, darker(full));
		}
		graphics.fill(x, y, x + Math.round(BAR_WIDTH * fill), y + 3, forming ? 0xFFB8C8E0 : brighter(full, charge));
		graphics.text(font, label, cx - font.width(label) / 2, y + 6, forming ? 0xFFDDE6F0 : brighter(full, charge), false);
	}

	private static int darker(int argb) {
		int r = (argb >> 16 & 0xFF) / 2, g = (argb >> 8 & 0xFF) / 2, b = (argb & 0xFF) / 2;
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** Plus la charge monte, plus la couleur tire vers le blanc. */
	private static int brighter(int argb, float charge) {
		float w = Math.min(0.8f, (charge - 1) * 0.08f);
		int r = (int) ((argb >> 16 & 0xFF) * (1 - w) + 255 * w);
		int g = (int) ((argb >> 8 & 0xFF) * (1 - w) + 255 * w);
		int b = (int) ((argb & 0xFF) * (1 - w) + 255 * w);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}
}
