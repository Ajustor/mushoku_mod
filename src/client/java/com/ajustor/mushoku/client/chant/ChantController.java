package com.ajustor.mushoku.client.chant;

import com.ajustor.mushoku.client.config.ClientConfig;
import com.ajustor.mushoku.client.voice.VoiceModels;
import com.ajustor.mushoku.client.voice.VoiceRecognizer;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * L'incantation en cours, côté client. On tient la touche d'incantation :
 * <ul>
 * <li>avec la voix activée, le micro s'ouvre ; chaque mot reconnu s'illumine, et le sort part quand
 * le dernier mot (son nom) est dit ;</li>
 * <li>sans la voix, le personnage récite seul, au rythme d'une voix normale ; le sort part quand
 * l'incantation est finie.</li>
 * </ul>
 * Lâcher la touche avant la fin interrompt l'incantation. Le lancer sans incantation, lui, se fait
 * d'une autre touche, d'un coup.
 */
public final class ChantController {
	public enum Mode {
		VOICE,
		RECITE
	}

	private static Spell spell;
	private static Mode mode;
	private static String text = "";
	private static IncantationMatcher matcher;
	private static long startTick;
	private static long ticks;
	/** Le sort est parti mais la touche reste tenue : le sort est maintenu jusqu'au relâchement. */
	private static boolean holding;
	/** La touche tenue pour le maintien est celle du lancer sans incantation. */
	private static boolean holdingSilent;
	/** La progression déjà envoyée au serveur. */
	private static float sentProgress;
	/** Le sort vient de partir : on l'affiche encore un instant, en or. */
	private static int releasedFor;
	/** Quelques ticks de plus que le minimum du serveur, pour les aléas du réseau. */
	private static final int LATENCY_MARGIN = 4;
	/** Le silence après lequel on tient pour dits les derniers mots que la reconnaissance ne connaît pas. */
	private static final long SILENCE_MS = 900;

	private ChantController() {
	}

	public static boolean active() {
		return spell != null;
	}

	/** Un sort lancé est encore maintenu (sa touche n'a pas été relâchée). */
	public static boolean holding() {
		return holding;
	}

	/** Relâcher la touche tenue met fin au maintien du sort. */
	public static void checkRelease(boolean chantDown, boolean silentDown) {
		if (holding && !(holdingSilent ? silentDown : chantDown)) {
			holding = false;
			ClientPlayNetworking.send(new MkNetwork.ChantStop());
		}
	}

	public static Spell spell() {
		return spell;
	}

	public static Mode mode() {
		return mode;
	}

	public static String text() {
		return text;
	}

	public static IncantationMatcher matcher() {
		return matcher;
	}

	public static int releasedFor() {
		return releasedFor;
	}

	/** Combien de mots sont dits (ou récités) jusqu'ici. */
	public static int wordsDone() {
		if (matcher == null) {
			return 0;
		}
		if (mode == Mode.VOICE) {
			return matcher.next();
		}
		return Math.round(reciteProgress() * matcher.expected().size());
	}

	private static float reciteProgress() {
		float speed = Math.clamp(ClientConfig.get().reciteSpeed, 0.5f, 1.6f);
		return Math.min(1f, ticks * speed / spell.chantTicks());
	}

	/** Le texte de l'incantation d'un sort, dans la langue du jeu. */
	public static String incantation(MagicData data, Spell spell) {
		if (spell.custom()) {
			return data.custom(spell.id()).map(c -> c.incantation()).orElse("");
		}
		return Language.getInstance().getOrDefault(spell.incantationKey(), spell.id());
	}

	/** La langue des incantations dites. */
	public static VoiceModels.Lang voiceLang() {
		return com.ajustor.mushoku.client.config.ModLanguage.french() ? VoiceModels.Lang.FR : VoiceModels.Lang.EN;
	}

