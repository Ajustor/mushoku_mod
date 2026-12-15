package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.client.chant.ChantController;
import com.ajustor.mushoku.client.config.ClientConfig;
import com.ajustor.mushoku.client.voice.VoiceModels;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Le grimoire : la liste des sorts connus à gauche ; à droite, le sort choisi, sa maîtrise, sa chance
 * de partir sans incantation, et son incantation, qui s'écrit lettre à lettre comme sous la plume.
 * On y prépare le sort à lancer, on y règle la voix, et on y crée ses propres sorts.
 */
public class GrimoireScreen extends Screen {
	private static final int ROW = 14;
	private static final int LIST_W = 130;
	private static final int INK = 0xFFE8DCC0;
	private static final int DIM = 0xFF9A927E;
	private static final int PAGE = 0xF0201A14;
	/** Lettres écrites par tick. */
	private static final float WRITE_SPEED = 1.6f;

	private List<Spell> spells = List.of();
	private Spell shown;
	private int scroll;
	private float written;
	private Button prepare;
	private Button forget;
	private Button voice;

	public GrimoireScreen() {
		super(Component.translatable("grimoire.mushoku.title"));
	}

	private MagicData data() {
		return Minecraft.getInstance().player == null ? MagicData.DEFAULT : MagicState.get(Minecraft.getInstance().player);
	}

	private int left() {
		return width / 2 - 200;
	}

	private int top() {
		return Math.max(10, height / 2 - 110);
	}

