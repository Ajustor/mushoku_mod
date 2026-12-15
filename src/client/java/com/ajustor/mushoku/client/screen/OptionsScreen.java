package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.client.chant.ChantController;
import com.ajustor.mushoku.client.config.ClientConfig;
import com.ajustor.mushoku.client.config.ModLanguage;
import com.ajustor.mushoku.client.voice.VoiceModels;
import com.ajustor.mushoku.client.voice.VoiceRecognizer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Les réglages du mod : sa langue (textes, incantations et voix, sans toucher au reste du jeu), la
 * voix et le micro, la vitesse de récitation au clavier, les secousses de caméra. Ouvert depuis le
 * grimoire, ou depuis Mod Menu.
 */
public class OptionsScreen extends Screen {
	private static final int W = 240;
	private final Screen parent;
	private List<String> microphones = List.of();

	public OptionsScreen(Screen parent) {
		super(Component.translatable("options.mushoku.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ClientConfig config = ClientConfig.get();
		int x = width / 2 - W / 2;
		int y = Math.max(32, height / 2 - 80);

		addRenderableWidget(CycleButton.<String>builder(OptionsScreen::languageName, config.language)
				.withValues("auto", "fr", "en")
				.create(x, y, W, 20, Component.translatable("options.mushoku.language"), (b, value) -> {
					config.language = value;
					ClientConfig.save();
					ModLanguage.apply();
					fetchModel();
					rebuildWidgets();
				}));
		y += 24;
		addRenderableWidget(CycleButton.onOffBuilder(config.voice)
				.create(x, y, W, 20, Component.translatable("options.mushoku.voice"), (b, value) -> {
					config.voice = value;
					ClientConfig.save();
					fetchModel();
				}));
		y += 24;
		if (microphones.isEmpty()) {
			List<String> found = new ArrayList<>();
			found.add("");
			found.addAll(VoiceRecognizer.microphones());
			if (!config.microphone.isEmpty() && !found.contains(config.microphone)) {
				found.add(config.microphone);
			}
			microphones = found;
		}
		addRenderableWidget(CycleButton.<String>builder(this::microphoneName, config.microphone)
				.withValues(microphones)
				.create(x, y, W, 20, Component.translatable("options.mushoku.microphone"), (b, value) -> {
					config.microphone = value;
					ClientConfig.save();
				}));
		y += 24;
		addRenderableWidget(CycleButton.<Float>builder(
						speed -> Component.literal(Math.round(speed * 100) + " %"), snap(config.reciteSpeed))
				.withValues(0.5f, 0.75f, 1f, 1.25f, 1.5f)
				.create(x, y, W, 20, Component.translatable("options.mushoku.recite_speed"), (b, value) -> {
					config.reciteSpeed = value;
					ClientConfig.save();
				}));
		y += 24;
		addRenderableWidget(CycleButton.onOffBuilder(config.cameraShake)
				.create(x, y, W, 20, Component.translatable("options.mushoku.camera_shake"), (b, value) -> {
					config.cameraShake = value;
					ClientConfig.save();
				}));
		y += 34;
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(width / 2 - 75, Math.min(y + 14, height - 26), 150, 20).build());
	}

	/** La voix est active dans une langue dont on n'a pas le modèle : on le télécharge. */
	private static void fetchModel() {
		VoiceModels.Lang lang = ChantController.voiceLang();
		if (ClientConfig.get().voice && VoiceModels.installed(lang).isEmpty() && VoiceModels.downloading == null) {
			VoiceModels.download(lang).thenRun(() -> com.ajustor.mushoku.client.voice.VoiceRecognizer.preload(lang));
		}
	}

	private static float snap(float speed) {
		float best = 1f;
		for (float v : new float[]{0.5f, 0.75f, 1f, 1.25f, 1.5f}) {
			if (Math.abs(v - speed) < Math.abs(best - speed)) {
				best = v;
			}
		}
		return best;
	}

	private static Component languageName(String code) {
		return switch (code) {
			case "fr" -> Component.literal("Français");
			case "en" -> Component.literal("English");
			default -> Component.translatable("options.mushoku.language.auto");
		};
	}

	private Component microphoneName(String name) {
		if (name.isEmpty()) {
			return Component.translatable("options.mushoku.microphone.default");
		}
		// Les noms des périphériques sont souvent longs : on les coupe pour tenir dans le bouton.
		int room = W - 16 - font.width(Component.translatable("options.mushoku.microphone").getString() + ": ");
		String shown = name;
		while (shown.length() > 3 && font.width(shown + "…") > room) {
			shown = shown.substring(0, shown.length() - 1);
		}
		return Component.literal(shown.equals(name) ? name : shown + "…");
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int y = Math.max(32, height / 2 - 80);
		com.ajustor.mushoku.client.Ui.centered(graphics, font, title, width / 2, y - 20, 0xFFFFE0A0);
		VoiceModels.Lang lang = ChantController.voiceLang();
		Component status;
		int color;
		if (VoiceModels.downloading != null) {
			status = Component.translatable("options.mushoku.model.downloading", Math.round(VoiceModels.progress * 100));
			color = 0xFFFFD35C;
		} else if (VoiceModels.installed(lang).isPresent()) {
			status = Component.translatable("options.mushoku.model.ready");
			color = 0xFF8FE88F;
		} else {
			status = Component.translatable("options.mushoku.model.missing");
			color = 0xFF9090A0;
		}
		com.ajustor.mushoku.client.Ui.centered(graphics, font, status, width / 2, y + 5 * 24 + 4, color);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