	/** La touche d'incantation est enfoncée. */
	public static void begin() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || active() || holding) {
			return;
		}
		MagicData data = MagicState.get(mc.player);
		Spell selected = data.spell(data.selected()).orElse(null);
		if (selected == null) {
			mc.player.sendOverlayMessage(Component.translatable("chant.mushoku.no_spell").withStyle(ChatFormatting.RED));
			return;
		}
		spell = selected;
		text = incantation(data, selected);
		matcher = new IncantationMatcher(text);
		ticks = 0;
		sentProgress = 0;
		startTick = mc.player.level().getGameTime();
		mode = Mode.RECITE;
		if (ClientConfig.get().voice) {
			VoiceModels.Lang lang = voiceLang();
			if (VoiceModels.installed(lang).isEmpty()) {
				mc.player.sendOverlayMessage(Component.translatable("voice.mushoku.no_model"));
			} else if (!VoiceRecognizer.ready(lang)) {
				// Le modèle se charge encore en arrière-plan : cette incantation se récite sans la voix.
				mc.player.sendOverlayMessage(Component.translatable("voice.mushoku.loading"));
			} else if (VoiceRecognizer.start(lang, spokenWords(text), ClientConfig.get().microphone)) {
				mode = Mode.VOICE;
			} else {
				mc.player.sendOverlayMessage(Component.translatable("voice.mushoku.mic_error",
						String.valueOf(VoiceRecognizer.error())).withStyle(ChatFormatting.RED));
			}
		}
		ClientPlayNetworking.send(new MkNetwork.ChantStart(selected.id()));
	}

	/** La touche est relâchée : si le sort n'est pas parti, l'incantation est perdue. */
	public static void end() {
		if (!active()) {
			return;
		}
		ClientPlayNetworking.send(new MkNetwork.ChantStop());
		reset();
	}

	public static void tick() {
		if (releasedFor > 0) {
			releasedFor--;
		}
		if (!active()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			reset();
			return;
		}
		ticks++;
		boolean done;
		if (mode == Mode.VOICE) {
			matcher.update(VoiceRecognizer.heard());
			// Le serveur refuse une incantation finie trop vite : on attend au moins ce délai.
			done = matcher.complete(VoiceRecognizer.quietMillis() > SILENCE_MS)
					&& ticks >= spell.minChantTicks() + LATENCY_MARGIN;
		} else {
			done = reciteProgress() >= 1f;
		}
		// Le serveur ne fait grandir la magie qu'à mesure que les mots sont dits.
		float progress = matcher.expected().isEmpty() ? 1f : (float) wordsDone() / matcher.expected().size();
		if (progress > sentProgress) {
			sentProgress = progress;
			ClientPlayNetworking.send(new MkNetwork.ChantProgress(progress));
		}
		if (done) {
			ClientPlayNetworking.send(new MkNetwork.Cast(spell.id(), false, mode == Mode.VOICE));
			releasedFor = 30;
			reset();
			holding = true;
			holdingSilent = false;
		}
	}

	/** Le lancer sans incantation (muei). */
	public static void castSilently() {
		Minecraft mc = Minecraft.getInstance();
		// La touche tenue maintient le sort déjà lancé : elle ne le relance pas.
		if (mc.player == null || holding) {
			return;
		}
		MagicData data = MagicState.get(mc.player);
		Spell selected = data.spell(data.selected()).orElse(null);
		if (selected == null) {
			mc.player.sendOverlayMessage(Component.translatable("chant.mushoku.no_spell").withStyle(ChatFormatting.RED));
			return;
		}
		if (active()) {
			end();
		}
		ClientPlayNetworking.send(new MkNetwork.Cast(selected.id(), true, false));
		holding = true;
		holdingSilent = true;
	}

	private static void reset() {
		if (mode == Mode.VOICE) {
			VoiceRecognizer.stop();
		}
		spell = null;
		mode = null;
		matcher = null;
		ticks = 0;
	}

	/** Les mots tels qu'on les dit (avec leurs accents), pour la grammaire de la reconnaissance. */
	static List<String> spokenWords(String text) {
		// Selon le modèle, « l'eau » est un mot ou deux : on donne les deux formes à la reconnaissance.
		java.util.Set<String> words = new java.util.LinkedHashSet<>();
		for (String w : text.toLowerCase(Locale.ROOT).replace('’', '\'').split("[^\\p{L}\\p{N}']+")) {
			if (w.isEmpty()) {
				continue;
			}
			words.add(w);
			if (w.contains("'")) {
				for (String part : w.split("'")) {
					if (!part.isEmpty()) {
						words.add(part.length() == 1 ? part + "'" : part);
					}
				}
			}
		}
		return new ArrayList<>(words);
	}
}
