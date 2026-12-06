package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.magic.IncantationParser;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Créer un sort de toutes pièces : on écrit son incantation (et, si l'on veut, son nom), et l'écran
 * dit aussitôt ce que les esprits y entendent : l'école, la forme, la puissance, le coût. Ou ce qui
 * manque. Le serveur relit tout à la création.
 */
public class SpellCreatorScreen extends Screen {
	private static final int W = 300;
	private final Screen parent;
	private EditBox name;
	private MultiLineEditBox incantation;
	private Button create;
	private IncantationParser.Result preview;
	private Component serverMessage;
	private boolean serverSuccess;

	public SpellCreatorScreen(Screen parent) {
		super(Component.translatable("create.mushoku.title"));
		this.parent = parent;
	}

	private int left() {
		return width / 2 - W / 2;
	}

	@Override
	protected void init() {
		int top = 30;
		String oldName = name == null ? "" : name.getValue();
		String oldText = incantation == null ? "" : incantation.getValue();
		name = addRenderableWidget(new EditBox(font, left(), top + 12, W, 18, Component.translatable("create.mushoku.name")));
		name.setMaxLength(IncantationParser.MAX_NAME_LENGTH);
		name.setValue(oldName);
		name.setResponder(s -> update());
		incantation = addRenderableWidget(MultiLineEditBox.builder().setX(left()).setY(top + 46)
				.setPlaceholder(Component.translatable("create.mushoku.placeholder"))
				.build(font, W, 70, Component.translatable("create.mushoku.incantation")));
		incantation.setCharacterLimit(400);
		incantation.setValue(oldText);
		incantation.setValueListener(s -> update());
		create = addRenderableWidget(Button.builder(Component.translatable("create.mushoku.create"), b -> {
			ClientPlayNetworking.send(new MkNetwork.CreateSpell(name.getValue(), incantation.getValue()));
		}).bounds(left(), height - 28, W / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
				.bounds(left() + W / 2 + 2, height - 28, W / 2 - 2, 20).build());
		setInitialFocus(incantation);
		update();
	}

	private void update() {
		preview = IncantationParser.parse(incantation.getValue(), name.getValue());
		// La théorie qui manque, montrée tout de suite.
		if (preview instanceof IncantationParser.Success s && minecraft.player != null) {
			java.util.Optional<com.ajustor.mushoku.magic.Theory> missing = com.ajustor.mushoku.magic.Theory.missing(minecraft.player, s);
			if (missing.isPresent()) {
				preview = new IncantationParser.Failure("create.mushoku.error.theory", missing.get().title());
			}
		}
		create.active = preview instanceof IncantationParser.Success;
		serverMessage = null;
	}

	/** La réponse du serveur à la création. */
	public void result(boolean success, Component message) {
		serverSuccess = success;
		serverMessage = message;
		if (success) {
			incantation.setValue("");
			name.setValue("");
			serverMessage = message;
			serverSuccess = true;
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.fill(left() - 8, 8, left() + W + 8, height - 4, 0xF0201A14);
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int top = 30;
		com.ajustor.mushoku.client.Ui.centered(graphics, font, title, width / 2, 14, 0xFFFFD35C);
		graphics.text(font, Component.translatable("create.mushoku.name"), left(), top + 2, 0xFFE8DCC0, false);
		graphics.text(font, Component.translatable("create.mushoku.incantation"), left(), top + 36, 0xFFE8DCC0, false);
		int y = top + 122;
		if (preview instanceof IncantationParser.Success s) {
			graphics.text(font, Component.translatable("create.mushoku.preview", s.name()).withColor(s.element().color()),
					left(), y, 0xFFFFFFFF, false);
			graphics.text(font, Component.translatable("create.mushoku.preview_detail", s.element().displayName(),
					Component.translatable("form.mushoku." + s.form().getSerializedName()), s.power(), Math.round(s.manaCost()),
					s.words()), left(), y + 11, 0xFFB0B0B0, false);
		} else if (preview instanceof IncantationParser.Failure f) {
			graphics.textWithWordWrap(font, Component.translatable(f.key(), f.args()), left(), y, W, 0xFFFF8080, false);
		}
		if (serverMessage != null) {
			graphics.textWithWordWrap(font, serverMessage, left(), y + 26, W, serverSuccess ? 0xFF80FF80 : 0xFFFF8080, false);
		}
		graphics.textWithWordWrap(font, Component.translatable("create.mushoku.help"), left(), y + 44, W, 0xFF8A8270, false);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