	@Override
	protected void init() {
		MagicData data = data();
		spells = data.knownSpells();
		if (shown == null) {
			shown = data.spell(data.selected()).orElse(spells.isEmpty() ? null : spells.getFirst());
		}
		int right = left() + LIST_W + 12;
		int bottom = top() + 220;
		prepare = addRenderableWidget(Button.builder(Component.translatable("grimoire.mushoku.prepare"), b -> {
			if (shown != null) {
				ClientPlayNetworking.send(new MkNetwork.SelectSpell(shown.id()));
			}
		}).bounds(right, bottom - 22, 80, 20).build());
		forget = addRenderableWidget(Button.builder(Component.translatable("grimoire.mushoku.forget"), b -> {
			if (shown != null && shown.custom()) {
				ClientPlayNetworking.send(new MkNetwork.ForgetSpell(shown.id()));
				shown = null;
				rebuildWidgets();
			}
		}).bounds(right + 84, bottom - 22, 70, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("grimoire.mushoku.create"),
				b -> minecraft.gui.setScreen(new SpellCreatorScreen(this))).bounds(right + 158, bottom - 22, 100, 20).build());
		voice = addRenderableWidget(Button.builder(voiceLabel(), b -> toggleVoice())
				.bounds(left(), bottom - 22, LIST_W - 24, 20).build());
		addRenderableWidget(Button.builder(Component.literal("⚙"), b -> minecraft.gui.setScreen(new OptionsScreen(this)))
				.tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("options.mushoku.title")))
				.bounds(left() + LIST_W - 20, bottom - 22, 20, 20).build());
		// Transcrire le sort montré sur un parchemin vierge, pour le donner à un autre.
		addRenderableWidget(Button.builder(Component.translatable("scroll.mushoku.transcribe"), b -> {
			if (shown != null) {
				ClientPlayNetworking.send(new MkNetwork.TranscribeSpell(shown.id()));
			}
		}).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("scroll.mushoku.transcribe_hint",
				(int) com.ajustor.mushoku.magic.Transcription.MIN_MASTERY)))
				.bounds(left() + 400 - 64 - 4 - 72, top() - 2, 72, 16).build());
		// Les sorts abîment-ils le terrain ? Le bouton montre le choix et le bascule.
		Button terrain = addRenderableWidget(Button.builder(terrainLabel(com.ajustor.mushoku.client.MushokuClient.spareTerrain(minecraft)), b -> {
			boolean spare = !com.ajustor.mushoku.client.MushokuClient.spareTerrain(minecraft);
			ClientPlayNetworking.send(new MkNetwork.SpareTerrain(spare));
			b.setMessage(terrainLabel(spare));
		}).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("terrain.mushoku.hint")))
				.bounds(left() + 400 - 64 - 4 - 72 - 4 - 92, top() - 2, 92, 16).build());
		terrain.active = minecraft.player != null;
		addRenderableWidget(Button.builder(Component.translatable("wheel.mushoku.button"),
				b -> minecraft.gui.setScreen(new com.ajustor.mushoku.client.wheel.WheelConfigScreen(this)))
				.tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("wheel.mushoku.config")))
				.bounds(left() + 400 - 64, top() - 2, 64, 16).build());
		refreshButtons();
	}

	private Component voiceLabel() {
		boolean on = ClientConfig.get().voice;
		return Component.translatable(on ? "grimoire.mushoku.voice_on" : "grimoire.mushoku.voice_off");
	}

	/** Active la voix ; la première fois, télécharge le modèle de la langue. */
	private void toggleVoice() {
		ClientConfig config = ClientConfig.get();
		config.voice = !config.voice;
		ClientConfig.save();
		VoiceModels.Lang lang = ChantController.voiceLang();
		if (config.voice && VoiceModels.installed(lang).isEmpty() && VoiceModels.downloading == null) {
			VoiceModels.download(lang).thenRun(() -> com.ajustor.mushoku.client.voice.VoiceRecognizer.preload(lang));
		} else if (config.voice) {
			com.ajustor.mushoku.client.voice.VoiceRecognizer.preload(lang);
		}
		voice.setMessage(voiceLabel());
	}

	private void refreshButtons() {
		prepare.active = shown != null && !shown.id().equals(data().selected());
		forget.visible = shown != null && shown.custom();
	}

	@Override
	public void tick() {
		written += WRITE_SPEED;
		MagicData data = data();
		if (data.knownSpells().size() != spells.size()) {
			rebuildWidgets();
		}
		refreshButtons();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int x0 = left(), y0 = top();
		graphics.fill(x0 - 6, y0 - 6, x0 + 406, y0 + 226, PAGE);
		graphics.outline(x0 - 6, y0 - 6, 412, 232, 0xFF6B5A3A);
		super.extractRenderState(graphics, mouseX, mouseY, a);
		MagicData data = data();
		graphics.text(font, title, x0, y0, 0xFFFFD35C, false);
		graphics.text(font, Component.translatable("grimoire.mushoku.race", data.race().displayName(),
				Math.round(data.maxMana()), Math.round(data.silentAptitude())), x0, y0 + 11, DIM, false);
		// La liste.
		int listTop = y0 + 26;
		int rows = (190 - 26 - 24) / ROW;
		if (spells.isEmpty()) {
			graphics.textWithWordWrap(font, Component.translatable("grimoire.mushoku.empty"), x0, listTop, LIST_W, DIM, false);
		}
		for (int i = 0; i < rows && i + scroll < spells.size(); i++) {
			Spell spell = spells.get(i + scroll);
			int y = listTop + i * ROW;
			boolean over = mouseX >= x0 && mouseX < x0 + LIST_W && mouseY >= y && mouseY < y + ROW;
			if (spell.equals(shown) || over) {
				graphics.fill(x0 - 2, y - 2, x0 + LIST_W, y + ROW - 2, spell.equals(shown) ? 0x60FFD35C : 0x30FFFFFF);
			}
			graphics.fill(x0, y + 2, x0 + 4, y + 6, spell.element().color());
			if (spell.secondary() != null) {
				graphics.fill(x0, y + 4, x0 + 4, y + 6, spell.secondary().color());
			}
			String name = font.plainSubstrByWidth(spell.displayName().getString(), LIST_W - 22);
			graphics.text(font, name, x0 + 8, y, spell.id().equals(data.selected()) ? 0xFFFFD35C : INK, false);
			if (data.mastery(spell.id()) >= MagicData.SILENT_THRESHOLD) {
				graphics.text(font, "◆", x0 + LIST_W - 10, y, 0xFFC890FF, false);
			}
		}
		if (shown != null) {
			details(graphics, data, shown, x0 + LIST_W + 12, y0 + 26);
		}
	}

	private void details(GuiGraphicsExtractor graphics, MagicData data, Spell spell, int x, int y) {
		int w = 258;
		graphics.text(font, spell.displayName().copy().withColor(spell.element().color()), x, y, 0xFFFFFFFF, false);
		graphics.text(font, Component.translatable("grimoire.mushoku.school", spell.secondary() != null
				? Component.translatable("create.mushoku.sheet.fused_school", spell.element().displayName(), spell.secondary().displayName())
				: spell.element().displayName(),
				spell.rank().displayName()), x, y + 11, DIM, false);
		graphics.text(font, Component.translatable("grimoire.mushoku.cost", Math.round(spell.manaCost()),
				String.format("%.1f", spell.cooldown() / 20f)), x, y + 21, 0xFF7FB2FF, false);
		// La maîtrise, et ce qu'elle permet.
		float mastery = data.mastery(spell.id());
		graphics.text(font, Component.translatable("grimoire.mushoku.mastery", Math.round(mastery)), x, y + 33, INK, false);
		graphics.fill(x + 80, y + 35, x + 80 + 120, y + 39, 0xFF3A3226);
		graphics.fill(x + 80, y + 35, x + 80 + Math.round(120 * mastery / MagicData.MAX_MASTERY), y + 39, 0xFFFFD35C);
		graphics.fill(x + 80 + Math.round(120 * MagicData.SILENT_THRESHOLD / MagicData.MAX_MASTERY), y + 33,
				x + 81 + Math.round(120 * MagicData.SILENT_THRESHOLD / MagicData.MAX_MASTERY), y + 41, 0xFFC890FF);
		float chance = data.silentChance(spell);
		graphics.text(font, chance > 0
				? Component.translatable("grimoire.mushoku.silent", Math.round(chance * 100))
				: Component.translatable("grimoire.mushoku.silent_locked", Math.round(MagicData.SILENT_THRESHOLD)),
				x, y + 45, 0xFFC890FF, false);
		// L'incantation, écrite à la plume.
		String text = ChantController.incantation(data, spell);
		int shownChars = Math.min(text.length(), (int) written);
		graphics.text(font, Component.translatable("grimoire.mushoku.incantation"), x, y + 60, DIM, false);
		String partial = text.substring(0, shownChars) + (shownChars < text.length() && ((int) written / 4) % 2 == 0 ? "_" : "");
		graphics.textWithWordWrap(font, Component.literal(partial).withColor(INK), x, y + 72, w, INK, false);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int x0 = left(), listTop = top() + 26;
		if (event.x() >= x0 && event.x() < x0 + LIST_W && event.y() >= listTop) {
			int i = (int) ((event.y() - listTop) / ROW) + scroll;
			if (i >= 0 && i < spells.size() && event.y() < listTop + ((190 - 26 - 24) / ROW) * ROW) {
				Spell clicked = spells.get(i);
				if (!clicked.equals(shown)) {
					shown = clicked;
					written = 0;
				} else if (doubleClick) {
					ClientPlayNetworking.send(new MkNetwork.SelectSpell(clicked.id()));
				}
				refreshButtons();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int rows = (190 - 26 - 24) / ROW;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, spells.size() - rows));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static Component terrainLabel(boolean spare) {
		return Component.translatable(spare ? "terrain.mushoku.button.spared" : "terrain.mushoku.button.damaged");
	}
}
