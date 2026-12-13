package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.client.Ui;
import com.ajustor.mushoku.magic.CustomSpell;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.IncantationParser;
import com.ajustor.mushoku.magic.SpellCreation;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.magic.SpellStats;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Créer un sort de toutes pièces, avec un grimoire annoté. On écrit l'incantation librement ; les mots
 * que les esprits entendent s'y colorent (invocation, école, forme, grandeur), ceux qu'ils écartent sont
 * barrés. À côté, la « lecture des esprits » explique chaque choix, et la fiche du sort dit ce qu'il fera :
 * dégâts, soin, protection ou purification, avec ses chiffres. Le serveur relit tout à la création.
 */
public class SpellCreatorScreen extends Screen {
	private static final int LINE = 9;
	private static final int GAP = 6;
	private static final int BG = 0xF0120E0A;
	private static final int PANEL = 0xFF1E1812;
	private static final int PANEL_BORDER = 0xFF3A3226;
	private static final int TEXT = 0xFFE8DCC0;
	private static final int MUTED = 0xFFA89E86;
	private static final int GOLD = 0xFFFFD35C;
	private static final int OK = 0xFF7CE08A;
	private static final int WARN = 0xFFF0B040;
	private static final int BAD = 0xFFFF7070;

	private static final int INVOCATION_FG = 0xFFFFD35C, INVOCATION_BG = 0xFF4A3A12;
	private static final int FORM_FG = 0xFF8CC8FF, FORM_BG = 0xFF1E2E40;
	private static final int POWER_FG = 0xFFF0C060, POWER_BG = 0xFF3A2E10;
	private static final int FUSION_FG = 0xFFE0A0FF, FUSION_BG = 0xFF3A1E48;
	private static final int DROPPED_FG = 0xFF9A8AA8, DROPPED_BG = 0xFF2A2230;
	private static final int PLAIN_FG = 0xFFE0E0E0;

	private final Screen parent;
	private EditBox name;
	private MultiLineEditBox incantation;
	private Button create;
	private IncantationParser.Reading reading;
	private IncantationParser.Result preview;
	private Optional<Component> refusal = Optional.empty();
	private Component serverMessage;
	private boolean serverSuccess;

	// La mise en page, recalculée à chaque init().
	private int left, panelWidth, leftWidth, right, rightWidth, boxTop, boxHeight;

