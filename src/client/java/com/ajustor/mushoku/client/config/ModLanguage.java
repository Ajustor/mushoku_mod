package com.ajustor.mushoku.client.config;

import com.ajustor.mushoku.Mushoku;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * La langue du mod, indépendante de celle du jeu : on peut jouer à Minecraft en anglais et réciter
 * ses incantations en français, ou l'inverse. Quand elle est imposée, on charge le fichier de langue
 * du mod et {@code ClientLanguageMixin} sert ses textes à la place de ceux de la langue du jeu.
 */
public final class ModLanguage {
	private static Map<String, String> override = Map.of();

	private ModLanguage() {
	}

	/** Le mod parle-t-il français ? */
	public static boolean french() {
		String setting = ClientConfig.get().language;
		if ("fr".equals(setting) || "en".equals(setting)) {
			return "fr".equals(setting);
		}
		return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("fr");
	}

	public static String lookup(String key) {
		return override.get(key);
	}

	/** Charge les textes de la langue imposée (rien en « auto »). */
	public static void load() {
		String setting = ClientConfig.get().language;
		String file = "fr".equals(setting) ? "fr_fr" : "en".equals(setting) ? "en_us" : null;
		if (file == null) {
			override = Map.of();
			return;
		}
		Map<String, String> texts = new HashMap<>();
		try (InputStream in = ModLanguage.class.getResourceAsStream("/assets/mushoku/lang/" + file + ".json")) {
			if (in != null) {
				Language.loadFromJson(in, texts::put);
			}
		} catch (IOException | RuntimeException e) {
			Mushoku.LOG.warn("Langue {} illisible", file, e);
		}
		override = Map.copyOf(texts);
	}

	/**
	 * Change de langue tout de suite : les textes déjà traduits sont gardés en cache par le jeu tant
	 * que la langue ne change pas ; on en installe donc une nouvelle (qui délègue à l'ancienne).
	 */
	public static void apply() {
		load();
		Language current = Language.getInstance();
		Language base = current instanceof Refresh refresh ? refresh.base : current;
		Language.inject(new Refresh(base));
	}

	private static final class Refresh extends Language {
		private final Language base;

		private Refresh(Language base) {
			this.base = base;
		}

		@Override
		public String getOrDefault(String key, String fallback) {
			return base.getOrDefault(key, fallback);
		}

		@Override
		public boolean has(String key) {
			return base.has(key);
		}

		@Override
		public boolean isDefaultRightToLeft() {
			return base.isDefaultRightToLeft();
		}

		@Override
		public FormattedCharSequence getVisualOrder(FormattedText text) {
			return base.getVisualOrder(text);
		}
	}
}