	public SpellCreatorScreen(Screen parent) {
		super(Component.translatable("create.mushoku.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		panelWidth = Math.min(width - 16, 560);
		left = width / 2 - panelWidth / 2;
		rightWidth = Math.clamp(panelWidth * 2 / 5, 150, 210);
		leftWidth = panelWidth - rightWidth - 10;
		right = left + leftWidth + 10;
		int top = 20;
		boxTop = top + 32;
		boxHeight = Math.clamp(height / 5, 4 * LINE + 8, 8 * LINE + 8);

		String oldName = name == null ? "" : name.getValue();
		String oldText = incantation == null ? "" : incantation.getValue();
		int nameLabel = font.width(Component.translatable("create.mushoku.name")) + 6;
		name = addRenderableWidget(new EditBox(font, left + nameLabel, top, leftWidth - nameLabel, 16,
				Component.translatable("create.mushoku.name")));
		name.setMaxLength(IncantationParser.MAX_NAME_LENGTH);
		name.setValue(oldName);
		name.setResponder(s -> update());
		// Le texte du champ est invisible : on le redessine mot par mot, en couleur, par-dessus.
		incantation = addRenderableWidget(MultiLineEditBox.builder().setX(left).setY(boxTop)
				.setPlaceholder(Component.translatable("create.mushoku.placeholder"))
				.setTextColor(0x00FFFFFF).setTextShadow(false).setShowBackground(false).setShowDecorations(false)
				.build(font, leftWidth, boxHeight, Component.translatable("create.mushoku.incantation")));
		incantation.setCharacterLimit(400);
		incantation.setValue(oldText);
		incantation.setValueListener(s -> update());
		int buttonWidth = (rightWidth - 4) / 2;
		create = addRenderableWidget(Button.builder(Component.translatable("create.mushoku.create"), b ->
				ClientPlayNetworking.send(new MkNetwork.CreateSpell(name.getValue(), incantation.getValue())))
				.bounds(right, height - 26, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
				.bounds(right + buttonWidth + 4, height - 26, buttonWidth, 20).build());
		setInitialFocus(incantation);
		update();
	}

	private void update() {
		String text = incantation.getValue();
		reading = IncantationParser.read(text);
		preview = IncantationParser.parse(reading, text, name.getValue());
		refusal = preview instanceof IncantationParser.Success s && minecraft.player != null
				? SpellCreation.refusal(minecraft.player, s) : Optional.empty();
		create.active = preview instanceof IncantationParser.Success && refusal.isEmpty();
		serverMessage = null;
	}

	/** Remplace l'incantation (et le nom) : pour les tests, et pour préremplir l'écran. */
	public void fill(String spellName, String text) {
		name.setValue(spellName);
		incantation.setValue(text);
	}

	/** Le bouton « Créer » est-il actif ? */
	public boolean canCreate() {
		return create.active;
	}

	/** La réponse du serveur à la création. */
	public void result(boolean success, Component message) {
		if (success) {
			incantation.setValue("");
			name.setValue("");
		}
		serverSuccess = success;
		serverMessage = message;
	}

	// ---- Dessin -------------------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.fill(left - 6, 4, left + panelWidth + 6, height - 2, BG);
		// Le fond du champ, et les pastilles des mots reconnus, sous le texte.
		graphics.fill(left, boxTop, left + leftWidth, boxTop + boxHeight, 0xFF000000);
		graphics.outline(left, boxTop, leftWidth, boxHeight, incantation.isFocused() ? 0xFFFFFFFF : 0xFF8A8270);
		super.extractRenderState(graphics, mouseX, mouseY, a);
		Ui.centered(graphics, font, title, width / 2, 8, GOLD);
		graphics.text(font, Component.translatable("create.mushoku.name"), left, 24, TEXT, false);
		graphics.text(font, Component.translatable("create.mushoku.incantation"), left, boxTop - 10, TEXT, false);
		incantationText(graphics);
		int y = legend(graphics, boxTop + boxHeight + 3);
		lecture(graphics, y + 4, height - 6);
		sheet(graphics, 20, height - 30);
	}

	/** Les mots de l'incantation, colorés selon ce qu'ils sont pour les esprits. */
	private void incantationText(GuiGraphicsExtractor graphics) {
		String text = incantation.getValue();
		if (text.isEmpty()) {
			return;
		}
		int[] fg = new int[text.length()];
		int[] bg = new int[text.length()];
		boolean[] strike = new boolean[text.length()];
		java.util.Arrays.fill(fg, PLAIN_FG);
		for (IncantationParser.Word word : reading.words()) {
			int[] colors = colors(word);
			for (int i = word.token().start(); i < word.token().end(); i++) {
				fg[i] = colors[0];
				bg[i] = colors[1];
				strike[i] = !word.kept() && (word.role() == IncantationParser.Role.ELEMENT || word.role() == IncantationParser.Role.FORM);
			}
		}
		int x0 = left + 4;
		int y0 = boxTop + 4 - (int) incantation.scrollAmount();
		graphics.enableScissor(left + 1, boxTop + 1, left + leftWidth - 1, boxTop + boxHeight - 1);
		// Les lignes se coupent exactement comme dans le champ (même découpe, même largeur).
		List<int[]> lines = new ArrayList<>();
		font.getSplitter().splitLines(text, leftWidth - 8, net.minecraft.network.chat.Style.EMPTY, false,
				(style, start, end) -> lines.add(new int[] {start, end}));
		int row = 0;
		for (int[] line : lines) {
			int y = y0 + row++ * LINE;
			if (y + LINE < boxTop || y > boxTop + boxHeight) {
				continue;
			}
			int x = x0;
			int i = line[0];
			while (i < line[1]) {
				int j = i + 1;
				while (j < line[1] && fg[j] == fg[i] && bg[j] == bg[i] && strike[j] == strike[i]) {
					j++;
				}
				String run = text.substring(i, j);
				int w = font.width(run);
				if (bg[i] != 0) {
					graphics.fill(x - 1, y - 1, x + w + 1, y + LINE - 1, bg[i]);
				}
				graphics.text(font, run, x, y, fg[i], false);
				if (strike[i]) {
					graphics.fill(x, y + 3, x + w, y + 4, fg[i]);
				}
				x += w;
				i = j;
			}
		}
		graphics.disableScissor();
	}

	/** Couleurs (texte, fond) d'un mot lu. */
	private static int[] colors(IncantationParser.Word word) {
		if (!word.kept() && word.role() != IncantationParser.Role.NONE) {
			return new int[] {DROPPED_FG, DROPPED_BG};
		}
		return switch (word.role()) {
			case INVOCATION -> new int[] {INVOCATION_FG, INVOCATION_BG};
			case ELEMENT -> new int[] {word.element().color(), darken(word.element().color())};
			case FORM -> new int[] {FORM_FG, FORM_BG};
			case AMPLIFIER, DIMINISHER -> new int[] {POWER_FG, POWER_BG};
			case FUSION -> new int[] {FUSION_FG, FUSION_BG};
			case NONE -> new int[] {PLAIN_FG, 0};
		};
	}

	private static int darken(int argb) {
		int r = (argb >> 16 & 0xFF) / 4, g = (argb >> 8 & 0xFF) / 4, b = (argb & 0xFF) / 4;
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** La légende des couleurs, sur une ligne (ou deux si l'écran est étroit). */
	private int legend(GuiGraphicsExtractor graphics, int y) {
		Object[][] items = {
				{"create.mushoku.legend.invocation", INVOCATION_FG, INVOCATION_BG},
				{"create.mushoku.legend.school", Element.FIRE.color(), darken(Element.FIRE.color())},
				{"create.mushoku.legend.form", FORM_FG, FORM_BG},
				{"create.mushoku.legend.power", POWER_FG, POWER_BG},
				{"create.mushoku.legend.fusion", FUSION_FG, FUSION_BG},
				{"create.mushoku.legend.dropped", DROPPED_FG, DROPPED_BG}};
		int x = left;
		for (Object[] item : items) {
			Component label = Component.translatable((String) item[0]);
			int w = font.width(label);
			if (x + w > left + leftWidth) {
				x = left;
				y += LINE + 2;
			}
			graphics.fill(x - 1, y - 1, x + w + 1, y + LINE - 1, (int) item[2]);
			graphics.text(font, label, x, y, (int) item[1], false);
			x += w + 8;
		}
		return y + LINE;
	}

	// ---- Lecture des esprits ------------------------------------------------------------------

	private enum Mark {
		OK("✔", SpellCreatorScreen.OK), WARN("!", SpellCreatorScreen.WARN), BAD("✘", SpellCreatorScreen.BAD);

		final String glyph;
		final int color;

		Mark(String glyph, int color) {
			this.glyph = glyph;
			this.color = color;
		}
	}

	private record Row(Mark mark, Component label, Component text) {
	}

	private void lecture(GuiGraphicsExtractor graphics, int top, int bottom) {
		graphics.fill(left, top, left + leftWidth, bottom, PANEL);
		graphics.outline(left, top, leftWidth, bottom - top, PANEL_BORDER);
		graphics.text(font, Component.translatable("create.mushoku.reading"), left + 5, top + 4, GOLD, false);
		int labelWidth = 0;
		List<Row> rows = rows();
		for (Row row : rows) {
			labelWidth = Math.max(labelWidth, font.width(row.label()));
		}
		int textX = left + 5 + 10 + labelWidth + 6;
		int textWidth = left + leftWidth - 5 - textX;
		int y = top + 4 + LINE + 4;
		graphics.enableScissor(left + 1, top + 1, left + leftWidth - 1, bottom - 1);
		for (Row row : rows) {
			if (y + LINE > bottom - 2) {
				break;
			}
			graphics.text(font, row.mark().glyph, left + 5, y, row.mark().color, false);
			graphics.text(font, row.label(), left + 15, y, MUTED, false);
			List<FormattedCharSequence> lines = font.split(row.text(), Math.max(40, textWidth));
			for (FormattedCharSequence line : lines) {
				if (y + LINE > bottom - 2) {
					break;
				}
				graphics.text(font, line, textX, y, TEXT, false);
				y += LINE;
			}
			y += 2;
		}
		graphics.disableScissor();
	}

	private static Component quoted(List<String> words) {
		return Component.literal("« " + String.join(", ", words) + " »");
	}

	private List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		IncantationParser.Reading r = reading;
		// L'appel.
		rows.add(r.invoked()
				? new Row(Mark.OK, label("invocation"), Component.translatable("create.mushoku.read.invocation", quoted(r.invocationWords())))
				: new Row(Mark.BAD, label("invocation"), Component.translatable("create.mushoku.error.no_invocation")));
		// L'école, et ce qu'elle fait.
		if (r.element() != null) {
			Element e = r.element();
			rows.add(new Row(Mark.OK, label("school"), Component.translatable("create.mushoku.read.school",
					e.displayName().copy().withColor(e.color()), quoted(r.elementWords().stream().distinct().toList()),
					Component.translatable("create.mushoku.school_does." + e.getSerializedName()))));
		} else {
			rows.add(new Row(Mark.BAD, label("school"), Component.translatable("create.mushoku.error.no_element")));
		}
		// La combinaison : la seconde école, liée par un mot de fusion.
		if (r.fusion() != null) {
			var fusion = r.fusion();
			rows.add(new Row(Mark.OK, label("fusion"), Component.translatable("create.mushoku.read.fusion",
					fusion.displayName().copy().withColor(fusion.color()), r.element().displayName(),
					r.secondary().displayName().copy().withColor(r.secondary().color()),
					quoted(r.secondaryWords().stream().distinct().toList()), quoted(r.fusionWords()), fusion.description())));
		}
		// La forme.
		if (r.form() != null) {
			Component form = formName(r.form());
			Component text = r.element() != null && !r.element().attack()
					? Component.translatable("create.mushoku.read.form_only", form)
					: Component.translatable("create.mushoku.read.form", form,
							Component.translatable("form.mushoku." + r.form().getSerializedName() + ".desc"));
			rows.add(new Row(Mark.OK, label("form"), text));
		} else {
			rows.add(new Row(Mark.BAD, label("form"), Component.translatable("create.mushoku.error.no_form")));
		}
		// La grandeur.
		rows.add(new Row(Mark.OK, label("power"), r.powerWords().isEmpty()
				? Component.translatable("create.mushoku.read.power_plain", r.power())
				: Component.translatable("create.mushoku.read.power", r.power(), quoted(r.powerWords()))));
		// La longueur.
		int count = r.wordCount();
		if (count < IncantationParser.MIN_WORDS) {
			rows.add(new Row(Mark.BAD, label("length"), Component.translatable("create.mushoku.error.too_short", IncantationParser.MIN_WORDS)));
		} else if (count > IncantationParser.MAX_WORDS) {
			rows.add(new Row(Mark.BAD, label("length"), Component.translatable("create.mushoku.error.too_long", IncantationParser.MAX_WORDS)));
		} else {
			rows.add(new Row(Mark.OK, label("length"), Component.translatable("create.mushoku.read.length", count,
					SpellStats.format(recitationTicks(count) / 20f))));
		}
		// Le nom.
		String spellName = IncantationParser.name(name.getValue(), incantation.getValue());
		rows.add(spellName.isEmpty()
				? new Row(Mark.BAD, label("name"), Component.translatable("create.mushoku.error.no_name"))
				: new Row(Mark.OK, label("name"), Component.literal(spellName)));
		// Ce qui est écarté, et pourquoi.
		for (IncantationParser.Note note : r.notes()) {
			rows.add(new Row(Mark.WARN, label("dropped"), noteText(note)));
		}
		// Ce qui manque d'abord, puis ce qui est écarté : c'est ce qu'il faut voir même sur un petit écran.
		rows.sort(java.util.Comparator.comparingInt(row -> row.mark() == Mark.BAD ? 0 : row.mark() == Mark.WARN ? 1 : 2));
		return rows;
	}

	private static Component label(String key) {
		return Component.translatable("create.mushoku.read.label." + key);
	}

	private static Component formName(SpellForm form) {
		return Component.translatable("form.mushoku." + form.getSerializedName());
	}

	private Component noteText(IncantationParser.Note note) {
		return switch (note.kind()) {
			case LOSING_SCHOOL -> Component.translatable("create.mushoku.note.losing_school", quoted(note.words()),
					note.element().displayName().copy().withColor(note.element().color()),
					Component.translatable("create.mushoku.school_does." + note.element().getSerializedName()),
					reading.element().displayName(), reading.votes().getOrDefault(reading.element(), 0), note.count());
			case LATER_FORM -> Component.translatable("create.mushoku.note.later_form", quoted(note.words()), formName(note.form()));
			case SUPPORT_FORM -> Component.translatable("create.mushoku.note.support_form", quoted(note.words()),
					note.element().displayName(), formName(note.form()));
			case SHIELD_TO_WALL -> Component.translatable("create.mushoku.note.shield_to_wall", note.element().displayName());
			case POWER_CLAMPED -> Component.translatable("create.mushoku.note.power_clamped", note.count());
			case FUSION_HINT -> Component.translatable("create.mushoku.note.fusion_hint", quoted(note.words()),
					note.element().displayName().copy().withColor(note.element().color()), reading.element().displayName(),
					com.ajustor.mushoku.magic.Fusion.of(reading.element(), note.element()).displayName());
			case FUSION_ALONE -> Component.translatable("create.mushoku.note.fusion_alone", quoted(note.words()));
			case FUSION_FORM -> Component.translatable("create.mushoku.note.fusion_form", quoted(note.words()),
					note.element().displayName().copy().withColor(note.element().color()), formName(note.form()));
		};
	}

	private static int recitationTicks(int words) {
		return Math.max(20, words * CustomSpell.TICKS_PER_WORD);
	}

	// ---- La fiche du sort ---------------------------------------------------------------------

	private void sheet(GuiGraphicsExtractor graphics, int top, int bottom) {
		int x = right, w = rightWidth;
		IncantationParser.Reading r = reading;
		if (r.element() == null || r.form() == null) {
			int h = 8 + font.wordWrapHeight(Component.translatable("create.mushoku.sheet.empty"), w - 10) + 6;
			graphics.fill(x, top, x + w, top + h, PANEL);
			graphics.outline(x, top, w, h, PANEL_BORDER);
			graphics.textWithWordWrap(font, Component.translatable("create.mushoku.sheet.empty"), x + 5, top + 6, w - 10, MUTED, false);
			checksAndMessage(graphics, top + h + GAP, bottom);
			return;
		}
		Element element = r.element();
		SpellForm form = r.form();
		int power = r.power();
		Element secondary = r.secondary();
		SpellStats.Sheet sheet = SpellStats.sheet(element, form, power, secondary);
		String spellName = IncantationParser.name(name.getValue(), incantation.getValue());
		int words = Math.max(r.wordCount(), 1);
		float cost = IncantationParser.cost(form, power, Math.clamp(r.wordCount(), IncantationParser.MIN_WORDS, IncantationParser.MAX_WORDS));
		if (secondary != null) {
			cost = Math.round(cost * IncantationParser.FUSION_COST);
		}
		var spell = new CustomSpell("preview", spellName, "", element, form, power, cost, words,
				java.util.Optional.ofNullable(secondary)).toSpell();

		// Ce que la fiche contient, mesuré d'abord pour dessiner son cadre.
		Component badge = sheet.effect().displayName();
		int badgeWidth = font.width(badge) + 8;
		List<FormattedCharSequence> details = new ArrayList<>();
		for (Component detail : sheet.details()) {
			details.addAll(font.split(detail, w - 10));
		}
		int cellWidth = (w - 16) / 3;
		String[][] cells = {
				{"cost", Component.translatable("create.mushoku.sheet.mana", Math.round(cost)).getString()},
				{"recitation", Component.translatable("create.mushoku.sheet.seconds", SpellStats.format(spell.chantTicks() / 20f)).getString()},
				{"cooldown", Component.translatable("create.mushoku.sheet.seconds", SpellStats.format(spell.cooldown() / 20f)).getString()}};
		int cellHeight = 4 + LINE * 2 + 2;
		Component target = Component.translatable("create.mushoku.sheet.target_line", sheet.target());
		List<FormattedCharSequence> targetLines = font.split(target, w - 16);
		int h = 6 + LINE + 2 + LINE + 4 + 20 + 2 + details.size() * LINE + 4 + targetLines.size() * LINE + 6 + cellHeight + 4;

		graphics.fill(x, top, x + w, top + h, PANEL);
		graphics.outline(x, top, w, h, element.color());
		graphics.outline(x + 1, top + 1, w - 2, h - 2, secondary != null ? secondary.color() : element.color());
		int y = top + 6;
		// Nom et badge.
		String shown = spellName.isEmpty() ? "…" : spellName;
		shown = font.plainSubstrByWidth(shown, w - 10 - badgeWidth - 4);
		graphics.text(font, shown, x + 5, y, element.color(), false);
		graphics.fill(x + w - 5 - badgeWidth, y - 2, x + w - 5, y + LINE, sheet.effect().color());
		graphics.text(font, badge, x + w - 5 - badgeWidth + 4, y, 0xFFFFFFFF, false);
		y += LINE + 2;
		Component school = secondary != null
				? Component.translatable("create.mushoku.sheet.fused_school", element.displayName(), secondary.displayName())
				: element.displayName();
		Component sub = element.attack()
				? Component.translatable("create.mushoku.sheet.school", school, formName(form), spell.rank().displayName())
				: Component.translatable("create.mushoku.sheet.school_support", element.displayName(), spell.rank().displayName());
		graphics.text(font, font.plainSubstrByWidth(sub.getString(), w - 10), x + 5, y, MUTED, false);
		y += LINE + 4;
		// Le chiffre qui compte, en grand.
		int valueWidth = 0;
		if (!Float.isNaN(sheet.value())) {
			String value = (sheet.effect() == SpellStats.Effect.DAMAGE ? "" : "+") + SpellStats.format(sheet.value());
			var pose = graphics.pose();
			pose.pushMatrix();
			pose.translate(x + 5, y + 1);
			pose.scale(2, 2);
			graphics.text(font, value, 0, 0, 0xFFFFFFFF, false);
			pose.popMatrix();
			valueWidth = font.width(value) * 2 + 6;
		}
		graphics.textWithWordWrap(font, sheet.valueLabel(), x + 5 + valueWidth, y + 1, w - 10 - valueWidth, TEXT, false);
		y += 20 + 2;
		for (FormattedCharSequence line : details) {
			graphics.text(font, line, x + 5, y, MUTED, false);
			y += LINE;
		}
		y += 4;
		graphics.fill(x + 5, y, x + w - 5, y + targetLines.size() * LINE + 4, 0xFF120E0A);
		for (FormattedCharSequence line : targetLines) {
			graphics.text(font, line, x + 8, y + 2, TEXT, false);
			y += LINE;
		}
		y += 4 + 2;
		for (int i = 0; i < cells.length; i++) {
			int cx = x + 5 + i * (cellWidth + 3);
			int cy = y;
			graphics.fill(cx, cy, cx + cellWidth, cy + cellHeight, 0xFF120E0A);
			graphics.text(font, Component.translatable("create.mushoku.sheet." + cells[i][0]), cx + 3, cy + 3, MUTED, false);
			graphics.text(font, font.plainSubstrByWidth(cells[i][1], cellWidth - 6), cx + 3, cy + 3 + LINE + 1, TEXT, false);
		}
		checksAndMessage(graphics, top + h + GAP, bottom);
	}

	/** Ce qu'il faut savoir pour créer ce sort, et la réponse du serveur. */
	private void checksAndMessage(GuiGraphicsExtractor graphics, int top, int bottom) {
		int x = right, w = rightWidth;
		if (serverMessage != null) {
			int h = font.wordWrapHeight(serverMessage, w - 10) + 8;
			graphics.fill(x, bottom - h, x + w, bottom - 2, PANEL);
			graphics.textWithWordWrap(font, serverMessage, x + 5, bottom - h + 3, w - 10, serverSuccess ? OK : BAD, false);
			bottom -= h + 2;
		}
		IncantationParser.Reading r = reading;
		if (r.element() == null || minecraft.player == null || top + LINE * 2 > bottom) {
			return;
		}
		graphics.enableScissor(x, top, x + w, bottom);
		graphics.text(font, Component.translatable("create.mushoku.requirements"), x, top, GOLD, false);
		int y = top + LINE + 3;
		List<SpellCreation.Check> checks = new ArrayList<>(SpellCreation.checks(minecraft.player, r.element(), r.power(), r.secondary()));
		if (checks.stream().allMatch(SpellCreation.Check::ok)) {
			checks = new ArrayList<>(List.of(new SpellCreation.Check(Component.translatable("create.mushoku.check.all_ok",
					com.ajustor.mushoku.magic.MagicState.get(minecraft.player).customSpells().size(), com.ajustor.mushoku.magic.MagicData.MAX_CUSTOM_SPELLS), true)));
		}
		checks.sort(java.util.Comparator.comparing(SpellCreation.Check::ok));
		for (SpellCreation.Check check : checks) {
			if (y + LINE > bottom) {
				break;
			}
			graphics.text(font, check.ok() ? "✔" : "✘", x, y, check.ok() ? OK : BAD, false);
			List<FormattedCharSequence> lines = font.split(check.label(), w - 10);
			for (FormattedCharSequence line : lines) {
				if (y + LINE > bottom) {
					break;
				}
				graphics.text(font, line, x + 10, y, check.ok() ? TEXT : BAD, false);
				y += LINE;
			}
		}
		graphics.disableScissor();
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
